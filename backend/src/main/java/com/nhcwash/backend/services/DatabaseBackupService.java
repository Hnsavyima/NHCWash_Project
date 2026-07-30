package com.nhcwash.backend.services;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.nhcwash.backend.models.dtos.DatabaseBackupResultDto;
import com.nhcwash.backend.util.AuditLog;

import lombok.extern.slf4j.Slf4j;

/**
 * Sauvegarde SQL planifiée de la base MySQL via {@code mysqldump}, avec rétention des N dumps les
 * plus récents. Exécutée chaque nuit et déclenchable manuellement (endpoint
 * {@code POST /api/admin/backup/dump-now}), sur le modèle de {@link TimeSlotAutoGenerationService}.
 *
 * <p>Distinct de {@link BackupExportService}, qui produit un export JSON applicatif à la demande :
 * ici on produit un dump SQL complet, restaurable par {@code mysql < fichier.sql}.</p>
 *
 * <p>Points de conception importants :</p>
 * <ul>
 *   <li><b>Le mot de passe ne transite jamais par la ligne de commande</b> (elle est lisible par
 *       tout utilisateur de la machine via {@code ps}). Il est écrit dans un fichier temporaire
 *       {@code --defaults-extra-file} créé en 0600 dès sa création, puis supprimé en {@code finally}.</li>
 *   <li><b>L'absence de mysqldump ne casse pas l'application</b> : aucune validation au démarrage,
 *       l'échec est capturé au moment de l'exécution et journalisé de façon actionnable.</li>
 *   <li><b>La rétention ne s'exécute qu'après un dump réussi</b> et ne supprime que les fichiers
 *       correspondant exactement au motif de nommage de ce service : un mysqldump durablement en
 *       échec ne peut pas éroder l'archive, et aucun fichier tiers ne peut être supprimé.</li>
 * </ul>
 */
@Service
@Slf4j
public class DatabaseBackupService {

    /** Motif de nommage des dumps. Ancré : la rétention ne supprimera QUE des fichiers de cette forme. */
    private static final Pattern DUMP_FILE_PATTERN = Pattern.compile("^nhcwash-dump-\\d{8}-\\d{6}\\.sql$");

    /** Largeur fixe et zéro-paddée : l'ordre lexicographique équivaut à l'ordre chronologique. */
    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private static final String FILE_PREFIX = "nhcwash-dump-";
    private static final String FILE_SUFFIX = ".sql";
    private static final int DEFAULT_MYSQL_PORT = 3306;

    /** Marqueur écrit par mysqldump en fin de dump complet — permet de détecter une troncature. */
    private static final String DUMP_COMPLETE_MARKER = "-- Dump completed";

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    @Value("${spring.datasource.username}")
    private String datasourceUsername;

    @Value("${spring.datasource.password}")
    private String datasourcePassword;

    @Value("${nhcwash.backup.mysqldump-path}")
    private String mysqldumpPath;

    @Value("${nhcwash.backup.dir}")
    private String backupDir;

    @Value("${nhcwash.backup.retention}")
    private int retention;

    @Value("${nhcwash.backup.timeout-seconds}")
    private long timeoutSeconds;

    /** Nom de base explicite ; s'il est vide, il est déduit de spring.datasource.url. */
    @Value("${nhcwash.backup.database}")
    private String databaseOverride;

    /**
     * Exécution planifiée (par défaut 03:00 — décalée de la génération de créneaux à 02:00, car le
     * scheduler par défaut de Spring est mono-thread). Neutralisable via {@code BACKUP_CRON=-}.
     */
    @Scheduled(cron = "${nhcwash.backup.cron}")
    public void scheduledRun() {
        // Filet de sécurité : une exception qui remonte au scheduler produirait une stacktrace brute
        // et aucune trace AUDIT exploitable.
        try {
            run();
        } catch (RuntimeException e) {
            AuditLog.error("AUDIT db-backup-failure reason=unexpected error={}", e.toString(), e);
        }
    }

    /**
     * Produit un dump SQL horodaté puis applique la rétention. Ne lève pas : tout échec est capturé,
     * journalisé au format AUDIT et retourné dans le DTO.
     */
    public DatabaseBackupResultDto run() {
        long startedAt = System.currentTimeMillis();

        JdbcTarget target;
        try {
            target = resolveTarget();
        } catch (IllegalArgumentException e) {
            AuditLog.error("AUDIT db-backup-failure reason=invalid-datasource-url detail={}", e.getMessage());
            return DatabaseBackupResultDto.failure(e.getMessage());
        }

        Path dir;
        try {
            dir = Path.of(backupDir).toAbsolutePath().normalize();
            Files.createDirectories(dir);
        } catch (IOException | RuntimeException e) {
            String msg = "Répertoire de sauvegarde inutilisable ('%s') : %s. Vérifier BACKUP_DIR et les droits."
                    .formatted(backupDir, e.getMessage());
            AuditLog.error("AUDIT db-backup-failure reason=backup-dir-unusable detail={}", msg);
            return DatabaseBackupResultDto.failure(msg);
        }

        String fileName = FILE_PREFIX + LocalDateTime.now().format(FILE_TIMESTAMP) + FILE_SUFFIX;
        Path dumpFile = dir.resolve(fileName);
        Path errFile = null;
        Path defaultsFile = null;

        try {
            defaultsFile = writeDefaultsFile(target);
            errFile = Files.createTempFile("nhcwash-dump-", ".err");

            int exitCode = runMysqldump(defaultsFile, target.database(), dumpFile, errFile);

            String failure = validateDump(exitCode, dumpFile, errFile);
            if (failure != null) {
                deleteQuietly(dumpFile); // ne jamais conserver un dump partiel : il paraîtrait valide
                String reason = exitCode == 0 ? "invalid-dump" : "mysqldump-failed";
                AuditLog.error("AUDIT db-backup-failure reason={} exitCode={} detail={}",
                        reason, exitCode, failure);
                return DatabaseBackupResultDto.failure(failure);
            }

            long size = Files.size(dumpFile);
            int deleted = applyRetention(dir, retention); // uniquement après un succès
            long durationMs = System.currentTimeMillis() - startedAt;

            AuditLog.info("AUDIT db-backup-success file={} sizeBytes={} durationMs={} deleted={}",
                    fileName, size, durationMs, deleted);
            return DatabaseBackupResultDto.success(fileName, size, durationMs, deleted);

        } catch (IOException e) {
            deleteQuietly(dumpFile);
            String msg = resolveIoFailureMessage(e);
            AuditLog.error("AUDIT db-backup-failure reason=io detail={}", msg);
            return DatabaseBackupResultDto.failure(msg);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            deleteQuietly(dumpFile);
            AuditLog.error("AUDIT db-backup-failure reason=interrupted");
            return DatabaseBackupResultDto.failure("Sauvegarde interrompue.");

        } finally {
            // Le fichier d'identifiants ne doit jamais survivre à l'exécution.
            deleteQuietly(defaultsFile);
            deleteQuietly(errFile);
        }
    }

    /** Message actionnable pour le cas de loin le plus probable : binaire mysqldump introuvable. */
    private String resolveIoFailureMessage(IOException e) {
        String m = e.getMessage() == null ? "" : e.getMessage();
        if (m.contains("No such file") || m.contains("error=2") || m.contains("CreateProcess")
                || m.contains("Cannot run program")) {
            return ("mysqldump introuvable (chemin configuré : '%s'). Installer le client MySQL ou définir "
                    + "MYSQLDUMP_PATH vers le binaire (ex. /usr/bin/mysqldump, ou "
                    + "'C:\\Program Files\\MySQL\\MySQL Server 8.0\\bin\\mysqldump.exe'). Sauvegarde ignorée.")
                    .formatted(mysqldumpPath);
        }
        return "Échec d'E/S pendant la sauvegarde : " + m;
    }

    /** Cible effective : l'override explicite prime, sinon on analyse l'URL JDBC. */
    private JdbcTarget resolveTarget() {
        JdbcTarget parsed = parseJdbcUrl(datasourceUrl);
        if (databaseOverride != null && !databaseOverride.isBlank()) {
            return new JdbcTarget(parsed.host(), parsed.port(), databaseOverride.trim());
        }
        return parsed;
    }

    /**
     * Extrait hôte/port/base d'une URL JDBC MySQL.
     *
     * <p>Attention : {@link URI} ne lève PAS sur les URL multi-hôtes
     * ({@code jdbc:mysql://h1:3306,h2:3307/db}) ni sur {@code jdbc:mysql:replication://...} — elle
     * renvoie silencieusement {@code host=null}. D'où les contrôles explicites : sans eux on
     * construirait une commande incohérente ou on lèverait un NPE.</p>
     *
     * @throws IllegalArgumentException si l'URL n'est pas analysable ; le message est actionnable et
     *                                  ne contient jamais l'URL brute (elle peut porter des identifiants).
     */
    static JdbcTarget parseJdbcUrl(String jdbcUrl) {
        if (jdbcUrl == null || !jdbcUrl.startsWith("jdbc:mysql://")) {
            throw new IllegalArgumentException(
                    "URL JDBC non supportée pour la sauvegarde (attendu : jdbc:mysql://hôte:port/base). "
                            + "Définir BACKUP_DB_NAME pour court-circuiter l'analyse.");
        }

        URI uri;
        try {
            uri = new URI(jdbcUrl.substring("jdbc:".length()));
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException(
                    "URL JDBC illisible pour la sauvegarde. Définir BACKUP_DB_NAME pour court-circuiter l'analyse.");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            // Cas multi-hôtes / replication:// / loadbalance:// : URI renvoie null sans lever.
            throw new IllegalArgumentException(
                    "Hôte introuvable dans l'URL JDBC (URL multi-hôtes ou replication:// non supportée). "
                            + "Définir BACKUP_DB_NAME et utiliser une URL simple pour la sauvegarde.");
        }

        String path = uri.getPath();
        if (path == null || path.length() <= 1) {
            throw new IllegalArgumentException(
                    "Nom de base introuvable dans l'URL JDBC. Définir BACKUP_DB_NAME.");
        }

        int port = uri.getPort() == -1 ? DEFAULT_MYSQL_PORT : uri.getPort();
        return new JdbcTarget(host, port, path.substring(1));
    }

    /**
     * Écrit le fichier d'identifiants temporaire lu par {@code --defaults-extra-file}.
     *
     * <p>Les permissions 0600 sont posées <b>à la création</b> et non après coup : un
     * {@code createTempFile} suivi d'un chmod laisserait une fenêtre pendant laquelle le mot de passe
     * serait lisible par tous. Sur système non-POSIX (Windows), on retombe sur l'API File.</p>
     */
    private Path writeDefaultsFile(JdbcTarget target) throws IOException {
        Path file;
        try {
            Set<PosixFilePermission> perms = PosixFilePermissions.fromString("rw-------");
            file = Files.createTempFile("nhcwash-dump-", ".cnf", PosixFilePermissions.asFileAttribute(perms));
        } catch (UnsupportedOperationException e) {
            // Windows : pas d'attributs POSIX. On restreint via l'API File avant d'écrire quoi que ce soit.
            file = Files.createTempFile("nhcwash-dump-", ".cnf");
            java.io.File f = file.toFile();
            f.setReadable(false, false);
            f.setWritable(false, false);
            f.setReadable(true, true);
            f.setWritable(true, true);
        }

        // my.cnf traite '#' comme un début de commentaire : les valeurs DOIVENT être entre guillemets,
        // sinon un mot de passe contenant '#' serait silencieusement tronqué.
        String content = """
                [mysqldump]
                user=%s
                password=%s
                host=%s
                port=%d
                """.formatted(quote(datasourceUsername), quote(datasourcePassword), quote(target.host()),
                target.port());

        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

    /** Encadre la valeur de guillemets en échappant backslash et guillemet. */
    private static String quote(String value) {
        String v = value == null ? "" : value;
        return '"' + v.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    /**
     * Lance mysqldump et attend sa fin, dans une limite de temps.
     *
     * <p>stdout va dans le dump, stderr dans un fichier <b>séparé</b> : {@code redirectErrorStream(true)}
     * mélangerait les avertissements au SQL et corromprait silencieusement le dump. Rediriger vers des
     * fichiers (plutôt que lire des pipes après {@code waitFor}) évite aussi l'interblocage classique
     * quand la sortie dépasse la taille du tampon du pipe.</p>
     */
    private int runMysqldump(Path defaultsFile, String database, Path dumpFile, Path errFile)
            throws IOException, InterruptedException {

        List<String> command = new ArrayList<>();
        command.add(mysqldumpPath);
        // --defaults-extra-file DOIT être le tout premier argument, sinon mysqldump refuse.
        command.add("--defaults-extra-file=" + defaultsFile.toAbsolutePath());
        command.add("--single-transaction");   // snapshot cohérent InnoDB sans verrouiller l'application
        command.add("--no-tablespaces");       // sinon mysqldump 8 exige le privilège PROCESS
        command.add("--routines");
        command.add("--triggers");
        command.add("--default-character-set=utf8mb4");
        command.add(database);

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectOutput(dumpFile.toFile());
        pb.redirectError(errFile.toFile());

        Process process = pb.start();
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
            throw new IOException("mysqldump a dépassé le délai de " + timeoutSeconds + "s et a été interrompu.");
        }
        return process.exitValue();
    }

    /** @return null si le dump est valide, sinon un message d'échec actionnable. */
    private String validateDump(int exitCode, Path dumpFile, Path errFile) throws IOException {
        if (exitCode != 0) {
            return "mysqldump a échoué (code %d) : %s".formatted(exitCode, readErrorTail(errFile));
        }
        if (!Files.exists(dumpFile) || Files.size(dumpFile) == 0) {
            return "mysqldump a produit un fichier vide : " + readErrorTail(errFile);
        }
        if (!endsWithCompletionMarker(dumpFile)) {
            // Cas rare mais le pire : un dump tronqué qui paraît valide jusqu'au jour de la restauration.
            return "dump incomplet (marqueur de fin absent) : " + readErrorTail(errFile);
        }
        return null;
    }

    /** Lit la fin du dump pour vérifier le marqueur de complétion écrit par mysqldump. */
    private static boolean endsWithCompletionMarker(Path dumpFile) throws IOException {
        long size = Files.size(dumpFile);
        int tailLength = (int) Math.min(size, 512);
        byte[] tail = new byte[tailLength];
        try (var channel = Files.newByteChannel(dumpFile)) {
            channel.position(size - tailLength);
            channel.read(java.nio.ByteBuffer.wrap(tail));
        }
        return new String(tail, StandardCharsets.UTF_8).contains(DUMP_COMPLETE_MARKER);
    }

    /** Extrait de stderr, tronqué : borne la taille des logs et évite de recopier un flot massif. */
    private static String readErrorTail(Path errFile) {
        try {
            if (errFile == null || !Files.exists(errFile)) {
                return "(pas de sortie d'erreur)";
            }
            String content = Files.readString(errFile, StandardCharsets.UTF_8).trim();
            if (content.isEmpty()) {
                return "(pas de sortie d'erreur)";
            }
            return content.length() > 2000 ? content.substring(0, 2000) + "…(tronqué)" : content;
        } catch (IOException e) {
            return "(sortie d'erreur illisible)";
        }
    }

    /**
     * Supprime les dumps au-delà des {@code retention} plus récents.
     *
     * <p>Ne considère que les fichiers correspondant à {@link #DUMP_FILE_PATTERN} : un fichier tiers
     * déposé dans le répertoire (ou un dump renommé à la main) ne peut jamais être supprimé. Un
     * {@code retention <= 0} désactive la rétention au lieu de tout effacer — un BACKUP_RETENTION mal
     * saisi serait sinon destructeur.</p>
     *
     * @return le nombre de fichiers effectivement supprimés.
     */
    static int applyRetention(Path dir, int retention) {
        if (retention <= 0) {
            AuditLog.warn("AUDIT db-backup-retention-skipped reason=retention<=0 value={}", retention);
            return 0;
        }

        List<Path> dumps;
        try (Stream<Path> files = Files.list(dir)) {
            dumps = files
                    .filter(Files::isRegularFile)
                    .filter(p -> DUMP_FILE_PATTERN.matcher(p.getFileName().toString()).matches())
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .toList();
        } catch (IOException e) {
            AuditLog.warn("AUDIT db-backup-retention-failed detail={}", e.getMessage());
            return 0;
        }

        int deleted = 0;
        for (Path old : dumps.stream().skip(retention).toList()) {
            try {
                Files.delete(old);
                deleted++;
                AuditLog.info("AUDIT db-backup-retention-delete file={}", old.getFileName());
            } catch (IOException e) {
                AuditLog.warn("AUDIT db-backup-retention-delete-failed file={} detail={}",
                        old.getFileName(), e.getMessage());
            }
        }
        return deleted;
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("Fichier temporaire non supprimé : {} ({})", path.getFileName(), e.getMessage());
        }
    }

    /** Coordonnées de connexion extraites de l'URL JDBC. */
    record JdbcTarget(String host, int port, String database) {
    }
}

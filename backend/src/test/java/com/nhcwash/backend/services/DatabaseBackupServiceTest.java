package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.nhcwash.backend.services.DatabaseBackupService.JdbcTarget;

/**
 * Tests purs (ni contexte Spring, ni base de données, ni mysqldump) des deux fonctions réellement
 * piégeuses du service : l'analyse de l'URL JDBC et la sélection des fichiers par la rétention.
 */
class DatabaseBackupServiceTest {

    // ---------- Analyse de l'URL JDBC ----------

    @Test
    void parsesDefaultProjectUrlIgnoringQueryParameters() {
        JdbcTarget t = DatabaseBackupService.parseJdbcUrl(
                "jdbc:mysql://localhost:3306/nhcwash?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");

        assertThat(t.host()).isEqualTo("localhost");
        assertThat(t.port()).isEqualTo(3306);
        assertThat(t.database()).isEqualTo("nhcwash");
    }

    @Test
    void defaultsToPort3306WhenUrlOmitsIt() {
        JdbcTarget t = DatabaseBackupService.parseJdbcUrl("jdbc:mysql://db.example.com/nhcwash");

        assertThat(t.host()).isEqualTo("db.example.com");
        assertThat(t.port()).isEqualTo(3306);
        assertThat(t.database()).isEqualTo("nhcwash");
    }

    @Test
    void rejectsMultiHostUrlInsteadOfSilentlyProducingNullHost() {
        // Piège : java.net.URI ne lève pas ici, elle renvoie host=null. Sans contrôle explicite on
        // construirait une commande mysqldump incohérente (ou on lèverait un NPE).
        assertThatThrownBy(() -> DatabaseBackupService.parseJdbcUrl("jdbc:mysql://h1:3306,h2:3307/nhcwash"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("BACKUP_DB_NAME");
    }

    @Test
    void rejectsReplicationUrl() {
        assertThatThrownBy(() -> DatabaseBackupService.parseJdbcUrl(
                "jdbc:mysql:replication://master:3306,slave:3306/nhcwash"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsUrlWithoutDatabaseName() {
        assertThatThrownBy(() -> DatabaseBackupService.parseJdbcUrl("jdbc:mysql://localhost:3306/"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("BACKUP_DB_NAME");
    }

    @Test
    void rejectsNonMysqlAndNullUrls() {
        assertThatThrownBy(() -> DatabaseBackupService.parseJdbcUrl("jdbc:postgresql://localhost:5432/nhcwash"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DatabaseBackupService.parseJdbcUrl(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void errorMessageNeverLeaksTheRawJdbcUrl() {
        // L'URL JDBC peut porter des identifiants (?user=...&password=...) : elle ne doit jamais
        // se retrouver dans un message d'erreur, donc dans les logs.
        String urlWithCredentials = "jdbc:mysql://h1:3306,h2:3307/nhcwash?user=root&password=s3cr3t";

        assertThatThrownBy(() -> DatabaseBackupService.parseJdbcUrl(urlWithCredentials))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("s3cr3t")
                .hasMessageNotContaining(urlWithCredentials);
    }

    // ---------- Rétention ----------

    @Test
    void keepsNewestDumpsAndDeletesOldestBeyondRetention(@TempDir Path dir) throws IOException {
        createDumps(dir, "nhcwash-dump-20260101-030000.sql", "nhcwash-dump-20260102-030000.sql",
                "nhcwash-dump-20260103-030000.sql", "nhcwash-dump-20260104-030000.sql");

        int deleted = DatabaseBackupService.applyRetention(dir, 2);

        assertThat(deleted).isEqualTo(2);
        assertThat(fileNamesIn(dir)).containsExactlyInAnyOrder(
                "nhcwash-dump-20260103-030000.sql", "nhcwash-dump-20260104-030000.sql");
    }

    @Test
    void deletesNothingWhenDumpCountIsWithinRetention(@TempDir Path dir) throws IOException {
        createDumps(dir, "nhcwash-dump-20260101-030000.sql", "nhcwash-dump-20260102-030000.sql");

        assertThat(DatabaseBackupService.applyRetention(dir, 7)).isZero();
        assertThat(fileNamesIn(dir)).hasSize(2);
    }

    @Test
    void neverTouchesFilesThatAreNotItsOwnDumps(@TempDir Path dir) throws IOException {
        // Un fichier tiers, ou un dump renommé à la main, ne doit JAMAIS être supprimé.
        createDumps(dir, "nhcwash-dump-20260101-030000.sql", "nhcwash-dump-20260102-030000.sql",
                "nhcwash-dump-20260103-030000.sql");
        createDumps(dir, "notes.txt", ".env", "nhcwash-dump-manuel.sql", "nhcwash-dump-20260104.sql",
                "backup.sql");

        int deleted = DatabaseBackupService.applyRetention(dir, 1);

        assertThat(deleted).isEqualTo(2);
        assertThat(fileNamesIn(dir)).contains("notes.txt", ".env", "nhcwash-dump-manuel.sql",
                "nhcwash-dump-20260104.sql", "backup.sql", "nhcwash-dump-20260103-030000.sql");
    }

    @Test
    void retentionOfZeroOrLessDisablesDeletionInsteadOfWipingEverything(@TempDir Path dir) throws IOException {
        // Le bug le plus destructeur possible ici : un BACKUP_RETENTION=0 mal saisi qui effacerait
        // toutes les sauvegardes. Il doit désactiver la rétention, pas tout supprimer.
        createDumps(dir, "nhcwash-dump-20260101-030000.sql", "nhcwash-dump-20260102-030000.sql");

        assertThat(DatabaseBackupService.applyRetention(dir, 0)).isZero();
        assertThat(DatabaseBackupService.applyRetention(dir, -1)).isZero();
        assertThat(fileNamesIn(dir)).hasSize(2);
    }

    @Test
    void retentionOnMissingDirectoryFailsQuietlyWithoutThrowing(@TempDir Path dir) {
        Path missing = dir.resolve("inexistant");

        assertThat(DatabaseBackupService.applyRetention(missing, 7)).isZero();
    }

    private static void createDumps(Path dir, String... names) throws IOException {
        for (String name : names) {
            Files.writeString(dir.resolve(name), "-- contenu de test\n");
        }
    }

    private static List<String> fileNamesIn(Path dir) throws IOException {
        try (var files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString()).toList();
        }
    }
}

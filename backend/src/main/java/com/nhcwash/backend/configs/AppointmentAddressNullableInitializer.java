package com.nhcwash.backend.configs;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import javax.sql.DataSource;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Rend {@code appointments.address_id} NULLABLE au démarrage, si la base ne l'est pas encore.
 *
 * <p><b>Pourquoi ce correctif ne peut pas venir de JPA.</b> L'entité déclare déjà
 * {@code @JoinColumn(name = "address_id", nullable = true)} — une commande en retrait magasin
 * (IN_STORE) n'a pas d'adresse. Mais {@code spring.jpa.hibernate.ddl-auto=update} n'AJOUTE que des
 * objets : il ne relâche jamais une contrainte existante. Sur toute base créée avant l'arrivée du mode
 * IN_STORE, la colonne reste NOT NULL et la réservation échoue en
 * {@code SQLIntegrityConstraintViolationException: Column 'address_id' cannot be null}, remontée en 500.
 * Une base créée de zéro n'a pas le problème : ce composant y est alors un simple no-op.
 *
 * <p><b>Détection.</b> Via {@link DatabaseMetaData} plutôt qu'une requête sur
 * {@code information_schema} : les métadonnées JDBC interrogent le catalogue RÉELLEMENT connecté
 * (obtenu de {@link Connection#getCatalog()}), sans supposer un nom de schéma en dur ni dépendre de la
 * sensibilité à la casse du système de fichiers du serveur MySQL.
 *
 * <p><b>Garanties.</b> Exécuté à chaque démarrage, dans tous les profils. Journalise explicitement les
 * deux issues — « déjà nullable, ignoré » et « contrainte relâchée ». Un échec de l'ALTER est
 * journalisé en ERROR avec son {@link SQLException} et n'est jamais avalé en silence ; il n'interrompt
 * pas le démarrage pour autant, car le reste de l'application (commandes à domicile, back-office)
 * fonctionne sans lui.
 *
 * <p>{@code @Order(0)} : avant les initialiseurs de données, dont les jeux de démonstration qui créent
 * des rendez-vous.
 */
@Slf4j
@Component
@Order(0)
@RequiredArgsConstructor
public class AppointmentAddressNullableInitializer implements ApplicationRunner {

    static final String TABLE = "appointments";
    static final String COLUMN = "address_id";

    /** MySQL/MariaDB exigent le type complet dans un MODIFY ; il doit rester aligné sur l'entité (Long). */
    static final String ALTER_SQL = "ALTER TABLE appointments MODIFY address_id BIGINT NULL";

    private final DataSource dataSource;

    @Override
    public void run(ApplicationArguments args) {
        relaxAddressIdIfNeeded();
    }

    /** Extrait de {@link #run} pour être appelable directement en test avec une {@link DataSource} simulée. */
    void relaxAddressIdIfNeeded() {
        String catalog = "?";
        try (Connection connection = dataSource.getConnection()) {
            catalog = connection.getCatalog();

            Boolean nullable = isColumnNullable(connection, catalog);
            if (nullable == null) {
                // Ni la table ni la colonne ne devraient manquer à ce stade : ApplicationRunner s'exécute
                // après la génération de schéma d'Hibernate. On le signale sans bloquer le démarrage.
                log.warn("{}.{} introuvable (schema={}) — vérification de la contrainte ignorée",
                        TABLE, COLUMN, catalog);
                return;
            }

            if (nullable) {
                log.info("{}.{} déjà nullable — ignoré (schema={})", TABLE, COLUMN, catalog);
                return;
            }

            log.info("{}.{} est NOT NULL (schema={}) — les commandes en retrait magasin échoueraient ; "
                    + "relâchement de la contrainte", TABLE, COLUMN, catalog);
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate(ALTER_SQL);
            }
            log.info("{}.{} contrainte relâchée : NOT NULL -> NULL (schema={})", TABLE, COLUMN, catalog);

        } catch (SQLException e) {
            // Jamais silencieux : sans cette colonne nullable, tout le parcours IN_STORE reste cassé.
            log.error("{}.{} : impossible de relâcher la contrainte (schema={}). "
                    + "Les commandes en retrait magasin continueront d'échouer. "
                    + "Correctif manuel : {}", TABLE, COLUMN, catalog, ALTER_SQL, e);
        }
    }

    /**
     * @return {@code true} si la colonne accepte NULL, {@code false} si elle est NOT NULL,
     *         ou {@code null} si la table ou la colonne est absente.
     */
    private static Boolean isColumnNullable(Connection connection, String catalog) throws SQLException {
        DatabaseMetaData metaData = connection.getMetaData();
        // Sur MySQL, la base connectée est exposée comme CATALOG (le schéma reste indéfini) : on passe donc
        // le catalogue et on laisse le motif de schéma à null.
        try (ResultSet columns = metaData.getColumns(catalog, null, TABLE, COLUMN)) {
            if (!columns.next()) {
                return null;
            }
            return columns.getInt("NULLABLE") == DatabaseMetaData.columnNullable;
        }
    }
}

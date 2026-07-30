package com.nhcwash.backend.configs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * Logique de détection et de correction de la contrainte {@code appointments.address_id}.
 *
 * <p>Aucune base MySQL n'est requise : les métadonnées JDBC sont simulées, ce qui permet de couvrir les
 * quatre issues — colonne déjà nullable, colonne NOT NULL corrigée, colonne absente, et échec de
 * l'ALTER. C'est précisément la dernière qui doit rester bruyante : un ALTER refusé (droits
 * insuffisants) laisserait tout le parcours retrait magasin cassé, et doit donc apparaître en ERROR
 * plutôt que de disparaître.
 *
 * <p>Les assertions portent sur les lignes de journal parce que ce sont elles qui servent de
 * vérification au démarrage : un {@link ListAppender} est branché sur le logger de la classe.
 */
class AppointmentAddressNullableInitializerTest {

    private static final String SCHEMA = "nhcwash";

    private final DataSource dataSource = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final DatabaseMetaData metaData = mock(DatabaseMetaData.class);
    private final Statement statement = mock(Statement.class);

    private final Logger logger = (Logger) LoggerFactory.getLogger(AppointmentAddressNullableInitializer.class);
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();

    private AppointmentAddressNullableInitializer initializer;

    @BeforeEach
    void setUp() throws SQLException {
        events.start();
        logger.addAppender(events);
        logger.setLevel(Level.INFO);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getCatalog()).thenReturn(SCHEMA);
        when(connection.getMetaData()).thenReturn(metaData);
        when(connection.createStatement()).thenReturn(statement);

        initializer = new AppointmentAddressNullableInitializer(dataSource);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(events);
    }

    /** Simule la ligne de métadonnées décrivant address_id. {@code null} = colonne absente. */
    private void givenColumnNullability(Integer jdbcNullability) throws SQLException {
        ResultSet columns = mock(ResultSet.class);
        when(metaData.getColumns(eq(SCHEMA), isNull(), eq("appointments"), eq("address_id")))
                .thenReturn(columns);
        if (jdbcNullability == null) {
            when(columns.next()).thenReturn(false);
        } else {
            when(columns.next()).thenReturn(true);
            when(columns.getInt("NULLABLE")).thenReturn(jdbcNullability);
        }
    }

    private List<String> loggedMessages() {
        return events.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private List<String> loggedAt(Level level) {
        return events.list.stream()
                .filter(e -> e.getLevel() == level)
                .map(ILoggingEvent::getFormattedMessage)
                .toList();
    }

    @Test
    @DisplayName("Colonne déjà nullable : aucun ALTER, et la ligne « déjà nullable — ignoré » est journalisée")
    void alreadyNullableSkipsAndSaysSo() throws SQLException {
        givenColumnNullability(DatabaseMetaData.columnNullable);

        initializer.relaxAddressIdIfNeeded();

        verify(connection, never()).createStatement();
        verify(statement, never()).executeUpdate(any());
        // Message figé volontairement : c'est la ligne que l'on cherche dans les logs au démarrage pour
        // vérifier que la contrainte est bien en place. La changer casse cette vérification.
        assertThat(loggedMessages())
                .contains("appointments.address_id déjà nullable — ignoré (schema=nhcwash)");
        assertThat(loggedAt(Level.ERROR)).isEmpty();
    }

    @Test
    @DisplayName("Colonne NOT NULL : l'ALTER est exécuté et le relâchement journalisé")
    void notNullColumnIsRelaxed() throws SQLException {
        givenColumnNullability(DatabaseMetaData.columnNoNulls);

        initializer.relaxAddressIdIfNeeded();

        verify(statement).executeUpdate(AppointmentAddressNullableInitializer.ALTER_SQL);
        assertThat(loggedMessages())
                .contains("appointments.address_id contrainte relâchée : NOT NULL -> NULL (schema=nhcwash)");
        assertThat(loggedAt(Level.ERROR)).isEmpty();
    }

    @Test
    @DisplayName("Échec de l'ALTER : ERROR avec l'exception et le correctif manuel, sans interrompre le démarrage")
    void alterFailureIsLoggedLoudlyAndNeverSwallowed() throws SQLException {
        givenColumnNullability(DatabaseMetaData.columnNoNulls);
        SQLException denied = new SQLException("ALTER command denied to user");
        when(statement.executeUpdate(AppointmentAddressNullableInitializer.ALTER_SQL)).thenThrow(denied);

        // Ne doit pas remonter : le reste de l'application démarre normalement.
        initializer.relaxAddressIdIfNeeded();

        List<ILoggingEvent> errors = events.list.stream().filter(e -> e.getLevel() == Level.ERROR).toList();
        assertThat(errors).hasSize(1);
        assertThat(errors.get(0).getFormattedMessage())
                .contains("impossible de relâcher la contrainte")
                .contains(AppointmentAddressNullableInitializer.ALTER_SQL);
        // L'exception d'origine doit accompagner le message, pas seulement son texte.
        assertThat(errors.get(0).getThrowableProxy().getMessage()).isEqualTo("ALTER command denied to user");
    }

    @Test
    @DisplayName("Colonne absente : avertissement, aucun ALTER hasardeux")
    void missingColumnWarnsInsteadOfGuessing() throws SQLException {
        givenColumnNullability(null);

        initializer.relaxAddressIdIfNeeded();

        verify(statement, never()).executeUpdate(any());
        assertThat(loggedAt(Level.WARN)).anyMatch(m -> m.contains("introuvable"));
    }

    @Test
    @DisplayName("La détection interroge le catalogue réellement connecté, jamais un schéma codé en dur")
    void detectionUsesTheLiveCatalog() throws SQLException {
        when(connection.getCatalog()).thenReturn("une_autre_base");
        ResultSet columns = mock(ResultSet.class);
        when(columns.next()).thenReturn(true);
        when(columns.getInt("NULLABLE")).thenReturn(DatabaseMetaData.columnNullable);
        when(metaData.getColumns(eq("une_autre_base"), isNull(), eq("appointments"), eq("address_id")))
                .thenReturn(columns);

        initializer.relaxAddressIdIfNeeded();

        verify(metaData).getColumns("une_autre_base", null, "appointments", "address_id");
        assertThat(loggedMessages()).anyMatch(m -> m.contains("une_autre_base"));
    }

    @Test
    @DisplayName("Connexion impossible : ERROR, et le démarrage se poursuit")
    void connectionFailureIsReportedNotSwallowed() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new SQLException("connection refused"));

        initializer.relaxAddressIdIfNeeded();

        assertThat(loggedAt(Level.ERROR)).hasSize(1);
    }
}

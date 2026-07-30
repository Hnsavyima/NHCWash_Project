package com.nhcwash.backend.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Point d'émission unique du journal d'audit ("rapport d'audit d'activité").
 *
 * <p>Toutes les actions sensibles (connexion, changement/réinitialisation de mot de passe, suppression de
 * compte, remboursement, création/révocation de clé API, export RGPD, sauvegardes, modération des avis…)
 * passent par cette classe plutôt que par le logger de leur propre classe. L'intérêt est le <b>nom</b> du
 * logger : {@value #LOGGER_NAME}. C'est lui, et lui seul, que {@code logback-spring.xml} route vers
 * l'appender dédié {@code logs/audit.log}. Les logs techniques (Hibernate, Spring, Tomcat…) conservent le
 * nom de leur classe et ne peuvent donc jamais atterrir dans le fichier d'audit.
 *
 * <p>Le contenu des messages est inchangé : ils gardent leur préfixe {@code "AUDIT "} historique, ce qui
 * laisse fonctionner les recherches {@code grep AUDIT} déjà utilisées sur le log général.
 *
 * <p>Usage : {@code AuditLog.info("AUDIT login-success email={}", email);}
 *
 * @see com.nhcwash.backend.util.SecurityUtils#currentUserEmailOrNull() pour identifier l'acteur
 */
public final class AuditLog {

    /** Nom du logger d'audit, référencé tel quel dans {@code logback-spring.xml}. */
    public static final String LOGGER_NAME = "AUDIT";

    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);

    private AuditLog() {
        // classe utilitaire statique
    }

    /** Action sensible réussie (le cas normal). */
    public static void info(String format, Object... arguments) {
        LOG.info(format, arguments);
    }

    /** Action sensible refusée ou anomalie non bloquante (tentative interdite, import partiel…). */
    public static void warn(String format, Object... arguments) {
        LOG.warn(format, arguments);
    }

    /**
     * Échec d'une opération sensible. Comme avec SLF4J, un dernier argument {@link Throwable} est traité
     * comme la cause et sa stack trace est écrite dans le fichier d'audit.
     */
    public static void error(String format, Object... arguments) {
        LOG.error(format, arguments);
    }
}

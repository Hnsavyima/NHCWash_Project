package com.nhcwash.backend.models.enumerations;

/**
 * Nature de l'événement enregistré par une {@code StaffNotification}.
 *
 * <p>Persistée en {@code STRING} : ajouter une valeur ici n'invalide aucune ligne existante, alors qu'un
 * stockage ordinal réaffecterait silencieusement le sens des lignes déjà écrites.
 *
 * <p>Une seule valeur pour l'instant. La colonne existe dès maintenant pour que d'autres types
 * (commande annulée, paiement échoué…) s'ajoutent sans changement de schéma.
 */
public enum StaffNotificationType {

    /** Un client vient de passer une commande. Émis une fois par commande créée. */
    ORDER_PLACED
}

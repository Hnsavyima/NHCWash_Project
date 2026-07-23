package com.nhcwash.backend.models.enumerations;

/**
 * Facturation d'un service du catalogue.
 * <ul>
 *   <li>{@code PER_KG} — prix au kilogramme (la quantité de la commande est un nombre entier de kilos
 *       estimé par le client ; la pesée réelle a lieu en atelier, d'où l'écart total estimé / total final) ;</li>
 *   <li>{@code PER_ITEM} — prix à la pièce ;</li>
 *   <li>{@code FLAT} — prix forfaitaire (ex. frais de livraison système).</li>
 * </ul>
 */
public enum PricingUnit {
    PER_KG,
    PER_ITEM,
    FLAT
}

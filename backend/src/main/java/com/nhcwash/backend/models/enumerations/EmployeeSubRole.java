package com.nhcwash.backend.models.enumerations;

/**
 * Functional sub-role of an EMPLOYEE account. Null for clients and admins.
 * RECEPTION handles in-store reception (incl. on-site payments); LIVRAISON handles delivery rounds.
 */
public enum EmployeeSubRole {
    RECEPTION,
    LIVRAISON
}

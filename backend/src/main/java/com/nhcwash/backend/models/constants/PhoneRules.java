package com.nhcwash.backend.models.constants;

/**
 * Shared Belgian phone-number policy for registration, admin account creation and profile edition
 * (must match frontend {@code src/lib/phonePolicy.ts}).
 *
 * <p>Le téléphone est le canal de repli pour joindre un client quand une commande pose problème : un
 * numéro inutilisable vide le champ de son sens. La règle précédente
 * ({@code ^\+?[0-9\s\-\(\)]{8,22}$}) ne contrôlait qu'une longueur — elle acceptait {@code 0444444444},
 * {@code 8888888888} et même {@code (((((((((}.
 *
 * <p><b>Deux expressions, deux rôles.</b>
 * <ul>
 *   <li>{@link #PATTERN} valide la saisie TELLE QUE TAPÉE (espaces, points, barres, parenthèses,
 *       préfixe {@code +32}, {@code 0032} ou {@code 0}). C'est elle que porte {@code @Pattern} sur les
 *       DTO : la validation Bean s'exécute avant tout code de service, donc avant normalisation.</li>
 *   <li>{@link #CANONICAL_PATTERN} valide la forme canonique produite par {@link #normalise(String)}.
 *       C'est le contrôle qui fait autorité côté service, et il couvre aussi les écritures qui ne
 *       passent par aucun DTO.</li>
 * </ul>
 * Les deux sont volontairement équivalentes : toute chaîne acceptée par l'une se normalise en une
 * chaîne acceptée par l'autre, et réciproquement.
 *
 * <p><b>Formats acceptés.</b> Mobiles {@code +32 4[5-9]X XX XX XX} (neuf chiffres après {@code +32}) et
 * fixes {@code +32 [1-9]XXX XX XX} (huit chiffres : Bruxelles 2, Anvers 3, Liège 4, Gand 9, plus les
 * indicatifs à deux chiffres 1X, 5X, 6X, 7X, 8X). Les fixes sont acceptés DÉLIBÉRÉMENT : un client qui
 * n'a qu'une ligne fixe ne doit pas être exclu, et le numéro public de la boutique lui-même
 * ({@code GlobalSettingsDto}) est documenté comme un fixe bruxellois.
 *
 * <p><b>Limite connue et assumée.</b> Huit chiffres commençant par 4 — {@code 04 908 40 56} — est un
 * fixe liégeois structurellement valide autant qu'un mobile amputé d'un chiffre. Aucune expression
 * régulière ne peut trancher : il faudrait la liste des préfixes réellement alloués en Belgique, une
 * donnée vivante et non une constante. On accepte.
 */
public final class PhoneRules {

    private PhoneRules() {
    }

    /** Saisie utilisateur, séparateurs et préfixe national ou international admis. */
    public static final String PATTERN =
            "^[\\s(]*(?:\\+32|0032|0)[\\s./()-]*(?:4[5-9](?:[\\s./()-]*\\d){7}|[1-9](?:[\\s./()-]*\\d){7})\\s*$";

    /** Forme canonique stockée en base : {@code +32} suivi des seuls chiffres. */
    public static final String CANONICAL_PATTERN = "^\\+32(?:4[5-9]\\d{7}|[1-9]\\d{7})$";

    /** Message de repli ; les DTO utilisent la clé i18n {@code {error.phone.invalid}}. */
    public static final String MESSAGE =
            "Numéro de téléphone belge invalide. Formats acceptés : mobile +32 4XX XX XX XX "
                    + "(ou 04XX XX XX XX) et fixe +32 2 XXX XX XX (ou 02 XXX XX XX).";

    /**
     * Ramène une saisie à la forme canonique {@code +32XXXXXXXX(X)} : séparateurs supprimés, préfixe
     * national {@code 0} ou {@code 0032} converti en {@code +32}.
     *
     * <p>Sans cette étape, la contrainte d'unicité de {@code users.phone} ne protège rien :
     * {@code +32 490 840 560}, {@code +32490840560} et {@code 0490840560} désignent la même ligne et
     * sont trois valeurs différentes pour l'index comme pour {@code existsByPhone}.
     *
     * @return la forme canonique, ou {@code null} si l'entrée est nulle ou vide une fois nettoyée.
     *         Une entrée non belge est renvoyée nettoyée mais NON convertie — elle échouera alors
     *         {@link #CANONICAL_PATTERN}, ce qui est le comportement voulu.
     */
    public static String normalise(String raw) {
        if (raw == null) {
            return null;
        }
        String digits = raw.trim().replaceAll("[^\\d+]", "");
        if (digits.isEmpty()) {
            return null;
        }
        if (digits.startsWith("0032")) {
            return "+32" + digits.substring(4);
        }
        if (digits.startsWith("+")) {
            return digits;
        }
        if (digits.startsWith("0")) {
            return "+32" + digits.substring(1);
        }
        return digits;
    }

    /** {@code true} si la valeur DÉJÀ normalisée est un numéro belge acceptable. */
    public static boolean isCanonical(String normalised) {
        return normalised != null && normalised.matches(CANONICAL_PATTERN);
    }
}

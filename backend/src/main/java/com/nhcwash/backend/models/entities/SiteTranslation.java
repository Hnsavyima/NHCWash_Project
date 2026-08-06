package com.nhcwash.backend.models.entities;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "site_translations", uniqueConstraints = {
        @UniqueConstraint(name = "uk_site_translation_lang_key", columnNames = { "lang_code", "msg_key" })
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SiteTranslation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "lang_code", nullable = false, length = 8)
    private String langCode;

    @Column(name = "msg_key", nullable = false, length = 512)
    private String msgKey;

    @Column(name = "msg_value", nullable = false, columnDefinition = "TEXT")
    private String msgValue;

    /**
     * Date de la dernière modification <b>délibérée</b> par un administrateur, ou {@code null} pour une
     * ligne issue du seed initial.
     *
     * <p>C'est le filtre du point de terminaison public : seules les lignes non nulles sont servies au
     * site. La table contient en effet un instantané ancien du catalogue, dont quelques valeurs ont
     * divergé des textes actuels — deux d'entre elles décrivent le statut juridique de l'éditeur.
     * Servir toute la table ferait silencieusement régresser ces textes ; les servir seulement après
     * modification explicite rend l'écran d'administration inoffensif tant que personne n'y touche.
     *
     * <p>Nullable, donc {@code ddl-auto=update} ajoute la colonne aux lignes existantes avec la valeur
     * {@code NULL} — exactement l'état « jamais modifiée » recherché, sans migration de données.
     */
    @Column(name = "edited_at")
    private LocalDateTime editedAt;
}

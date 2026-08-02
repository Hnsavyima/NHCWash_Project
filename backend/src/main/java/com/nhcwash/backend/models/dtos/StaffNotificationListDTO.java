package com.nhcwash.backend.models.dtos;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Charge utile de la cloche : la liste affichée et le compteur de la pastille dans la même réponse.
 *
 * <p>Les deux voyagent ensemble pour qu'un seul appel toutes les 30 s alimente la pastille ET la liste —
 * la contrainte « une seule boucle de rafraîchissement » du back-office.
 *
 * <p>{@code unreadCount} compte TOUTES mes non-lues, pas seulement celles de la page : la pastille reste
 * juste même au-delà des 15 entrées retournées.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Notifications du personnel + compteur de non-lues du destinataire courant.")
public class StaffNotificationListDTO {

    @Schema(description = "Les 15 notifications les plus récentes, plus récentes d'abord.")
    private List<StaffNotificationDTO> items;

    @Schema(description = "Nombre total de notifications non lues de l'appelant.", example = "3")
    private long unreadCount;
}

package com.nhcwash.backend.services;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.nhcwash.backend.models.enumerations.PaymentStatus;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.util.AuditLog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Balayage périodique des <b>commandes abandonnées en cours de validation</b>.
 *
 * <p>Une commande naît en trois requêtes HTTP distinctes : {@code POST /api/orders} crée la commande, puis
 * deux {@code POST /api/appointments} réservent la collecte et la livraison. Rien côté serveur ne relie ces
 * trois appels : si le navigateur n'envoie jamais le deuxième (onglet fermé, réseau coupé, réservation
 * refusée puis jamais reprise), la commande reste en base <b>sans aucun rendez-vous</b>. Elle est alors
 * inexploitable — ni collecte, ni livraison — mais aucun mécanisme ne l'annulait : elle figurait
 * indéfiniment parmi les commandes actives du back-office.
 *
 * <p>Ce service annule ces commandes-là, et elles seules. Le prédicat est volontairement étroit : statut
 * initial inchangé, aucun paiement réussi, <b>zéro</b> rendez-vous, et créée avant la fin du délai de grâce.
 * Une commande qui détient un créneau n'entre jamais dans le périmètre, quel que soit son âge : c'est une
 * réservation réelle, dont l'annulation relève du personnel.
 *
 * <p>Le délai de grâce doit rester nettement supérieur à la durée d'un passage en caisse : tant qu'il n'est
 * pas écoulé, le client peut encore être en train de choisir ses créneaux. Une heure par défaut.
 *
 * <p>Neutralisable sans redéploiement : {@code ABANDONED_ORDER_CLEANUP_CRON=-} désactive la planification
 * (valeur spéciale reconnue par {@code @Scheduled}), et un délai de grâce nul ou négatif fait sortir le
 * balayage sans rien annuler.
 *
 * @see OrderService#cancelAbandonedOrder(Long, long) l'annulation elle-même (transaction dédiée + audit)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AbandonedOrderCleanupService {

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    /**
     * Âge minimum, en minutes, avant qu'une commande sans rendez-vous soit considérée comme abandonnée.
     * Trop court, il annulerait la commande d'un client encore en train de choisir ses créneaux.
     */
    @Value("${nhcwash.orders.abandoned-cleanup.grace-minutes}")
    private long graceMinutes;

    /**
     * Exécution planifiée (par défaut à la 30ᵉ minute de chaque heure — décalée des jobs de 02:00 et 03:00,
     * car le scheduler par défaut de Spring est mono-thread). Neutralisable via
     * {@code ABANDONED_ORDER_CLEANUP_CRON=-}.
     */
    @Scheduled(cron = "${nhcwash.orders.abandoned-cleanup.cron}")
    public void scheduledRun() {
        // Filet de sécurité : une exception qui remonte au scheduler produirait une stacktrace brute et
        // aucune trace AUDIT exploitable (même parti pris que DatabaseBackupService#scheduledRun).
        try {
            run();
        } catch (RuntimeException e) {
            AuditLog.error("AUDIT order-abandoned-cleanup-failure error={}", e.toString(), e);
        }
    }

    /**
     * Annule les commandes abandonnées dépassant le délai de grâce. Ne lève pas : l'échec d'une commande
     * est journalisé et le balayage continue sur les suivantes.
     *
     * @return le nombre de commandes effectivement annulées
     */
    public int run() {
        if (graceMinutes <= 0) {
            log.info("ABANDONED-CLEANUP skipped: graceMinutes={} (<= 0 disables the sweep)", graceMinutes);
            return 0;
        }

        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(graceMinutes);
        List<Long> candidates = orderRepository.findAbandonedOrderIdsWithoutAppointments(
                OrderService.CLEANABLE_ABANDONED_STATUSES, cutoff, PaymentStatus.SUCCEEDED);

        if (candidates.isEmpty()) {
            log.debug("ABANDONED-CLEANUP: nothing to do (cutoff={})", cutoff);
            return 0;
        }

        int cancelled = 0;
        for (Long orderId : candidates) {
            try {
                // Transaction dédiée par commande (REQUIRES_NEW) : un échec isolé n'annule pas le balayage.
                if (orderService.cancelAbandonedOrder(orderId, graceMinutes)) {
                    cancelled++;
                }
            } catch (RuntimeException e) {
                AuditLog.warn("AUDIT order-abandoned-cancel-failed orderId={} error={}", orderId, e.toString());
            }
        }

        log.info("ABANDONED-CLEANUP done: {} of {} candidate order(s) cancelled (older than {} min, cutoff={})",
                cancelled, candidates.size(), graceMinutes, cutoff);
        return cancelled;
    }
}

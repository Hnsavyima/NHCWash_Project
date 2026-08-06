package com.nhcwash.backend.repositories;


import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.PaymentStatus;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @EntityGraph(attributePaths = {"items", "items.service", "payments", "client"})
    List<Order> findAllByOrderByCreatedAtDesc();

    List<Order> findByClient_UserId(Long clientId);

    @EntityGraph(attributePaths = {"items", "items.service", "payments"})
    List<Order> findByClient_UserIdOrderByCreatedAtDesc(Long clientId);

    List<Order> findByStatus(OrderStatus status);

    /**
     * Initialise le journal de statuts d'un LOT de commandes en UNE requête.
     *
     * <p>Volontairement séparé des {@code @EntityGraph} des listes : ajouter {@code statusHistory}
     * à un graphe qui charge déjà {@code items} et {@code payments} produirait un produit cartésien
     * (même piège que celui déjà documenté plus bas pour {@code invoice.lines}). Ici, une seule
     * collection est jointe, sur des entités DÉJÀ managées par le contexte de persistance : les
     * instances retournées sont les mêmes, leurs collections deviennent initialisées, et
     * {@code DtoConverter} peut alors les sérialiser. Une requête au total — jamais une par ligne.
     */
    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.statusHistory WHERE o.orderId IN :ids")
    List<Order> fetchStatusHistoryFor(@Param("ids") Collection<Long> ids);

    /** Review gate: has this client ever had an order in the given status (e.g. DELIVERED)? */
    boolean existsByClient_UserIdAndStatus(Long clientId, OrderStatus status);

    @EntityGraph(attributePaths = {"items", "items.service", "payments", "client"})
    @Query("SELECT o FROM Order o WHERE o.orderId = :id")
    Optional<Order> findWithDetailsById(@Param("id") Long id);

    /**
     * Verrou d'écriture sur la ligne de commande ({@code SELECT … FOR UPDATE}), pour sérialiser les
     * confirmations de paiement concurrentes.
     *
     * <p>Deux appels simultanés à {@code /payments/confirm} — le navigateur et le webhook Stripe, ou
     * deux rendus du même écran — passaient tous deux le contrôle « paiement déjà enregistré ? » avant
     * que le premier n'ait committé, et créaient deux factures pour la même commande. Le second appel
     * échouait alors sur l'unicité de {@code invoice_number} et remontait en HTTP 500 au client.
     *
     * <p>Aucun {@code EntityGraph} ici, volontairement : un {@code FOR UPDATE} combiné à des jointures
     * externes de collections verrouille plus de lignes que nécessaire et n'est pas portable. Cette
     * requête ne verrouille que la ligne {@code orders}, et le reste du chargement passe par
     * {@link #findWithDetailsById(Long)} dans la même transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.orderId = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    // NOTE: invoice.lines is intentionally NOT co-fetched here. Fetching the invoice.lines bag alongside
    // the items/payments collections produces a Cartesian product that multiplies each line (surfaced in the
    // PDF via Open-Session-In-View). invoice.lines loads lazily / via its own single-collection fetch instead.
    @EntityGraph(attributePaths = {"items", "items.service", "payments", "client", "invoice"})
    @Query("SELECT o FROM Order o WHERE o.orderId = :orderId AND o.client.userId = :userId")
    Optional<Order> findWithDetailsByIdAndClient_UserId(@Param("orderId") Long orderId, @Param("userId") Long userId);

    /** Client, payments and invoice for post-status email + optional PDF attachment. invoice.lines loads lazily. */
    @EntityGraph(attributePaths = {"client", "payments", "invoice"})
    @Query("SELECT o FROM Order o WHERE o.orderId = :id")
    Optional<Order> findWithNotificationDetailsById(@Param("id") Long id);

    /**
     * Abandoned checkouts: orders left behind between {@code POST /api/orders} and the two
     * {@code POST /api/appointments} calls that should follow it. Such an order can never be fulfilled — it
     * has no pickup and no delivery — yet it stays visible as live work forever, since nothing else in the
     * application ever cancels it.
     *
     * <p>The "no appointment at all" predicate is a correlated {@code NOT EXISTS}, evaluated by the database:
     * scanning every order and filtering in Java would load the whole table to keep a handful of rows.
     *
     * <p><b>Two independent guards keep paid orders out, and both are mandatory.</b> {@code :statuses} never
     * contains {@code PAID} (see {@code OrderService.CLEANABLE_ABANDONED_STATUSES}), and the second
     * {@code NOT EXISTS} additionally rejects any order carrying a {@code SUCCEEDED} payment whatever its
     * status. The reason is a real business case, not defensive coding: a <b>walk-in customer</b> who drops
     * their laundry at the counter and pays there has no pickup and no delivery to schedule, so their order
     * legitimately and permanently has <b>zero appointments</b>. It is indistinguishable from an abandoned
     * checkout on the appointment count alone — only "has it been paid" separates the two. Sweeping such an
     * order would cancel a completed, settled sale.
     *
     * <p>Returns ids rather than entities: each order is then re-loaded and re-checked inside its own
     * cancellation transaction (see {@link com.nhcwash.backend.services.OrderService#cancelAbandonedOrder}),
     * so nothing acts on a snapshot that may have gone stale between the two.
     */
    @Query("""
            SELECT o.orderId FROM Order o
            WHERE o.status IN :statuses
              AND o.createdAt < :createdBefore
              AND NOT EXISTS (SELECT 1 FROM Appointment a WHERE a.order = o)
              AND NOT EXISTS (SELECT 1 FROM Payment p WHERE p.order = o AND p.status = :succeededStatus)
            ORDER BY o.orderId ASC
            """)
    List<Long> findAbandonedOrderIdsWithoutAppointments(
            @Param("statuses") Collection<OrderStatus> statuses,
            @Param("createdBefore") LocalDateTime createdBefore,
            @Param("succeededStatus") PaymentStatus succeededStatus);

    /**
     * Single round-trip fetch for transactional email rendering (items, services, client, payments).
     */
    @Query("""
            SELECT DISTINCT o FROM Order o
            LEFT JOIN FETCH o.client
            LEFT JOIN FETCH o.items i
            LEFT JOIN FETCH i.service
            LEFT JOIN FETCH o.payments
            WHERE o.orderId = :id
            """)
    Optional<Order> findWithItemsAndClientForEmail(@Param("id") Long id);
}

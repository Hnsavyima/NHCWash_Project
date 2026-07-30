package com.nhcwash.backend.models.entities;

import com.nhcwash.backend.models.enumerations.CheckoutPaymentMode;
import com.nhcwash.backend.models.enumerations.FulfillmentMode;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Entity
// idx_orders_status  : OrderRepository#countByStatus et les tableaux de bord staff filtrés par statut.
// idx_orders_client_created : findByClient_UserIdOrderByCreatedAtDesc — MySQL indexe déjà client_user_id
// (clé étrangère), mais pas le tri sur created_at ; le composite évite le filesort.
@Table(name = "orders", indexes = {
        @Index(name = "idx_orders_status", columnList = "status"),
        @Index(name = "idx_orders_client_created", columnList = "client_user_id, created_at")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Order {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long orderId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_user_id", nullable = false)
    private User client;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrderStatus status; // PENDING, RECEIVED, PROCESSING, READY, DELIVERED, CANCELLED

    /** ONLINE = Stripe checkout; CASH_ON_SITE = pay at counter (no Stripe session). */
    @Enumerated(EnumType.STRING)
    @Column(name = "checkout_payment_mode", length = 20)
    private CheckoutPaymentMode checkoutPaymentMode;

    /**
     * HOME_DELIVERY = collected/delivered at the client's address (delivery fee may apply);
     * IN_STORE = client drops off / picks up at the shop (never charged a delivery fee).
     * columnDefinition backfills legacy rows to HOME_DELIVERY when the column is added by ddl-auto.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "fulfillment_mode", nullable = false, length = 20,
            columnDefinition = "varchar(20) not null default 'HOME_DELIVERY'")
    private FulfillmentMode fulfillmentMode = FulfillmentMode.HOME_DELIVERY;

    @Column(name = "estimated_total", precision = 10, scale = 2)
    private BigDecimal estimatedTotal;

    @Column(name = "final_total", precision = 10, scale = 2)
    private BigDecimal finalTotal;

    @Column(columnDefinition = "TEXT")
    private String instructions;

    /**
     * Consumer's express request that service performance start before the end of the 14-day
     * withdrawal period (Book VI, Code de droit économique). Required to be {@code true} at order
     * creation — enforced by DTO validation — so it is always explicitly recorded, never silently defaulted.
     */
    @Column(name = "immediate_execution_consent", nullable = false)
    private boolean immediateExecutionConsent;

    /**
     * Client's UI language captured at checkout (fr/en/nl/de). Persisted so the invoice — which may be
     * finalized asynchronously by the Stripe webhook (no UI context) — can snapshot the purchase language.
     * Nullable; resolution falls back to the client preference then French.
     */
    @Column(name = "checkout_language", length = 5)
    private String checkoutLanguage;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<OrderItem> items = new LinkedHashSet<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    private Set<Payment> payments = new LinkedHashSet<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    private List<Appointment> appointments = new ArrayList<>();

    @OneToOne(mappedBy = "order", cascade = CascadeType.ALL)
    private Invoice invoice;

    /** Audit trail of status transitions, oldest first (E2 / F10). */
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC, id ASC")
    private List<OrderStatusHistory> statusHistory = new ArrayList<>();

    /** When the order was refunded (Stripe or manual). */
    @Column(name = "refund_date")
    private LocalDateTime refundDate;

    /** e.g. STRIPE_API, MANUAL_CASH, MANUAL_POS */
    @Column(name = "refund_method", length = 40)
    private String refundMethod;

    /** Stripe refund id (re_…) or free-text note for manual refunds. */
    @Column(name = "refund_reference", length = 500)
    private String refundReference;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /**
     * Applies a new status and appends an audit-trail entry (old → new, who, when). The status field must only
     * be changed through this method so that every transition is historised (E2 / F10). For orders already
     * loaded from the DB, initialise {@code statusHistory} first so the full trail is kept.
     */
    public void changeStatus(OrderStatus newStatus, String changedBy) {
        this.statusHistory.add(new OrderStatusHistory(this, this.status, newStatus, changedBy, LocalDateTime.now()));
        this.status = newStatus;
    }

    /**
     * Chargeable / display total: finalized amount when set, otherwise estimate, otherwise sum of line totals.
     */
    public BigDecimal getTotalAmount() {
        if (finalTotal != null) {
            return finalTotal;
        }
        if (estimatedTotal != null) {
            return estimatedTotal;
        }
        if (items == null || items.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return items.stream()
                .map(OrderItem::getLineTotalEstimated)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}

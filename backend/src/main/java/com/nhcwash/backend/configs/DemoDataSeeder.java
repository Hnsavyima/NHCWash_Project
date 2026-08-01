package com.nhcwash.backend.configs;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.entities.Appointment;
import com.nhcwash.backend.models.entities.ContactMessage;
import com.nhcwash.backend.models.entities.OrderItem;
import com.nhcwash.backend.models.entities.OrderStatusHistory;
import com.nhcwash.backend.models.entities.Payment;
import com.nhcwash.backend.models.entities.Review;
import com.nhcwash.backend.models.entities.Role;
import com.nhcwash.backend.models.entities.Service;
import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.entities.UserAddress;
import com.nhcwash.backend.models.enumerations.AppointmentStatus;
import com.nhcwash.backend.models.enumerations.AppointmentType;
import com.nhcwash.backend.models.enumerations.CheckoutPaymentMode;
import com.nhcwash.backend.models.enumerations.EmployeeSubRole;
import com.nhcwash.backend.models.enumerations.FulfillmentMode;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.PaymentMethod;
import com.nhcwash.backend.models.enumerations.PaymentProvider;
import com.nhcwash.backend.models.enumerations.PaymentStatus;
import com.nhcwash.backend.models.enumerations.ReviewStatus;
import com.nhcwash.backend.models.enumerations.SlotType;
import com.nhcwash.backend.repositories.ContactMessageRepository;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.ReviewRepository;
import com.nhcwash.backend.repositories.RoleRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.TimeSlotRepository;
import com.nhcwash.backend.repositories.UserAddressRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.InvoiceService;
import com.nhcwash.backend.util.AuditLog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * On-demand demo/large-scale data seeder. Runs ONLY under the {@code demo-seed} profile (never on a
 * normal boot) and ONLY once (sentinel account). Writes entities directly via repositories so it never
 * triggers any email (mail-safety), and backdates {@code @PrePersist}-forced timestamps via JDBC so the
 * data spreads realistically over the past 8 months. Additive only — existing rows are never modified.
 *
 * <p>Activate once with {@code SPRING_PROFILES_ACTIVE=dev,demo-seed} (or {@code prod,demo-seed}); remove the
 * profile afterwards and the app behaves 100% normally.
 */
@Component
@Profile("demo-seed")
@Order(1000)
@RequiredArgsConstructor
@Slf4j
public class DemoDataSeeder implements CommandLineRunner {

    private static final String SENTINEL_EMAIL = "demo.client001@example.com";
    private static final String SHARED_PASSWORD = "Demo2026!";
    private static final long RANDOM_SEED = 20260101L;

    private static final int CLIENT_COUNT = 120;
    private static final int EMPLOYEE_COUNT = 4;
    private static final int ORDER_COUNT = 180;
    private static final int REVIEW_TARGET = 90;
    private static final int CONTACT_COUNT = 110;
    private static final int WINDOW_DAYS = 8 * 30; // ~8 months

    /** Tables that are structurally small and exempt from the ≥100 rule (assignment exception). */
    private static final List<String> LIMITED_TABLES = List.of(
            "roles", "service_categories", "services", "global_settings", "site_languages",
            "site_translations", "recurring_slot_templates", "closure_periods", "api_keys",
            "password_reset_tokens");
    private static final List<String> ALL_TABLES = List.of(
            "users", "user_addresses", "orders", "order_items", "order_status_history", "payments",
            "invoices", "invoice_lines", "appointments", "time_slots", "reviews", "contact_messages",
            "roles", "service_categories", "services", "global_settings", "site_languages",
            "site_translations", "recurring_slot_templates", "closure_periods", "api_keys",
            "password_reset_tokens");

    private static final String[] FIRST_NAMES = {
            "Lucas", "Emma", "Nathan", "Louise", "Hugo", "Chloé", "Léa", "Adam", "Jade", "Noah",
            "Mila", "Gabriel", "Alice", "Arthur", "Camille", "Sofia", "Liam", "Manon", "Ethan", "Zoé",
            "Nolan", "Inès", "Tom", "Lina", "Raphaël", "Anaïs", "Maxime", "Juliette", "Théo", "Elena" };
    private static final String[] LAST_NAMES = {
            "Dubois", "Lambert", "Dupont", "Martin", "Janssens", "Peeters", "Maes", "Willems", "Claes",
            "Goossens", "Wouters", "De Smet", "Mercier", "Laurent", "Simon", "Michel", "Lefebvre",
            "Leroy", "Renard", "Dumont", "Fontaine", "Nguyen", "Bertrand", "Moreau", "Girard" };
    private static final String[] STREETS = {
            "Rue de la Loi", "Avenue Louise", "Chaussée de Wavre", "Rue Neuve", "Boulevard Anspach",
            "Rue Antoine Dansaert", "Avenue de Tervueren", "Rue du Marché aux Herbes", "Rue Haute",
            "Chaussée d'Ixelles", "Rue des Bouchers", "Avenue de la Toison d'Or" };
    private static final String[][] BRUSSELS = {
            {"1000", "Bruxelles"}, {"1050", "Ixelles"}, {"1060", "Saint-Gilles"}, {"1030", "Schaerbeek"},
            {"1040", "Etterbeek"}, {"1180", "Uccle"}, {"1200", "Woluwe-Saint-Lambert"}, {"1210", "Saint-Josse"} };
    private static final String[] LANGS = {"FR", "FR", "FR", "EN", "NL", "DE"}; // FR-weighted
    private static final String[] REVIEW_COMMENTS = {
            "Service impeccable, linge parfaitement repassé.", "Rapide et soigné, je recommande.",
            "Très pratique avec la collecte à domicile.", "Bon rapport qualité-prix.",
            "Personnel aimable, résultat nickel.", "Livraison à l'heure, tout était parfait.",
            "Excellent pour le pressing des costumes.", "Je suis cliente régulière, toujours satisfaite." };
    private static final String[] CONTACT_SUBJECTS = {
            "Question sur les délais", "Demande de devis", "Problème avec ma commande",
            "Horaires d'ouverture", "Collecte en entreprise", "Tache difficile" };
    private static final String[] CONTACT_MESSAGES = {
            "Bonjour, quels sont vos délais pour un costume ?", "Pouvez-vous me faire un devis pour du linge de maison ?",
            "Ma commande n'est pas encore prête, pouvez-vous vérifier ?", "Êtes-vous ouverts le samedi ?",
            "Proposez-vous un service pour les entreprises ?", "Comment traitez-vous les taches de gras ?" };

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserAddressRepository userAddressRepository;
    private final ServiceRepository serviceRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final OrderRepository orderRepository;
    private final ReviewRepository reviewRepository;
    private final ContactMessageRepository contactMessageRepository;
    private final InvoiceService invoiceService;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.findByEmail(SENTINEL_EMAIL).isPresent()) {
            AuditLog.info("AUDIT demo-seed skipped: sentinel {} already present (idempotent no-op)", SENTINEL_EMAIL);
            logCounts("DEMO-SEED (already seeded) counts");
            return;
        }
        logCounts("DEMO-SEED before-counts");
        Random rnd = new Random(RANDOM_SEED);
        LocalDateTime now = LocalDateTime.now();

        // --- catalogue (existing rows, reused) ---
        List<Service> purchasable = new ArrayList<>();
        for (Service s : serviceRepository.findAllForExport()) {
            if (Boolean.TRUE.equals(s.getIsActive()) && (s.getSystemCode() == null || s.getSystemCode().isBlank())) {
                purchasable.add(s);
            }
        }
        Service deliveryFee = serviceRepository.findBySystemCode(SystemServiceInitializer.DELIVERY_FEE_CODE).orElse(null);
        if (purchasable.isEmpty()) {
            AuditLog.warn("AUDIT demo-seed aborted: no purchasable services in catalogue");
            return;
        }
        Role clientRole = roleRepository.findByName(RoleNames.CLIENT).orElseThrow();
        Role employeeRole = roleRepository.findByName(RoleNames.EMPLOYEE).orElseThrow();
        String pwHash = passwordEncoder.encode(SHARED_PASSWORD); // one bcrypt hash, reused for all seeded accounts

        // Collected (id, timestamp) pairs for post-insert backdating of @PrePersist-forced columns.
        List<Object[]> userDates = new ArrayList<>();
        List<Object[]> orderDates = new ArrayList<>();
        List<Object[]> paymentDates = new ArrayList<>();
        List<Object[]> appointmentDates = new ArrayList<>();
        List<Object[]> invoiceDates = new ArrayList<>();

        // --- employees (admin-created → no self-consent, matching real employee accounts) ---
        for (int i = 1; i <= EMPLOYEE_COUNT; i++) {
            User e = new User();
            e.setFirstName(FIRST_NAMES[rnd.nextInt(FIRST_NAMES.length)]);
            e.setLastName(LAST_NAMES[rnd.nextInt(LAST_NAMES.length)]);
            e.setEmail(String.format("demo.emp%02d@example.com", i));
            e.setPhone(String.format("+32 48%01d %03d %03d", i % 10, 100 + i, 200 + i));
            e.setPasswordHash(pwHash);
            e.setPreferredLanguage("FR");
            e.setRole(employeeRole);
            e.setSubRole(i % 2 == 0 ? EmployeeSubRole.LIVRAISON : EmployeeSubRole.RECEPTION);
            e.setIsActive(true);
            LocalDateTime reg = now.minusDays(WINDOW_DAYS - rnd.nextInt(30));
            userRepository.save(e);
            userDates.add(new Object[]{reg, reg, null, null, e.getUserId()});
        }

        // --- clients (self-registered analog → consent timestamps set) ---
        List<User> clients = new ArrayList<>();
        List<UserAddress> clientDefaultAddress = new ArrayList<>();
        for (int i = 1; i <= CLIENT_COUNT; i++) {
            User c = new User();
            c.setFirstName(FIRST_NAMES[rnd.nextInt(FIRST_NAMES.length)]);
            c.setLastName(LAST_NAMES[rnd.nextInt(LAST_NAMES.length)]);
            c.setEmail(String.format("demo.client%03d@example.com", i));
            c.setPhone(String.format("+32 49%01d %03d %03d", i % 10, (i * 7) % 1000, (i * 13) % 1000));
            c.setPasswordHash(pwHash);
            c.setPreferredLanguage(LANGS[rnd.nextInt(LANGS.length)]);
            c.setRole(clientRole);
            c.setIsActive(true);
            LocalDateTime reg = now.minusDays(WINDOW_DAYS - rnd.nextInt(WINDOW_DAYS));
            userRepository.save(c);
            // consent backdated to registration date (mandatory-consent feature)
            userDates.add(new Object[]{reg, reg, reg, reg, c.getUserId()});
            clients.add(c);

            int addrCount = 1 + rnd.nextInt(2);
            UserAddress def = null;
            for (int a = 0; a < addrCount; a++) {
                UserAddress addr = new UserAddress();
                addr.setUser(c);
                addr.setLabel(a == 0 ? "Domicile" : "Bureau");
                addr.setStreet(STREETS[rnd.nextInt(STREETS.length)]);
                addr.setNumber(String.valueOf(1 + rnd.nextInt(200)));
                String[] pc = BRUSSELS[rnd.nextInt(BRUSSELS.length)];
                addr.setPostalCode(pc[0]);
                addr.setCity(pc[1]);
                addr.setCountry("Belgique");
                addr.setIsDefault(a == 0);
                userAddressRepository.save(addr);
                if (a == 0) def = addr;
            }
            clientDefaultAddress.add(def);
        }

        // --- orders (+ items, status history, appointments, payments, invoices) ---
        List<User> clientsWithDelivered = new ArrayList<>();
        for (int i = 0; i < ORDER_COUNT; i++) {
            int ci = rnd.nextInt(clients.size());
            User client = clients.get(ci);
            UserAddress addr = clientDefaultAddress.get(ci);
            LocalDateTime createdAt = now.minusDays(rnd.nextInt(WINDOW_DAYS)).withHour(9 + rnd.nextInt(8)).withMinute(0);
            int ageDays = (int) ChronoUnit.DAYS.between(createdAt, now);

            boolean cancelled = rnd.nextInt(100) < 8; // ~8%
            OrderStatus status;
            if (cancelled) {
                status = OrderStatus.CANCELLED;
            } else if (ageDays <= 2) {
                status = OrderStatus.RECEIVED;
            } else if (ageDays <= 4) {
                status = OrderStatus.PROCESSING;
            } else if (ageDays <= 6) {
                status = OrderStatus.READY;
            } else {
                status = OrderStatus.DELIVERED;
            }

            FulfillmentMode fulfillment = rnd.nextInt(100) < 70 ? FulfillmentMode.HOME_DELIVERY : FulfillmentMode.IN_STORE;
            // Le paiement sur place n'existe que pour un dépôt en atelier : la collecte et la livraison à
            // domicile exigent un règlement en ligne (règle appliquée par OrderService.createOrder). Le jeu
            // de démonstration s'écrit directement en base, il doit donc respecter la règle lui-même.
            CheckoutPaymentMode payMode = fulfillment == FulfillmentMode.HOME_DELIVERY || rnd.nextInt(100) < 65
                    ? CheckoutPaymentMode.ONLINE
                    : CheckoutPaymentMode.CASH_ON_SITE;
            String lang = client.getPreferredLanguage() != null ? client.getPreferredLanguage().toLowerCase() : "fr";

            com.nhcwash.backend.models.entities.Order order = new com.nhcwash.backend.models.entities.Order();
            order.setClient(client);
            order.setStatus(status);
            order.setFulfillmentMode(fulfillment);
            order.setCheckoutPaymentMode(payMode);
            order.setCheckoutLanguage(lang);
            order.setImmediateExecutionConsent(true);
            order.setInstructions(rnd.nextInt(100) < 30 ? "Merci de plier le linge." : null);

            BigDecimal total = BigDecimal.ZERO;
            int lineCount = 1 + rnd.nextInt(3);
            for (int l = 0; l < lineCount; l++) {
                Service svc = purchasable.get(rnd.nextInt(purchasable.size()));
                int qty = 1 + rnd.nextInt(6);
                total = total.add(addItem(order, svc, qty));
            }
            if (fulfillment == FulfillmentMode.HOME_DELIVERY && deliveryFee != null) {
                total = total.add(addItem(order, deliveryFee, 1));
            }
            order.setEstimatedTotal(total);
            boolean paid = !cancelled && status != OrderStatus.RECEIVED; // RECEIVED = just arrived, unpaid; else paid
            order.setFinalTotal(paid ? total : null);

            // status history with backdated timestamps
            buildStatusHistory(order, status, createdAt, payMode == CheckoutPaymentMode.ONLINE);

            // appointments in dedicated demo slots (past dates; capacity 5, one appointment each)
            int turnaround = 2;
            LocalDateTime pickupAt = createdAt.plusDays(1).withHour(10).withMinute(0);
            LocalDateTime deliveryAt = createdAt.plusDays(1 + turnaround).withHour(15).withMinute(0);
            TimeSlot pickupSlot = saveSlot(SlotType.PICKUP, pickupAt);
            AppointmentStatus apptStatus = cancelled ? AppointmentStatus.CANCELLED : AppointmentStatus.CONFIRMED;
            addAppointment(order, pickupSlot, addr, AppointmentType.PICKUP, apptStatus);
            if (fulfillment == FulfillmentMode.HOME_DELIVERY) {
                TimeSlot deliverySlot = saveSlot(SlotType.DELIVERY, deliveryAt);
                addAppointment(order, deliverySlot, addr, AppointmentType.DELIVERY, apptStatus);
            }

            // payment (SUCCEEDED) for paid orders
            Payment payment = null;
            if (paid) {
                payment = new Payment();
                payment.setOrder(order);
                payment.setAmount(total);
                payment.setCurrency("EUR");
                payment.setStatus(PaymentStatus.SUCCEEDED);
                if (payMode == CheckoutPaymentMode.ONLINE) {
                    payment.setProvider(PaymentProvider.STRIPE);
                    payment.setMethod(PaymentMethod.CARD);
                    payment.setProviderTxId("demo_pi_" + i);
                } else {
                    payment.setProvider(PaymentProvider.ONSITE);
                    payment.setMethod(rnd.nextInt(100) < 60 ? PaymentMethod.CASH : PaymentMethod.POS_TERMINAL);
                }
                payment.setPaidAt(createdAt.plusHours(1));
                order.getPayments().add(payment);
            }

            orderRepository.save(order); // cascades items, payments, appointments, status history
            orderDates.add(new Object[]{createdAt, createdAt, order.getOrderId()});
            for (Appointment ap : order.getAppointments()) {
                appointmentDates.add(new Object[]{createdAt, createdAt, ap.getAppointmentId()});
            }
            if (payment != null) {
                paymentDates.add(new Object[]{createdAt.plusHours(1), payment.getPaymentId()});
            }

            // invoice for paid orders (reuses InvoiceService — coherent VAT, correct language; no mail)
            if (paid) {
                invoiceService.createInvoiceForOrder(order);
                invoiceDates.add(new Object[]{createdAt.plusHours(1), "INV-" + order.getOrderId()});
            }
            if (status == OrderStatus.DELIVERED && !clientsWithDelivered.contains(client)) {
                clientsWithDelivered.add(client);
            }
        }

        // --- reviews (seeded clients with a delivered order; one per client; respects existing data) ---
        int reviews = 0;
        for (User client : clientsWithDelivered) {
            if (reviews >= REVIEW_TARGET) break;
            if (reviewRepository.existsByUser_UserId(client.getUserId())) continue;
            Review r = new Review();
            r.setUser(client);
            r.setRating(3 + rnd.nextInt(3));
            r.setComment(REVIEW_COMMENTS[rnd.nextInt(REVIEW_COMMENTS.length)]);
            r.setStatus(ReviewStatus.PUBLISHED);
            LocalDateTime when = now.minusDays(rnd.nextInt(WINDOW_DAYS / 2));
            r.setCreatedAt(when);
            r.setUpdatedAt(when);
            reviewRepository.save(r);
            reviews++;
        }

        // --- contact messages ---
        for (int i = 1; i <= CONTACT_COUNT; i++) {
            ContactMessage m = new ContactMessage();
            String fn = FIRST_NAMES[rnd.nextInt(FIRST_NAMES.length)];
            String ln = LAST_NAMES[rnd.nextInt(LAST_NAMES.length)];
            m.setName(fn + " " + ln);
            m.setEmail(String.format("demo.contact%03d@example.com", i));
            m.setPhone(rnd.nextInt(100) < 50 ? String.format("+32 47%01d %03d %03d", i % 10, i, i) : null);
            int si = rnd.nextInt(CONTACT_SUBJECTS.length);
            m.setSubject(CONTACT_SUBJECTS[si]);
            m.setMessage(CONTACT_MESSAGES[si]);
            m.setIsRead(rnd.nextInt(100) < 40);
            m.setCreatedAt(now.minusDays(rnd.nextInt(WINDOW_DAYS)));
            contactMessageRepository.save(m);
        }

        // Flush all pending JPA inserts to the DB so the native JDBC backdating (and the after-counts,
        // which also use JdbcTemplate) see the rows — same transaction, but JPA hasn't flushed yet.
        orderRepository.flush();

        // --- backdate @PrePersist-forced timestamps via JDBC ---
        jdbcTemplate.batchUpdate(
                "UPDATE users SET created_at=?, updated_at=?, terms_accepted_at=?, privacy_policy_accepted_at=? WHERE user_id=?",
                userDates);
        jdbcTemplate.batchUpdate("UPDATE orders SET created_at=?, updated_at=? WHERE order_id=?", orderDates);
        jdbcTemplate.batchUpdate("UPDATE payments SET created_at=? WHERE payment_id=?", paymentDates);
        jdbcTemplate.batchUpdate("UPDATE appointments SET created_at=?, updated_at=? WHERE appointment_id=?", appointmentDates);
        jdbcTemplate.batchUpdate("UPDATE invoices SET issued_at=? WHERE invoice_number=?", invoiceDates);

        AuditLog.info("AUDIT demo-seed complete: {} clients, {} employees, {} orders, {} reviews, {} contacts",
                CLIENT_COUNT, EMPLOYEE_COUNT, ORDER_COUNT, reviews, CONTACT_COUNT);
        logCounts("DEMO-SEED after-counts");
        flagUnderfilled();
    }

    /** Adds an order item priced from the catalogue; returns the line total (TTC). */
    private BigDecimal addItem(com.nhcwash.backend.models.entities.Order order, Service svc, int qty) {
        OrderItem it = new OrderItem();
        it.setOrder(order);
        it.setService(svc);
        it.setArticleType(svc.getName());
        it.setQuantity(qty);
        BigDecimal unit = svc.getBasePrice() != null ? svc.getBasePrice() : BigDecimal.ZERO;
        BigDecimal line = unit.multiply(BigDecimal.valueOf(qty));
        it.setUnitPriceEstimated(unit);
        it.setLineTotalEstimated(line);
        order.getItems().add(it);
        return line;
    }

    /** Builds a coherent, backdated status trail ending at {@code finalStatus}. */
    private void buildStatusHistory(com.nhcwash.backend.models.entities.Order order, OrderStatus finalStatus,
            LocalDateTime createdAt, boolean online) {
        List<OrderStatus> path = new ArrayList<>();
        if (finalStatus == OrderStatus.CANCELLED) {
            path.add(OrderStatus.CANCELLED);
        } else {
            if (online) path.add(OrderStatus.PAID);
            path.add(OrderStatus.RECEIVED);
            if (rank(finalStatus) >= rank(OrderStatus.PROCESSING)) path.add(OrderStatus.PROCESSING);
            if (rank(finalStatus) >= rank(OrderStatus.READY)) path.add(OrderStatus.READY);
            if (rank(finalStatus) >= rank(OrderStatus.DELIVERED)) path.add(OrderStatus.DELIVERED);
        }
        OrderStatus prev = OrderStatus.PENDING;
        LocalDateTime when = createdAt;
        for (OrderStatus s : path) {
            OrderStatusHistory h = new OrderStatusHistory(order, prev, s, "demo-seed", when);
            order.getStatusHistory().add(h);
            prev = s;
            when = when.plusHours(18); // deterministic step between transitions
        }
    }

    private static int rank(OrderStatus s) {
        return switch (s) {
            case PENDING -> 0;
            case PAID -> 1;
            case RECEIVED -> 2;
            case PROCESSING -> 3;
            case READY -> 4;
            case DELIVERED -> 5;
            case CANCELLED -> 6;
        };
    }

    private TimeSlot saveSlot(SlotType type, LocalDateTime startAt) {
        TimeSlot slot = new TimeSlot();
        slot.setSlotType(type);
        slot.setStartAt(startAt);
        slot.setEndAt(startAt.plusHours(2));
        slot.setCapacityMax(5);
        slot.setIsActive(true);
        return timeSlotRepository.save(slot);
    }

    private void addAppointment(com.nhcwash.backend.models.entities.Order order, TimeSlot slot, UserAddress addr,
            AppointmentType type, AppointmentStatus status) {
        Appointment ap = new Appointment();
        ap.setOrder(order);
        ap.setSlot(slot);
        ap.setAddress(addr);
        ap.setAppointmentType(type);
        ap.setStatus(status);
        order.getAppointments().add(ap);
    }

    private void logCounts(String title) {
        StringBuilder sb = new StringBuilder("\n===== ").append(title).append(" =====\n");
        for (String t : ALL_TABLES) {
            Long n = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + t, Long.class);
            sb.append(String.format("  %-24s %6d%n", t, n == null ? 0 : n));
        }
        log.info(sb.toString());
    }

    private void flagUnderfilled() {
        for (String t : ALL_TABLES) {
            if (LIMITED_TABLES.contains(t)) continue;
            Long n = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + t, Long.class);
            if (n != null && n < 100) {
                AuditLog.warn("AUDIT demo-seed WARNING: table {} still under 100 rows ({})", t, n);
            }
        }
    }
}

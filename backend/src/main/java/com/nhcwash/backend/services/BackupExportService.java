package com.nhcwash.backend.services;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.nhcwash.backend.models.dtos.GlobalSettingsDto;
import com.nhcwash.backend.models.entities.ContactMessage;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.OrderItem;
import com.nhcwash.backend.models.entities.Payment;
import com.nhcwash.backend.models.entities.ServiceCategory;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.PricingUnit;
import com.nhcwash.backend.repositories.ContactMessageRepository;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.ServiceCategoryRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.util.AuditLog;
import com.nhcwash.backend.util.SecurityUtils;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BackupExportService {

    private static final String BACKUP_SCHEMA = "nhcwash-backup-v1";

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final ServiceRepository serviceRepository;
    private final ServiceCategoryRepository serviceCategoryRepository;
    private final com.nhcwash.backend.repositories.ReviewRepository reviewRepository;
    private final com.nhcwash.backend.repositories.ReviewTranslationRepository reviewTranslationRepository;
    private final ContactMessageRepository contactMessageRepository;
    private final GlobalSettingsService globalSettingsService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public byte[] exportPortableJson() throws Exception {
        ObjectMapper mapper = objectMapper.copy();
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", "nhcwash-backup-v1");
        root.put("exportedAt", LocalDateTime.now().toString());

        List<Map<String, Object>> users = userRepository.findAllWithRoleForExport().stream()
                .map(this::userToMap)
                .collect(Collectors.toList());
        root.put("users", users);

        List<Map<String, Object>> orders = orderRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::orderToMap)
                .collect(Collectors.toList());
        root.put("orders", orders);

        List<Map<String, Object>> services = serviceRepository.findAllForExport().stream()
                .map(this::serviceToMap)
                .collect(Collectors.toList());
        root.put("services", services);

        List<Map<String, Object>> reviews = reviewRepository.findAllForExport().stream()
                .map(this::reviewToMap)
                .collect(Collectors.toList());
        root.put("reviews", reviews);

        List<Map<String, Object>> contactMessages = contactMessageRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::contactMessageToMap)
                .collect(Collectors.toList());
        root.put("contactMessages", contactMessages);

        GlobalSettingsDto settingsDto = globalSettingsService.getSettingsDto();
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("companyName", settingsDto.getCompanyName());
        settings.put("contactEmail", settingsDto.getContactEmail());
        settings.put("contactPhone", settingsDto.getContactPhone());
        settings.put("address", settingsDto.getAddress());
        settings.put("vatNumber", settingsDto.getVatNumber());
        settings.put("openingHoursDescription", settingsDto.getOpeningHoursDescription());
        settings.put("supportEmail", settingsDto.getSupportEmail());
        settings.put("minimumOrderAmount", decimalToPlain(settingsDto.getMinimumOrderAmount()));
        settings.put("deliveryFee", decimalToPlain(settingsDto.getDeliveryFee()));
        settings.put("freeDeliveryThreshold", decimalToPlain(settingsDto.getFreeDeliveryThreshold()));
        root.put("globalSettings", settings);

        return mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(root);
    }

    /**
     * Restores the safely-restorable parts of a {@code nhcwash-backup-v1} export: global settings and the
     * service catalogue (categories + services, upserted by name). Users and orders are intentionally NOT
     * restored — reimporting them would break referential integrity (stripped password hashes, foreign keys)
     * and conflict with the GDPR lifecycle. Returns a summary of what was applied.
     */
    @Transactional
    public Map<String, Object> importPortableJson(byte[] json) throws Exception {
        if (json == null || json.length == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fichier de sauvegarde vide");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fichier de sauvegarde illisible (JSON invalide)");
        }
        String schema = text(root, "schema");
        if (!BACKUP_SCHEMA.equals(schema)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Format de sauvegarde non reconnu (schéma attendu : " + BACKUP_SCHEMA + ")");
        }

        boolean settingsUpdated = false;
        JsonNode settings = root.path("globalSettings");
        if (settings.isObject() && text(settings, "companyName") != null) {
            GlobalSettingsDto dto = new GlobalSettingsDto();
            dto.setCompanyName(text(settings, "companyName"));
            dto.setContactEmail(text(settings, "contactEmail"));
            dto.setContactPhone(text(settings, "contactPhone"));
            dto.setAddress(text(settings, "address"));
            dto.setVatNumber(text(settings, "vatNumber"));
            dto.setOpeningHoursDescription(text(settings, "openingHoursDescription"));
            dto.setSupportEmail(text(settings, "supportEmail"));
            dto.setMinimumOrderAmount(decimal(settings, "minimumOrderAmount"));
            dto.setDeliveryFee(decimal(settings, "deliveryFee"));
            dto.setFreeDeliveryThreshold(decimal(settings, "freeDeliveryThreshold"));
            globalSettingsService.updateSettings(dto);
            settingsUpdated = true;
        }

        int servicesImported = 0;
        int categoriesCreated = 0;
        JsonNode services = root.path("services");
        if (services.isArray()) {
            Map<String, ServiceCategory> catByName = new HashMap<>();
            for (ServiceCategory c : serviceCategoryRepository.findAll()) {
                catByName.put(norm(c.getName()), c);
            }
            Map<String, com.nhcwash.backend.models.entities.Service> svcByName = new HashMap<>();
            for (com.nhcwash.backend.models.entities.Service sv : serviceRepository.findAllForExport()) {
                svcByName.put(norm(sv.getName()), sv);
            }

            for (JsonNode node : services) {
                String name = text(node, "name");
                if (name == null || name.isBlank()) {
                    continue;
                }
                ServiceCategory category = null;
                String categoryName = text(node, "categoryName");
                if (categoryName != null && !categoryName.isBlank()) {
                    category = catByName.get(norm(categoryName));
                    if (category == null) {
                        category = new ServiceCategory();
                        category.setName(categoryName.trim());
                        category.setNameTranslations(stringMap(node, "categoryNameTranslations"));
                        category = serviceCategoryRepository.save(category);
                        catByName.put(norm(categoryName), category);
                        categoriesCreated++;
                    }
                }

                com.nhcwash.backend.models.entities.Service svc = svcByName.get(norm(name));
                if (svc == null) {
                    svc = new com.nhcwash.backend.models.entities.Service();
                    svc.setName(name.trim());
                }
                svc.setDescription(text(node, "description"));
                svc.setBasePrice(decimal(node, "basePrice"));
                svc.setEstimatedDelayHours(intOrNull(node, "estimatedDelayHours"));
                svc.setIsActive(boolOrTrue(node, "isActive"));
                svc.setPricingUnit(pricingUnitOrDefault(node, "pricingUnit"));
                svc.setMinQuantity(intOrNull(node, "minQuantity"));
                svc.setSystemCode(text(node, "systemCode"));
                svc.setNameTranslations(stringMap(node, "nameTranslations"));
                svc.setDescriptionTranslations(stringMap(node, "descriptionTranslations"));
                if (category != null) {
                    svc.setCategory(category);
                }
                serviceRepository.save(svc);
                svcByName.put(norm(name), svc);
                servicesImported++;
            }
        }

        // Reviews: restore only when the author exists (matched by email) — one per client. Orphans whose
        // author isn't present are never silently dropped: their count + emails are logged.
        int reviewsImported = 0;
        java.util.List<String> orphanReviewEmails = new ArrayList<>();
        JsonNode reviews = root.path("reviews");
        if (reviews.isArray()) {
            for (JsonNode node : reviews) {
                String email = text(node, "authorEmail");
                if (email == null || email.isBlank()) {
                    continue;
                }
                User author = userRepository.findByEmail(email.trim()).orElse(null);
                if (author == null) {
                    orphanReviewEmails.add(email.trim());
                    continue;
                }
                if (reviewRepository.existsByUser_UserId(author.getUserId())) {
                    continue; // one review per client already present
                }
                com.nhcwash.backend.models.entities.Review r = new com.nhcwash.backend.models.entities.Review();
                r.setUser(author);
                Integer rating = intOrNull(node, "rating");
                r.setRating(rating != null ? rating : 5);
                r.setComment(text(node, "comment"));
                r.setStatus("HIDDEN".equalsIgnoreCase(text(node, "status"))
                        ? com.nhcwash.backend.models.enumerations.ReviewStatus.HIDDEN
                        : com.nhcwash.backend.models.enumerations.ReviewStatus.PUBLISHED);
                r.setHiddenReason(text(node, "hiddenReason"));
                r.setEdited(node.path("edited").asBoolean(false));
                LocalDateTime now = LocalDateTime.now();
                r.setCreatedAt(dateOr(node, "createdAt", now));
                r.setUpdatedAt(dateOr(node, "updatedAt", now));
                r.setHiddenAt(dateOr(node, "hiddenAt", null));
                reviewRepository.save(r);
                // Les traductions ne sont pas exportées (cache régénérable) : un avis réimporté doit donc
                // repartir sans aucune. En pratique c'est un no-op — la ligne vient d'être insérée avec un
                // identifiant neuf, rien ne peut y être rattaché — mais cela ferme définitivement le seul
                // scénario de résurrection concevable, la réutilisation d'un identifiant libéré par une
                // suppression. Le contrôle de hash rendrait de toute façon une telle ligne inutilisable.
                reviewTranslationRepository.deleteByReviewId(r.getReviewId());
                reviewsImported++;
            }
        }
        if (!orphanReviewEmails.isEmpty()) {
            AuditLog.warn("AUDIT backup-import reviews-skipped (author not found) count={} emails={}",
                    orphanReviewEmails.size(), orphanReviewEmails);
        }

        // Contact messages: standalone records (no FK), restored unless an identical row already exists
        // (matched by createdAt + email + subject) so re-importing the same backup is idempotent.
        int contactMessagesImported = 0;
        JsonNode contactMessages = root.path("contactMessages");
        if (contactMessages.isArray()) {
            for (JsonNode node : contactMessages) {
                String name = text(node, "name");
                String message = text(node, "message");
                String subject = text(node, "subject");
                if (name == null || name.isBlank() || message == null || message.isBlank()) {
                    continue;
                }
                String email = text(node, "email");
                LocalDateTime createdAt = dateOr(node, "createdAt", LocalDateTime.now());
                if (contactMessageRepository.existsByCreatedAtAndEmailAndSubject(createdAt, email, subject)) {
                    continue;
                }
                ContactMessage cm = new ContactMessage();
                cm.setName(name.trim());
                cm.setEmail(email);
                cm.setPhone(text(node, "phone"));
                cm.setSubject(subject != null ? subject.trim() : "");
                cm.setMessage(message.trim());
                cm.setIsRead(node.path("isRead").asBoolean(false));
                cm.setCreatedAt(createdAt);
                contactMessageRepository.save(cm);
                contactMessagesImported++;
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("schema", schema);
        summary.put("settingsUpdated", settingsUpdated);
        summary.put("categoriesCreated", categoriesCreated);
        summary.put("servicesImported", servicesImported);
        summary.put("reviewsImported", reviewsImported);
        summary.put("reviewsSkippedOrphan", orphanReviewEmails.size());
        summary.put("contactMessagesImported", contactMessagesImported);
        summary.put("usersSkipped", root.path("users").size());
        summary.put("ordersSkipped", root.path("orders").size());
        summary.put("note", "Utilisateurs et commandes ne sont pas restaurés (intégrité référentielle / RGPD). "
                + "Les avis sont restaurés uniquement si leur auteur existe (rapproché par e-mail).");
        AuditLog.info("AUDIT backup-import by={} settingsUpdated={} categoriesCreated={} servicesImported={} reviewsImported={} reviewsSkipped={}",
                SecurityUtils.currentUserEmailOrNull(), settingsUpdated, categoriesCreated, servicesImported,
                reviewsImported, orphanReviewEmails.size());
        return summary;
    }

    private Map<String, Object> contactMessageToMap(ContactMessage c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("name", c.getName());
        m.put("email", c.getEmail());
        m.put("phone", c.getPhone());
        m.put("subject", c.getSubject());
        m.put("message", c.getMessage());
        m.put("isRead", Boolean.TRUE.equals(c.getIsRead()));
        m.put("createdAt", c.getCreatedAt());
        return m;
    }

    private Map<String, Object> reviewToMap(com.nhcwash.backend.models.entities.Review r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("reviewId", r.getReviewId());
        m.put("authorEmail", r.getUser() != null ? r.getUser().getEmail() : null);
        m.put("rating", r.getRating());
        m.put("comment", r.getComment());
        m.put("status", r.getStatus() != null ? r.getStatus().name() : null);
        m.put("edited", r.isEdited());
        m.put("hiddenReason", r.getHiddenReason());
        m.put("hiddenAt", r.getHiddenAt());
        m.put("createdAt", r.getCreatedAt());
        m.put("updatedAt", r.getUpdatedAt());
        return m;
    }

    /** Parses an ISO LocalDateTime from a field, falling back to {@code fallback} on absence/parse error. */
    private static LocalDateTime dateOr(JsonNode node, String field, LocalDateTime fallback) {
        String s = text(node, field);
        if (s == null || s.isBlank()) {
            return fallback;
        }
        try {
            return LocalDateTime.parse(s);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        try {
            return new BigDecimal(v.asText());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer intOrNull(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? null : v.asInt();
    }

    /** Reads a {@code {"en":..,"nl":..}} object node into a String map; null when absent/blank. */
    private static java.util.Map<String, String> stringMap(JsonNode node, String field) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull() || !v.isObject()) {
            return null;
        }
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        v.fields().forEachRemaining(e -> {
            if (e.getValue() != null && !e.getValue().isNull()) {
                String s = e.getValue().asText();
                if (s != null && !s.isBlank()) {
                    out.put(e.getKey(), s);
                }
            }
        });
        return out.isEmpty() ? null : out;
    }

    private static boolean boolOrTrue(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() || v.asBoolean(true);
    }

    private static PricingUnit pricingUnitOrDefault(JsonNode node, String field) {
        String v = text(node, field);
        if (v == null || v.isBlank()) {
            return PricingUnit.PER_ITEM;
        }
        try {
            return PricingUnit.valueOf(v.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return PricingUnit.PER_ITEM;
        }
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase();
    }

    private Map<String, Object> userToMap(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", u.getUserId());
        m.put("email", u.getEmail());
        m.put("firstName", u.getFirstName());
        m.put("lastName", u.getLastName());
        m.put("phone", u.getPhone());
        m.put("role", u.getRole() != null ? u.getRole().getName() : null);
        m.put("subRole", u.getSubRole() != null ? u.getSubRole().name() : null);
        m.put("isActive", u.getIsActive());
        m.put("isDeleted", u.getIsDeleted());
        m.put("deletedAt", u.getDeletedAt());
        m.put("preferredLanguage", u.getPreferredLanguage());
        m.put("avatarUrl", u.getAvatarUrl());
        m.put("termsAcceptedAt", u.getTermsAcceptedAt());
        m.put("privacyPolicyAcceptedAt", u.getPrivacyPolicyAcceptedAt());
        m.put("createdAt", u.getCreatedAt());
        m.put("updatedAt", u.getUpdatedAt());
        return m;
    }

    private Map<String, Object> orderToMap(Order o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orderId", o.getOrderId());
        if (o.getClient() != null) {
            m.put("clientUserId", o.getClient().getUserId());
            m.put("clientEmail", o.getClient().getEmail());
        }
        m.put("createdAt", o.getCreatedAt());
        m.put("updatedAt", o.getUpdatedAt());
        m.put("status", o.getStatus() != null ? o.getStatus().name() : null);
        m.put("checkoutPaymentMode", o.getCheckoutPaymentMode() != null ? o.getCheckoutPaymentMode().name() : null);
        m.put("fulfillmentMode", o.getFulfillmentMode() != null ? o.getFulfillmentMode().name() : null);
        m.put("estimatedTotal", decimalToPlain(o.getEstimatedTotal()));
        m.put("finalTotal", decimalToPlain(o.getFinalTotal()));
        m.put("instructions", o.getInstructions());

        List<Map<String, Object>> items = new ArrayList<>();
        if (o.getItems() != null) {
            for (OrderItem it : o.getItems()) {
                items.add(orderItemToMap(it));
            }
        }
        m.put("items", items);

        List<Map<String, Object>> payments = new ArrayList<>();
        if (o.getPayments() != null) {
            for (Payment p : o.getPayments()) {
                payments.add(paymentToMap(p));
            }
        }
        m.put("payments", payments);
        return m;
    }

    private static Map<String, Object> orderItemToMap(OrderItem it) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orderItemId", it.getOrderItemId());
        if (it.getService() != null) {
            m.put("serviceId", it.getService().getServiceId());
            m.put("serviceName", it.getService().getName());
        }
        m.put("articleType", it.getArticleType());
        m.put("quantity", it.getQuantity());
        m.put("unitPriceEstimated", decimalToPlain(it.getUnitPriceEstimated()));
        m.put("lineTotalEstimated", decimalToPlain(it.getLineTotalEstimated()));
        return m;
    }

    private static Map<String, Object> paymentToMap(Payment p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("paymentId", p.getPaymentId());
        m.put("amount", decimalToPlain(p.getAmount()));
        m.put("currency", p.getCurrency());
        m.put("providerTxId", p.getProviderTxId());
        m.put("paidAt", p.getPaidAt());
        m.put("createdAt", p.getCreatedAt());
        m.put("provider", p.getProvider() != null ? p.getProvider().name() : null);
        m.put("method", p.getMethod() != null ? p.getMethod().name() : null);
        m.put("status", p.getStatus() != null ? p.getStatus().name() : null);
        return m;
    }

    private Map<String, Object> serviceToMap(com.nhcwash.backend.models.entities.Service s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("serviceId", s.getServiceId());
        m.put("name", s.getName());
        m.put("description", s.getDescription());
        m.put("basePrice", decimalToPlain(s.getBasePrice()));
        m.put("estimatedDelayHours", s.getEstimatedDelayHours());
        m.put("isActive", s.getIsActive());
        m.put("pricingUnit", s.getPricingUnit() != null ? s.getPricingUnit().name() : null);
        m.put("minQuantity", s.getMinQuantity());
        m.put("systemCode", s.getSystemCode());
        m.put("nameTranslations", s.getNameTranslations());
        m.put("descriptionTranslations", s.getDescriptionTranslations());
        if (s.getCategory() != null) {
            m.put("categoryId", s.getCategory().getCategoryId());
            m.put("categoryName", s.getCategory().getName());
            m.put("categoryNameTranslations", s.getCategory().getNameTranslations());
        }
        return m;
    }

    private static String decimalToPlain(BigDecimal v) {
        return v == null ? null : v.stripTrailingZeros().toPlainString();
    }
}

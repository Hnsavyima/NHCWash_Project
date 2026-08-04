package com.nhcwash.backend.models.dtos.DTOConvertor;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.hibernate.Hibernate;
import org.springframework.stereotype.Component;

import com.nhcwash.backend.models.dtos.AdminUserListDTO;
import com.nhcwash.backend.models.dtos.AppointmentDTO;
import com.nhcwash.backend.models.dtos.ClosurePeriodDto;
import com.nhcwash.backend.models.dtos.ContactMessageDTO;
import com.nhcwash.backend.models.dtos.RecurringSlotTemplateDto;
import com.nhcwash.backend.models.dtos.InvoiceDTO;
import com.nhcwash.backend.models.dtos.StaffCustomerDTO;
import com.nhcwash.backend.models.dtos.StaffPlanningAppointmentDTO;
import com.nhcwash.backend.models.dtos.InvoiceLineDTO;
import com.nhcwash.backend.models.dtos.OrderDTO;
import com.nhcwash.backend.models.dtos.OrderItemDTO;
import com.nhcwash.backend.models.dtos.OrderStatusHistoryDTO;
import com.nhcwash.backend.models.dtos.PaymentDTO;
import com.nhcwash.backend.models.dtos.ServiceDTO;
import com.nhcwash.backend.models.dtos.StaffNotificationDTO;
import com.nhcwash.backend.models.dtos.TimeSlotDTO;
import com.nhcwash.backend.models.dtos.UserAddressDTO;
import com.nhcwash.backend.models.dtos.UserDTO;
import com.nhcwash.backend.models.entities.Appointment;
import com.nhcwash.backend.models.entities.ClosurePeriod;
import com.nhcwash.backend.models.entities.ContactMessage;
import com.nhcwash.backend.models.entities.Invoice;
import com.nhcwash.backend.models.entities.RecurringSlotTemplate;
import com.nhcwash.backend.models.entities.InvoiceLine;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.Payment;
import com.nhcwash.backend.models.enumerations.OrderStatus;
import com.nhcwash.backend.models.enumerations.PaymentStatus;
import com.nhcwash.backend.models.entities.Service;
import com.nhcwash.backend.models.entities.StaffNotification;
import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.entities.UserAddress;
import com.nhcwash.backend.util.LanguagePreference;
import com.nhcwash.backend.util.TranslationResolver;
import com.nhcwash.backend.util.TurnaroundCalculator;

@Component
public class DtoConverter {

    // Convertit User vers UserDTO
    public UserDTO toUserDto(User user) {
        if (user == null) return null;

        UserDTO dto = new UserDTO();
        dto.setId(user.getUserId());
        dto.setEmail(user.getEmail());
        dto.setFirstName(user.getFirstName());
        dto.setLastName(user.getLastName());
        dto.setPhone(user.getPhone());
        dto.setPreferredLanguage(LanguagePreference.normalize(user.getPreferredLanguage()));
        dto.setAvatarUrl(user.getAvatarUrl());

        Set<String> roleNames = user.getRole() != null
                ? Set.of(user.getRole().getName())
                : Set.of();
        dto.setRoles(roleNames);
        dto.setSubRole(user.getSubRole() != null ? user.getSubRole().name() : null);
        dto.setTermsAcceptedAt(user.getTermsAcceptedAt() != null ? user.getTermsAcceptedAt().toString() : null);
        dto.setPrivacyPolicyAcceptedAt(
                user.getPrivacyPolicyAcceptedAt() != null ? user.getPrivacyPolicyAcceptedAt().toString() : null);

        return dto;
    }

    public TimeSlotDTO toTimeSlotDto(TimeSlot slot, Integer remainingCapacity) {
        if (slot == null) return null;
        TimeSlotDTO dto = new TimeSlotDTO();
        dto.setId(slot.getSlotId());
        dto.setSlotType(slot.getSlotType());
        dto.setStartAt(slot.getStartAt());
        dto.setEndAt(slot.getEndAt());
        dto.setCapacityMax(slot.getCapacityMax());
        dto.setRemainingCapacity(remainingCapacity);
        dto.setActive(slot.getIsActive());
        return dto;
    }

    public RecurringSlotTemplateDto toRecurringSlotTemplateDto(RecurringSlotTemplate template) {
        if (template == null) return null;
        RecurringSlotTemplateDto dto = new RecurringSlotTemplateDto();
        dto.setId(template.getTemplateId());
        dto.setDayOfWeek(template.getDayOfWeek());
        dto.setSlotType(template.getSlotType());
        dto.setStartTime(template.getStartTime());
        dto.setEndTime(template.getEndTime());
        dto.setCapacityMax(template.getCapacityMax());
        dto.setActive(template.getIsActive());
        return dto;
    }

    public ClosurePeriodDto toClosurePeriodDto(ClosurePeriod period) {
        if (period == null) return null;
        ClosurePeriodDto dto = new ClosurePeriodDto();
        dto.setId(period.getClosureId());
        dto.setStartDate(period.getStartDate());
        dto.setEndDate(period.getEndDate());
        dto.setReason(period.getReason());
        return dto;
    }

    public AppointmentDTO toAppointmentDto(Appointment appointment) {
        if (appointment == null) return null;
        AppointmentDTO dto = new AppointmentDTO();
        dto.setId(appointment.getAppointmentId());
        dto.setOrderId(appointment.getOrder() != null ? appointment.getOrder().getOrderId() : null);
        dto.setTimeSlotId(appointment.getSlot() != null ? appointment.getSlot().getSlotId() : null);
        dto.setAddressId(appointment.getAddress() != null ? appointment.getAddress().getAddressId() : null);
        dto.setAppointmentType(appointment.getAppointmentType());
        dto.setStatus(appointment.getStatus());
        dto.setCreatedAt(appointment.getCreatedAt());
        dto.setUpdatedAt(appointment.getUpdatedAt());
        return dto;
    }

    public UserAddressDTO toUserAddressDto(UserAddress address) {
        if (address == null) return null;
        UserAddressDTO dto = new UserAddressDTO();
        dto.setId(address.getAddressId());
        dto.setLabel(address.getLabel());
        dto.setStreet(address.getStreet());
        dto.setNumber(address.getNumber());
        dto.setBox(address.getBox());
        dto.setPostalCode(address.getPostalCode());
        dto.setCity(address.getCity());
        dto.setCountry(address.getCountry());
        dto.setDefaultAddress(address.getIsDefault());
        return dto;
    }

    public ServiceDTO toServiceDto(Service s, String lang) {
        if (s == null) return null;
        ServiceDTO dto = new ServiceDTO();
        dto.setId(s.getServiceId());
        dto.setPrice(s.getBasePrice() != null ? s.getBasePrice().doubleValue() : null);
        // Server-side i18n resolution: requested lang → translation if present, else French base (never blank/key).
        dto.setName(TranslationResolver.resolve(s.getName(), s.getNameTranslations(), lang));
        dto.setBaseName(s.getName()); // French base name, language-independent (client picks the service icon from it)
        dto.setDescription(TranslationResolver.resolve(s.getDescription(), s.getDescriptionTranslations(), lang));
        dto.setActive(s.getIsActive());
        dto.setCategoryId(s.getCategory() != null ? s.getCategory().getCategoryId() : null);
        dto.setEstimatedDelayHours(s.getEstimatedDelayHours());
        dto.setPricingUnit(s.getPricingUnit() != null ? s.getPricingUnit().name() : null);
        dto.setMinQuantity(s.getMinQuantity());
        dto.setSystemCode(s.getSystemCode());
        dto.setNameTranslations(s.getNameTranslations());
        dto.setDescriptionTranslations(s.getDescriptionTranslations());
        return dto;
    }



    // À ajouter dans votre classe DtoConverter existante

    public OrderDTO toOrderDto(Order order, String lang) {
        if (order == null) return null;

        OrderDTO dto = new OrderDTO();
        dto.setId(order.getOrderId());
        dto.setStatus(order.getStatus() != null ? order.getStatus().name() : null);
        dto.setTotalPrice(order.getFinalTotal() != null ? order.getFinalTotal().doubleValue() : null);
        dto.setCreatedAt(order.getCreatedAt() != null ? order.getCreatedAt().toString() : null);
        dto.setInstructions(order.getInstructions());
        dto.setImmediateExecutionConsent(order.isImmediateExecutionConsent());
        dto.setCheckoutPaymentMode(order.getCheckoutPaymentMode() != null ? order.getCheckoutPaymentMode().name() : "ONLINE");
        dto.setFulfillmentMode(order.getFulfillmentMode() != null ? order.getFulfillmentMode().name() : "HOME_DELIVERY");
        dto.setTurnaroundHours(TurnaroundCalculator.computeTurnaroundHours(order));
        String paymentStatus = "PENDING";
        String paymentMethod = null;
        if (order.getPayments() != null && !order.getPayments().isEmpty()) {
            var refunded = order.getPayments().stream()
                    .filter(p -> p.getStatus() == PaymentStatus.REFUNDED)
                    .max(Comparator.comparing(Payment::getPaymentId, Comparator.nullsFirst(Long::compareTo)));
            if (refunded.isPresent()) {
                Payment p = refunded.get();
                paymentStatus = PaymentStatus.REFUNDED.name();
                if (p.getMethod() != null) {
                    paymentMethod = p.getMethod().name();
                }
            } else {
                var succeeded = order.getPayments().stream()
                        .filter(p -> p.getStatus() == PaymentStatus.SUCCEEDED)
                        .max(Comparator.comparing(Payment::getPaymentId, Comparator.nullsFirst(Long::compareTo)));
                if (succeeded.isPresent()) {
                    Payment p = succeeded.get();
                    paymentStatus = PaymentStatus.SUCCEEDED.name();
                    if (p.getMethod() != null) {
                        paymentMethod = p.getMethod().name();
                    }
                } else {
                    paymentStatus = order.getPayments().stream()
                            .max(Comparator.comparing(Payment::getPaymentId, Comparator.nullsFirst(Long::compareTo)))
                            .map(p -> p.getStatus().name())
                            .orElse("PENDING");
                }
            }
        }
        if (order.getRefundDate() == null
                && !PaymentStatus.REFUNDED.name().equals(paymentStatus)
                && !PaymentStatus.SUCCEEDED.name().equals(paymentStatus)
                && (order.getStatus() == OrderStatus.PAID || order.getStatus() == OrderStatus.DELIVERED)) {
            paymentStatus = "PAID";
        }
        dto.setPaymentStatus(paymentStatus);
        dto.setPaymentMethod(paymentMethod);
        if (order.getRefundDate() != null) {
            dto.setRefundDate(order.getRefundDate().toString());
        }
        dto.setRefundMethod(order.getRefundMethod());
        dto.setRefundReference(order.getRefundReference());

        List<OrderItemDTO> itemDtos = order.getItems().stream().map(item -> {
            OrderItemDTO itemDto = new OrderItemDTO();
            Service svc = item.getService();
            // serviceName = the immutable French snapshot; resolvedServiceName = live per-language display.
            // Deleted-service safety: fall back to the captured articleType when the relation is gone.
            itemDto.setServiceName(item.getArticleType() != null ? item.getArticleType()
                    : (svc != null ? svc.getName() : null));
            String resolved = svc != null
                    ? TranslationResolver.resolve(svc.getName(), svc.getNameTranslations(), lang)
                    : item.getArticleType();
            itemDto.setResolvedServiceName(resolved != null ? resolved : item.getArticleType());
            itemDto.setQuantity(item.getQuantity());
            itemDto.setUnitPrice(item.getUnitPriceEstimated() != null
                    ? item.getUnitPriceEstimated().doubleValue() : null);
            return itemDto;
        }).collect(Collectors.toList());

        dto.setItems(itemDtos);
        if (order.getClient() != null) {
            User c = order.getClient();
            dto.setClientFirstName(c.getFirstName());
            dto.setClientLastName(c.getLastName());
            dto.setClientEmail(c.getEmail());
            String fn = c.getFirstName() != null ? c.getFirstName().trim() : "";
            String ln = c.getLastName() != null ? c.getLastName().trim() : "";
            String full = (fn + " " + ln).trim();
            dto.setClientName(full.isEmpty() ? c.getEmail() : full);
        }

        // Only map the trail when it was loaded (single-order views); avoids lazy-init errors on list views.
        if (Hibernate.isInitialized(order.getStatusHistory()) && order.getStatusHistory() != null) {
            dto.setStatusHistory(order.getStatusHistory().stream().map(h -> {
                OrderStatusHistoryDTO hd = new OrderStatusHistoryDTO();
                hd.setOldStatus(h.getOldStatus() != null ? h.getOldStatus().name() : null);
                hd.setNewStatus(h.getNewStatus() != null ? h.getNewStatus().name() : null);
                hd.setChangedBy(h.getChangedBy());
                hd.setChangedAt(h.getChangedAt() != null ? h.getChangedAt().toString() : null);
                return hd;
            }).collect(Collectors.toList()));
        }
        return dto;
    }

    public PaymentDTO toPaymentDto(Payment payment) {
        if (payment == null) return null;
        PaymentDTO dto = new PaymentDTO();
        dto.setId(payment.getPaymentId());
        dto.setOrderId(payment.getOrder() != null ? payment.getOrder().getOrderId() : null);
        dto.setAmount(payment.getAmount());
        dto.setCurrency(payment.getCurrency());
        dto.setProvider(payment.getProvider());
        dto.setMethod(payment.getMethod());
        dto.setStatus(payment.getStatus());
        dto.setProviderTxId(payment.getProviderTxId());
        dto.setPaidAt(payment.getPaidAt());
        dto.setCreatedAt(payment.getCreatedAt());
        return dto;
    }

    public InvoiceLineDTO toInvoiceLineDto(InvoiceLine line) {
        if (line == null) return null;
        InvoiceLineDTO dto = new InvoiceLineDTO();
        dto.setId(line.getInvoiceLineId());
        dto.setLabel(line.getLabel());
        dto.setQuantity(line.getQuantity());
        dto.setUnitPrice(line.getUnitPrice());
        dto.setLineTotal(line.getLineTotal());
        return dto;
    }

    public InvoiceDTO toInvoiceDto(Invoice invoice) {
        if (invoice == null) return null;
        InvoiceDTO dto = new InvoiceDTO();
        dto.setId(invoice.getInvoiceId());
        dto.setOrderId(invoice.getOrder() != null ? invoice.getOrder().getOrderId() : null);
        dto.setInvoiceNumber(invoice.getInvoiceNumber());
        dto.setIssuedAt(invoice.getIssuedAt());
        dto.setVatRate(invoice.getVatRate());
        dto.setSubtotal(invoice.getSubtotal());
        dto.setVatAmount(invoice.getVatAmount());
        dto.setTotal(invoice.getTotal());
        dto.setPdfPath(invoice.getPdfPath());
        if (invoice.getLines() != null) {
            dto.setLines(invoice.getLines().stream().map(this::toInvoiceLineDto).collect(Collectors.toList()));
        }
        return dto;
    }

    public AdminUserListDTO toAdminUserListDto(User user) {
        if (user == null) return null;
        AdminUserListDTO dto = new AdminUserListDTO();
        dto.setId(user.getUserId());
        dto.setEmail(user.getEmail());
        dto.setFirstName(user.getFirstName());
        dto.setLastName(user.getLastName());
        dto.setPreferredLanguage(user.getPreferredLanguage());
        dto.setRoles(user.getRole() != null ? Set.of(user.getRole().getName()) : Set.of());
        dto.setSubRole(user.getSubRole() != null ? user.getSubRole().name() : null);
        dto.setActive(Boolean.TRUE.equals(user.getIsActive()));
        dto.setDeleted(Boolean.TRUE.equals(user.getIsDeleted()) || user.getDeletedAt() != null);
        dto.setDeletedAt(user.getDeletedAt());
        dto.setSuspensionReason(user.getSuspensionReason());
        return dto;
    }

    /**
     * Fiche client pour l'annuaire du personnel. Volontairement séparée de
     * {@code toAdminUserListDto} : aucun attribut d'administration (rôle, état, archivage) n'est copié.
     * {@code defaultAddressSummary} est résolu en lot par l'appelant.
     */
    public StaffCustomerDTO toStaffCustomerDto(User user, String defaultAddressSummary) {
        if (user == null) return null;
        StaffCustomerDTO dto = new StaffCustomerDTO();
        dto.setId(user.getUserId());
        dto.setFirstName(user.getFirstName());
        dto.setLastName(user.getLastName());
        dto.setEmail(user.getEmail());
        dto.setPhone(user.getPhone());
        dto.setDefaultAddressSummary(defaultAddressSummary);
        return dto;
    }

    public StaffPlanningAppointmentDTO toStaffPlanningAppointmentDto(Appointment a) {
        if (a == null) return null;
        StaffPlanningAppointmentDTO dto = new StaffPlanningAppointmentDTO();
        dto.setId(a.getAppointmentId());
        dto.setOrderId(a.getOrder() != null ? a.getOrder().getOrderId() : null);
        dto.setAppointmentType(a.getAppointmentType() != null ? a.getAppointmentType().name() : null);
        dto.setStatus(a.getStatus() != null ? a.getStatus().name() : null);
        if (a.getOrder() != null) {
            dto.setFulfillmentMode(a.getOrder().getFulfillmentMode() != null
                    ? a.getOrder().getFulfillmentMode().name() : "HOME_DELIVERY");
        }
        if (a.getSlot() != null) {
            dto.setSlotStartAt(a.getSlot().getStartAt() != null ? a.getSlot().getStartAt().toString() : null);
            dto.setSlotEndAt(a.getSlot().getEndAt() != null ? a.getSlot().getEndAt().toString() : null);
            dto.setSlotType(a.getSlot().getSlotType() != null ? a.getSlot().getSlotType().name() : null);
        }
        if (a.getOrder() != null && a.getOrder().getClient() != null) {
            User c = a.getOrder().getClient();
            dto.setClientName((c.getFirstName() + " " + c.getLastName()).trim());
        }
        if (a.getAddress() != null) {
            var addr = a.getAddress();
            dto.setAddressSummary(
                    java.util.stream.Stream.of(addr.getStreet(), addr.getPostalCode(), addr.getCity(), addr.getCountry())
                            .filter(x -> x != null && !x.isBlank())
                            .collect(Collectors.joining(", ")));
        }
        return dto;
    }

    // ===== Reviews =====

    /** Public display name: first name + last-name initial, e.g. "Marie D." — never the email or full surname. */
    public static String reviewDisplayName(User u) {
        if (u == null) {
            return "Client";
        }
        String first = u.getFirstName() != null ? u.getFirstName().trim() : "";
        String last = u.getLastName() != null ? u.getLastName().trim() : "";
        if (first.isEmpty() && last.isEmpty()) {
            return "Client";
        }
        String initial = last.isEmpty() ? "" : (" " + Character.toUpperCase(last.charAt(0)) + ".");
        return (first.isEmpty() ? last : first) + (first.isEmpty() ? "" : initial);
    }

    public com.nhcwash.backend.models.dtos.ReviewPublicDTO toReviewPublicDto(
            com.nhcwash.backend.models.entities.Review r) {
        if (r == null) return null;
        com.nhcwash.backend.models.dtos.ReviewPublicDTO dto = new com.nhcwash.backend.models.dtos.ReviewPublicDTO();
        dto.setId(r.getReviewId());
        dto.setRating(r.getRating() != null ? r.getRating() : 0);
        dto.setComment(r.getComment());
        dto.setDisplayName(reviewDisplayName(r.getUser()));
        dto.setCreatedAt(r.getCreatedAt() != null ? r.getCreatedAt().toString() : null);
        dto.setEdited(r.isEdited());
        dto.setVerified(true);
        return dto;
    }

    public com.nhcwash.backend.models.dtos.ReviewOwnDTO toReviewOwnDto(
            com.nhcwash.backend.models.entities.Review r) {
        if (r == null) return null;
        com.nhcwash.backend.models.dtos.ReviewOwnDTO dto = new com.nhcwash.backend.models.dtos.ReviewOwnDTO();
        dto.setId(r.getReviewId());
        dto.setRating(r.getRating() != null ? r.getRating() : 0);
        dto.setComment(r.getComment());
        dto.setStatus(r.getStatus() != null ? r.getStatus().name() : null);
        dto.setEdited(r.isEdited());
        dto.setCreatedAt(r.getCreatedAt() != null ? r.getCreatedAt().toString() : null);
        dto.setUpdatedAt(r.getUpdatedAt() != null ? r.getUpdatedAt().toString() : null);
        return dto;
    }

    public com.nhcwash.backend.models.dtos.ReviewAdminDTO toReviewAdminDto(
            com.nhcwash.backend.models.entities.Review r) {
        if (r == null) return null;
        com.nhcwash.backend.models.dtos.ReviewAdminDTO dto = new com.nhcwash.backend.models.dtos.ReviewAdminDTO();
        dto.setId(r.getReviewId());
        dto.setRating(r.getRating() != null ? r.getRating() : 0);
        dto.setComment(r.getComment());
        dto.setStatus(r.getStatus() != null ? r.getStatus().name() : null);
        dto.setHiddenReason(r.getHiddenReason());
        dto.setHiddenAt(r.getHiddenAt() != null ? r.getHiddenAt().toString() : null);
        if (r.getUser() != null) {
            User u = r.getUser();
            dto.setAuthorName(((u.getFirstName() != null ? u.getFirstName() : "") + " "
                    + (u.getLastName() != null ? u.getLastName() : "")).trim());
            dto.setAuthorEmail(u.getEmail());
        }
        dto.setEdited(r.isEdited());
        dto.setCreatedAt(r.getCreatedAt() != null ? r.getCreatedAt().toString() : null);
        dto.setUpdatedAt(r.getUpdatedAt() != null ? r.getUpdatedAt().toString() : null);
        return dto;
    }

    public ContactMessageDTO toContactMessageDto(ContactMessage c) {
        ContactMessageDTO dto = new ContactMessageDTO();
        dto.setId(c.getId());
        dto.setName(c.getName());
        dto.setEmail(c.getEmail());
        dto.setPhone(c.getPhone());
        dto.setSubject(c.getSubject());
        dto.setMessage(c.getMessage());
        dto.setCreatedAt(c.getCreatedAt() != null ? c.getCreatedAt().toString() : null);
        dto.setRead(Boolean.TRUE.equals(c.getIsRead()));
        return dto;
    }

    /**
     * Notification back-office. {@code readAt} est celui de la ligne du destinataire : ce DTO ne peut donc
     * pas véhiculer l'état de lecture d'un autre membre du personnel.
     *
     * <p>Les données client se limitent au nom d'affichage déjà montré par la liste déroulante, avec le même
     * repli que {@link #toOrderDto} (nom complet, sinon email).
     */
    public StaffNotificationDTO toStaffNotificationDto(StaffNotification n) {
        StaffNotificationDTO dto = new StaffNotificationDTO();
        dto.setId(n.getNotificationId());
        dto.setType(n.getType() != null ? n.getType().name() : null);
        dto.setCreatedAt(n.getCreatedAt() != null ? n.getCreatedAt().toString() : null);
        dto.setReadAt(n.getReadAt() != null ? n.getReadAt().toString() : null);

        Order order = n.getOrder();
        if (order != null) {
            dto.setOrderId(order.getOrderId());
            dto.setOrderReference(orderReference(order.getOrderId()));
            dto.setTotalAmount(order.getTotalAmount());
            dto.setOrderStatus(order.getStatus() != null ? order.getStatus().name() : null);
            User c = order.getClient();
            if (c != null) {
                String fn = c.getFirstName() != null ? c.getFirstName().trim() : "";
                String ln = c.getLastName() != null ? c.getLastName().trim() : "";
                String full = (fn + " " + ln).trim();
                dto.setClientName(full.isEmpty() ? c.getEmail() : full);
            }
        }
        return dto;
    }

    /** Référence publique d'une commande — même format que les PDF de facture ({@code CMD-007}). */
    private static String orderReference(Long orderId) {
        return orderId != null ? "CMD-" + String.format("%03d", orderId) : null;
    }
}

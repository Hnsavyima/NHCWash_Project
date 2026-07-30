package com.nhcwash.backend.services;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.InvoiceDTO;
import com.nhcwash.backend.models.dtos.OrderDTO;
import com.nhcwash.backend.models.dtos.PersonalDataExportDTO;
import com.nhcwash.backend.models.entities.Order;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.repositories.AppointmentRepository;
import com.nhcwash.backend.repositories.InvoiceRepository;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.UserAddressRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.util.AuditLog;

import lombok.RequiredArgsConstructor;

/** GDPR self-service operations: personal-data export (right of access / portability, N5). */
@Service
@RequiredArgsConstructor
public class GdprService {

    private static final String EXPORT_LANG = "FR";

    private final UserRepository userRepository;
    private final UserAddressRepository userAddressRepository;
    private final OrderRepository orderRepository;
    private final AppointmentRepository appointmentRepository;
    private final InvoiceRepository invoiceRepository;
    private final DtoConverter dtoConverter;

    /** Assembles every piece of personal data held about the user into a portable structure. */
    @Transactional(readOnly = true)
    public PersonalDataExportDTO exportMyData(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Non authentifié");
        }
        User user = userRepository.findByEmail(email.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
        Long userId = user.getUserId();

        PersonalDataExportDTO out = new PersonalDataExportDTO();
        out.setExportedAt(LocalDateTime.now().toString());
        out.setProfile(dtoConverter.toUserDto(user));

        out.setAddresses(userAddressRepository.findByUser_UserIdOrderByIsDefaultDescAddressIdAsc(userId).stream()
                .map(dtoConverter::toUserAddressDto)
                .collect(Collectors.toList()));

        List<OrderDTO> orderDtos = new ArrayList<>();
        List<InvoiceDTO> invoiceDtos = new ArrayList<>();
        for (Order summary : orderRepository.findByClient_UserIdOrderByCreatedAtDesc(userId)) {
            Order order = orderRepository.findWithDetailsById(summary.getOrderId()).orElse(summary);
            order.getStatusHistory().size(); // load trail within the transaction
            orderDtos.add(dtoConverter.toOrderDto(order, EXPORT_LANG));
            invoiceRepository.findByOrder_OrderId(order.getOrderId())
                    .ifPresent(inv -> invoiceDtos.add(dtoConverter.toInvoiceDto(inv)));
        }
        out.setOrders(orderDtos);
        out.setInvoices(invoiceDtos);

        out.setAppointments(appointmentRepository.findWithDetailsByClientUserId(userId).stream()
                .map(dtoConverter::toAppointmentDto)
                .collect(Collectors.toList()));

        AuditLog.info("AUDIT gdpr-data-export userId={}", userId);
        return out;
    }
}

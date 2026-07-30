package com.nhcwash.backend.services;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.ContactMessageDTO;
import com.nhcwash.backend.models.dtos.ContactRequest;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.entities.ContactMessage;
import com.nhcwash.backend.repositories.ContactMessageRepository;
import com.nhcwash.backend.util.Messages;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Handles contact-form submissions. The inquiry is <strong>persisted first</strong>; the admin
 * notification email is then attempted on a best-effort basis so a mail/SMTP failure never rolls back
 * the save nor fails the request.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ContactService {

    private final ContactMessageRepository contactMessageRepository;
    private final MailService mailService;
    private final DtoConverter dtoConverter;

    @Value("${app.admin.email:}")
    private String adminEmail;

    /** Fallback so dev SMTP can still receive contact mail when {@code app.admin.email} is blank. */
    @Value("${spring.mail.username:}")
    private String smtpUsername;

    /**
     * Persists the inquiry then attempts a best-effort admin notification.
     *
     * @throws ResponseStatusException 400 when neither an email nor a phone is provided.
     */
    public void submit(ContactRequest request) {
        String email = trimToNull(request.getEmail());
        String phone = trimToNull(request.getPhone());
        if (email == null && phone == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    Messages.get("error.contact.emailOrPhoneRequired"));
        }

        ContactMessage entity = new ContactMessage();
        entity.setName(request.getName().trim());
        entity.setEmail(email);
        entity.setPhone(phone);
        entity.setSubject(request.getSubject().trim());
        entity.setMessage(request.getMessage().trim());
        contactMessageRepository.save(entity);

        String admin = resolveAdminEmail();
        if (admin.isBlank()) {
            log.info("Contact message #{} saved; no admin address configured, notification skipped", entity.getId());
            return;
        }
        try {
            mailService.sendContactInquiry(admin, request);
        } catch (Exception e) {
            log.warn("Contact message #{} saved but notification failed: {}", entity.getId(), e.getMessage());
        }
    }

    /** Back-office: all contact messages, newest first. */
    @Transactional(readOnly = true)
    public List<ContactMessageDTO> listMessages() {
        return contactMessageRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(dtoConverter::toContactMessageDto)
                .collect(Collectors.toList());
    }

    /** Number of unread messages (for a nav badge / dashboard tile). */
    @Transactional(readOnly = true)
    public long unreadCount() {
        return contactMessageRepository.countByIsReadFalse();
    }

    /**
     * Marks a message read. Idempotent: re-marking an already-read message is a no-op that still
     * returns the current state.
     *
     * @throws ResponseStatusException 404 when no message has that id.
     */
    @Transactional
    public ContactMessageDTO markRead(Long id) {
        ContactMessage msg = contactMessageRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Message introuvable"));
        if (!Boolean.TRUE.equals(msg.getIsRead())) {
            msg.setIsRead(true);
            contactMessageRepository.save(msg);
        }
        return dtoConverter.toContactMessageDto(msg);
    }

    private String resolveAdminEmail() {
        String admin = adminEmail != null ? adminEmail.trim() : "";
        if (admin.isBlank() && smtpUsername != null && !smtpUsername.isBlank()) {
            admin = smtpUsername.trim();
        }
        return admin;
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}

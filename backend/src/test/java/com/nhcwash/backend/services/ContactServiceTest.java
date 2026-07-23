package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.ContactRequest;
import com.nhcwash.backend.models.entities.ContactMessage;
import com.nhcwash.backend.repositories.ContactMessageRepository;

class ContactServiceTest {

    private ContactMessageRepository repository;
    private MailService mailService;
    private ContactService service;

    @BeforeEach
    void setUp() {
        repository = mock(ContactMessageRepository.class);
        mailService = mock(MailService.class);
        when(repository.save(any(ContactMessage.class))).thenAnswer(i -> i.getArgument(0));
        service = new ContactService(repository, mailService,
                mock(com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter.class));
        ReflectionTestUtils.setField(service, "adminEmail", "admin@nhcwash.be");
        ReflectionTestUtils.setField(service, "smtpUsername", "");
    }

    private static ContactRequest request(String email, String phone) {
        ContactRequest r = new ContactRequest();
        r.setName("Jean Dupont");
        r.setEmail(email);
        r.setPhone(phone);
        r.setSubject("Question");
        r.setMessage("Bonjour");
        return r;
    }

    @Test
    void persistsInquiryThenNotifies() {
        service.submit(request("jean@example.com", null));

        ArgumentCaptor<ContactMessage> saved = ArgumentCaptor.forClass(ContactMessage.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Jean Dupont");
        assertThat(saved.getValue().getEmail()).isEqualTo("jean@example.com");
        verify(mailService).sendContactInquiry(anyString(), any(ContactRequest.class));
    }

    @Test
    void stillPersistsWhenMailerThrows() {
        doThrow(new RuntimeException("SMTP down"))
                .when(mailService).sendContactInquiry(anyString(), any(ContactRequest.class));

        assertThatCode(() -> service.submit(request("jean@example.com", null))).doesNotThrowAnyException();
        verify(repository).save(any(ContactMessage.class));
    }

    @Test
    void acceptsPhoneOnlyInquiry() {
        service.submit(request(null, "+32 470 12 34 56"));

        ArgumentCaptor<ContactMessage> saved = ArgumentCaptor.forClass(ContactMessage.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isNull();
        assertThat(saved.getValue().getPhone()).isEqualTo("+32 470 12 34 56");
    }

    @Test
    void rejectsWhenNeitherEmailNorPhoneProvided() {
        assertThatThrownBy(() -> service.submit(request("  ", null)))
                .isInstanceOf(ResponseStatusException.class);
        verify(repository, never()).save(any(ContactMessage.class));
    }
}

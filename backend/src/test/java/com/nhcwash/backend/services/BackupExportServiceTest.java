package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nhcwash.backend.models.entities.Service;
import com.nhcwash.backend.models.entities.ServiceCategory;
import com.nhcwash.backend.repositories.OrderRepository;
import com.nhcwash.backend.repositories.ServiceCategoryRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.UserRepository;

class BackupExportServiceTest {

    private ServiceRepository serviceRepository;
    private ServiceCategoryRepository serviceCategoryRepository;
    private com.nhcwash.backend.repositories.ContactMessageRepository contactMessageRepository;
    private GlobalSettingsService globalSettingsService;
    private BackupExportService service;

    @BeforeEach
    void setUp() {
        serviceRepository = mock(ServiceRepository.class);
        serviceCategoryRepository = mock(ServiceCategoryRepository.class);
        contactMessageRepository = mock(com.nhcwash.backend.repositories.ContactMessageRepository.class);
        globalSettingsService = mock(GlobalSettingsService.class);
        service = new BackupExportService(
                mock(UserRepository.class),
                mock(OrderRepository.class),
                serviceRepository,
                serviceCategoryRepository,
                mock(com.nhcwash.backend.repositories.ReviewRepository.class),
                mock(com.nhcwash.backend.repositories.ReviewTranslationRepository.class),
                contactMessageRepository,
                globalSettingsService,
                new ObjectMapper());
    }

    @Test
    void rejectsUnknownSchema() {
        byte[] json = "{\"schema\":\"other-format-v9\"}".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> service.importPortableJson(json))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("schéma");
    }

    @Test
    void rejectsEmptyFile() {
        assertThatThrownBy(() -> service.importPortableJson(new byte[0]))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void restoresCatalogueAndCreatesMissingCategory() throws Exception {
        when(serviceCategoryRepository.findAll()).thenReturn(List.of());
        when(serviceRepository.findAllForExport()).thenReturn(List.of());
        when(serviceCategoryRepository.save(any(ServiceCategory.class))).thenAnswer(i -> i.getArgument(0));
        when(serviceRepository.save(any(Service.class))).thenAnswer(i -> i.getArgument(0));

        String backup = "{"
                + "\"schema\":\"nhcwash-backup-v1\","
                + "\"services\":[{\"name\":\"Repassage\",\"basePrice\":\"3.50\","
                + "\"estimatedDelayHours\":24,\"isActive\":true,\"categoryName\":\"Pressing\"}],"
                + "\"users\":[{}],\"orders\":[{},{}]"
                + "}";

        Map<String, Object> summary = service.importPortableJson(backup.getBytes(StandardCharsets.UTF_8));

        assertThat(summary.get("servicesImported")).isEqualTo(1);
        assertThat(summary.get("categoriesCreated")).isEqualTo(1);
        assertThat(summary.get("usersSkipped")).isEqualTo(1);
        assertThat(summary.get("ordersSkipped")).isEqualTo(2);
    }

    @Test
    void restoresContactMessagesUnlessAlreadyPresent() throws Exception {
        when(contactMessageRepository.existsByCreatedAtAndEmailAndSubject(any(), any(), any()))
                .thenReturn(false, true);

        String backup = "{"
                + "\"schema\":\"nhcwash-backup-v1\","
                + "\"contactMessages\":["
                + "{\"name\":\"Jean\",\"email\":\"jean@example.com\",\"subject\":\"Délais\",\"message\":\"Bonjour\",\"createdAt\":\"2026-05-07T10:00:00\"},"
                + "{\"name\":\"Alice\",\"phone\":\"+32470\",\"subject\":\"Devis\",\"message\":\"Question\",\"createdAt\":\"2026-05-08T11:00:00\"}"
                + "]}";

        Map<String, Object> summary = service.importPortableJson(backup.getBytes(StandardCharsets.UTF_8));

        // First row imported (exists=false), second skipped as a duplicate (exists=true).
        assertThat(summary.get("contactMessagesImported")).isEqualTo(1);
    }
}

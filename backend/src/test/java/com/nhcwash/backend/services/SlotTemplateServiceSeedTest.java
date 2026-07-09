package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.SeedStandardWeekRequest;
import com.nhcwash.backend.models.dtos.SeedStandardWeekResultDto;
import com.nhcwash.backend.models.dtos.SlotGenerationResultDto;
import com.nhcwash.backend.models.entities.RecurringSlotTemplate;
import com.nhcwash.backend.models.enumerations.SlotType;
import com.nhcwash.backend.repositories.RecurringSlotTemplateRepository;

class SlotTemplateServiceSeedTest {

    private RecurringSlotTemplateRepository templateRepository;
    private TimeSlotAutoGenerationService autoGenerationService;
    private SlotTemplateService service;

    @BeforeEach
    void setUp() {
        templateRepository = mock(RecurringSlotTemplateRepository.class);
        autoGenerationService = mock(TimeSlotAutoGenerationService.class);
        service = new SlotTemplateService(templateRepository, autoGenerationService, mock(DtoConverter.class));
    }

    private SeedStandardWeekRequest request(int capacity, boolean alsoGenerate) {
        SeedStandardWeekRequest r = new SeedStandardWeekRequest();
        r.setCapacityMax(capacity);
        r.setAlsoGenerate(alsoGenerate);
        return r;
    }

    @Test
    void seedsExactlyTheStandardGridOnAnEmptyRepository() {
        when(templateRepository.existsByDayOfWeekAndSlotTypeAndStartTime(any(), any(), any())).thenReturn(false);
        when(autoGenerationService.generate()).thenReturn(SlotGenerationResultDto.of(88));

        SeedStandardWeekResultDto result = service.seedStandardWeek(request(8, true));

        // 4 ranges × 5 weekdays × 2 types = 40, + 2 ranges × Saturday × 2 types = 4 → 44.
        assertThat(result.getRulesCreated()).isEqualTo(44);
        assertThat(result.getRulesSkipped()).isZero();
        assertThat(result.getSlotsCreated()).isEqualTo(88);

        ArgumentCaptor<RecurringSlotTemplate> captor = ArgumentCaptor.forClass(RecurringSlotTemplate.class);
        verify(templateRepository, times(44)).save(captor.capture());
        List<RecurringSlotTemplate> saved = captor.getAllValues();

        // Every row active, both types present, requested capacity applied.
        assertThat(saved).allSatisfy(t -> {
            assertThat(t.getIsActive()).isTrue();
            assertThat(t.getCapacityMax()).isEqualTo(8);
        });

        Map<DayOfWeek, Long> perDay = saved.stream()
                .collect(Collectors.groupingBy(RecurringSlotTemplate::getDayOfWeek, Collectors.counting()));
        // 4 ranges × 2 types = 8 rows for each weekday Mon–Fri.
        assertThat(perDay.get(DayOfWeek.MONDAY)).isEqualTo(8);
        assertThat(perDay.get(DayOfWeek.FRIDAY)).isEqualTo(8);
        // Saturday: 2 ranges × 2 types = 4 rows, morning only (no afternoon start times).
        assertThat(perDay.get(DayOfWeek.SATURDAY)).isEqualTo(4);
        assertThat(saved.stream()
                .filter(t -> t.getDayOfWeek() == DayOfWeek.SATURDAY)
                .map(RecurringSlotTemplate::getStartTime))
                .containsOnly(LocalTime.of(9, 0), LocalTime.of(11, 0));
        assertThat(saved.stream()
                .filter(t -> t.getDayOfWeek() == DayOfWeek.SATURDAY)
                .noneMatch(t -> t.getStartTime().isAfter(LocalTime.of(13, 0))))
                .isTrue();
        // Sunday: nothing.
        assertThat(perDay.getOrDefault(DayOfWeek.SUNDAY, 0L)).isZero();

        // Both slot types seeded across the week.
        assertThat(saved.stream().map(RecurringSlotTemplate::getSlotType).collect(Collectors.toSet()))
                .containsExactlyInAnyOrder(SlotType.PICKUP, SlotType.DELIVERY);
    }

    @Test
    void secondCallIsFullyIdempotentAndCreatesNothing() {
        // Everything already exists → all 44 combinations are skipped, no row saved.
        when(templateRepository.existsByDayOfWeekAndSlotTypeAndStartTime(any(), any(), any())).thenReturn(true);
        when(autoGenerationService.generate()).thenReturn(SlotGenerationResultDto.of(0));

        SeedStandardWeekResultDto result = service.seedStandardWeek(request(8, true));

        assertThat(result.getRulesCreated()).isZero();
        assertThat(result.getRulesSkipped()).isEqualTo(44);
        verify(templateRepository, never()).save(any());
    }

    @Test
    void doesNotGenerateSlotsWhenAlsoGenerateIsFalse() {
        when(templateRepository.existsByDayOfWeekAndSlotTypeAndStartTime(any(), any(), any())).thenReturn(false);

        SeedStandardWeekResultDto result = service.seedStandardWeek(request(8, false));

        assertThat(result.getRulesCreated()).isEqualTo(44);
        assertThat(result.getSlotsCreated()).isZero();
        verify(autoGenerationService, never()).generate();
    }
}

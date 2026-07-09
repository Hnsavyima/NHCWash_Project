package com.nhcwash.backend.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.nhcwash.backend.models.dtos.SlotGenerationResultDto;
import com.nhcwash.backend.models.entities.ClosurePeriod;
import com.nhcwash.backend.models.entities.GlobalSettings;
import com.nhcwash.backend.models.entities.RecurringSlotTemplate;
import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.models.enumerations.SlotType;
import com.nhcwash.backend.repositories.ClosurePeriodRepository;
import com.nhcwash.backend.repositories.RecurringSlotTemplateRepository;
import com.nhcwash.backend.repositories.TimeSlotRepository;

class TimeSlotAutoGenerationServiceTest {

    private GlobalSettingsService globalSettingsService;
    private RecurringSlotTemplateRepository templateRepository;
    private ClosurePeriodRepository closurePeriodRepository;
    private TimeSlotRepository timeSlotRepository;
    private TimeSlotAutoGenerationService service;

    @BeforeEach
    void setUp() {
        globalSettingsService = mock(GlobalSettingsService.class);
        templateRepository = mock(RecurringSlotTemplateRepository.class);
        closurePeriodRepository = mock(ClosurePeriodRepository.class);
        timeSlotRepository = mock(TimeSlotRepository.class);
        service = new TimeSlotAutoGenerationService(
                globalSettingsService, templateRepository, closurePeriodRepository, timeSlotRepository);
    }

    private GlobalSettings settings(boolean enabled, int horizon) {
        GlobalSettings g = new GlobalSettings();
        g.setAutoGenerationEnabled(enabled);
        g.setSlotGenerationHorizonDays(horizon);
        return g;
    }

    private RecurringSlotTemplate mondayPickup() {
        RecurringSlotTemplate t = new RecurringSlotTemplate();
        t.setDayOfWeek(DayOfWeek.MONDAY);
        t.setSlotType(SlotType.PICKUP);
        t.setStartTime(LocalTime.of(9, 0));
        t.setEndTime(LocalTime.of(12, 0));
        t.setCapacityMax(5);
        t.setIsActive(true);
        return t;
    }

    @Test
    void skipsEntirelyWhenAutomationDisabled() {
        when(globalSettingsService.getSettingsEntity()).thenReturn(settings(false, 14));

        SlotGenerationResultDto result = service.generate();

        assertThat(result.isSkipped()).isTrue();
        assertThat(result.getCreated()).isZero();
        // Disabled must not even look at templates, and must never create/delete anything.
        verify(templateRepository, never()).findByIsActiveTrue();
        verify(timeSlotRepository, never()).save(any());
    }

    @Test
    void createsOneSlotForTheSingleMatchingDayOverA7DayHorizon() {
        // A 7-day horizon (tomorrow..today+7) spans every weekday exactly once → one MONDAY.
        when(globalSettingsService.getSettingsEntity()).thenReturn(settings(true, 7));
        when(templateRepository.findByIsActiveTrue()).thenReturn(List.of(mondayPickup()));
        when(closurePeriodRepository.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(any(), any()))
                .thenReturn(List.of());
        when(timeSlotRepository.existsBySlotTypeAndStartAt(any(), any())).thenReturn(false);

        SlotGenerationResultDto result = service.generate();

        assertThat(result.isSkipped()).isFalse();
        assertThat(result.getCreated()).isEqualTo(1);
        verify(timeSlotRepository, times(1)).save(any(TimeSlot.class));
    }

    @Test
    void neverCreatesADuplicateWhenAnIdenticalSlotAlreadyExists() {
        when(globalSettingsService.getSettingsEntity()).thenReturn(settings(true, 7));
        when(templateRepository.findByIsActiveTrue()).thenReturn(List.of(mondayPickup()));
        when(closurePeriodRepository.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(any(), any()))
                .thenReturn(List.of());
        // Idempotence: the slot already exists → nothing is created even though the day matches.
        when(timeSlotRepository.existsBySlotTypeAndStartAt(eq(SlotType.PICKUP), any(LocalDateTime.class)))
                .thenReturn(true);

        SlotGenerationResultDto result = service.generate();

        assertThat(result.isSkipped()).isFalse();
        assertThat(result.getCreated()).isZero();
        verify(timeSlotRepository, never()).save(any());
    }

    @Test
    void skipsDaysCoveredByAClosurePeriod() {
        when(globalSettingsService.getSettingsEntity()).thenReturn(settings(true, 7));
        when(templateRepository.findByIsActiveTrue()).thenReturn(List.of(mondayPickup()));
        when(timeSlotRepository.existsBySlotTypeAndStartAt(any(), any())).thenReturn(false);
        // Every day is closed → the matching MONDAY is suppressed, nothing is created.
        when(closurePeriodRepository.findByStartDateLessThanEqualAndEndDateGreaterThanEqual(any(), any()))
                .thenReturn(List.of(new ClosurePeriod()));

        SlotGenerationResultDto result = service.generate();

        assertThat(result.getCreated()).isZero();
        verify(timeSlotRepository, never()).save(any());
    }
}

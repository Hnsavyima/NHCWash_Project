package com.nhcwash.backend.services;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nhcwash.backend.models.dtos.SlotGenerationResultDto;
import com.nhcwash.backend.models.entities.GlobalSettings;
import com.nhcwash.backend.models.entities.RecurringSlotTemplate;
import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.repositories.ClosurePeriodRepository;
import com.nhcwash.backend.repositories.RecurringSlotTemplateRepository;
import com.nhcwash.backend.repositories.TimeSlotRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Génération automatique des créneaux à partir des règles récurrentes actives, sur un horizon
 * configurable, en respectant les périodes de fermeture. Exécutée chaque nuit et déclenchable
 * manuellement (endpoint {@code POST /api/admin/timeslots/generate-now}).
 *
 * <p>La génération est strictement idempotente : un créneau n'est créé que si aucun créneau de
 * même type ne débute déjà à la même date/heure. Exécuter le job deux fois sur la même plage ne
 * crée donc aucun doublon. Désactiver l'automatisation stoppe toute création sans supprimer les
 * créneaux existants.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TimeSlotAutoGenerationService {

    private static final int DEFAULT_HORIZON_DAYS = 14;

    private final GlobalSettingsService globalSettingsService;
    private final RecurringSlotTemplateRepository templateRepository;
    private final ClosurePeriodRepository closurePeriodRepository;
    private final TimeSlotRepository timeSlotRepository;

    /** Exécution planifiée quotidienne à 02:00. */
    @Scheduled(cron = "0 0 2 * * *")
    public void scheduledRun() {
        generate();
    }

    @Transactional
    public SlotGenerationResultDto generate() {
        GlobalSettings settings = globalSettingsService.getSettingsEntity();

        if (!Boolean.TRUE.equals(settings.getAutoGenerationEnabled())) {
            log.info("AUTO-GEN skipped: autoGenerationEnabled=false");
            return SlotGenerationResultDto.skipped();
        }

        int horizon = settings.getSlotGenerationHorizonDays() != null
                ? settings.getSlotGenerationHorizonDays()
                : DEFAULT_HORIZON_DAYS;

        List<RecurringSlotTemplate> templates = templateRepository.findByIsActiveTrue();
        LocalDate today = LocalDate.now();
        int created = 0;

        for (int i = 1; i <= horizon; i++) {
            LocalDate date = today.plusDays(i);

            if (isClosed(date)) {
                continue;
            }

            for (RecurringSlotTemplate template : templates) {
                if (template.getDayOfWeek() != date.getDayOfWeek()) {
                    continue;
                }
                LocalDateTime startAt = LocalDateTime.of(date, template.getStartTime());
                // Idempotence : ne pas recréer un créneau identique (même type + même début).
                if (timeSlotRepository.existsBySlotTypeAndStartAt(template.getSlotType(), startAt)) {
                    continue;
                }
                TimeSlot slot = new TimeSlot();
                slot.setSlotType(template.getSlotType());
                slot.setStartAt(startAt);
                slot.setEndAt(LocalDateTime.of(date, template.getEndTime()));
                slot.setCapacityMax(template.getCapacityMax());
                slot.setIsActive(true);
                timeSlotRepository.save(slot);
                created++;
            }
        }

        log.info("AUTO-GEN done: {} slot(s) created over {} day(s)", created, horizon);
        return SlotGenerationResultDto.of(created);
    }

    private boolean isClosed(LocalDate date) {
        return !closurePeriodRepository
                .findByStartDateLessThanEqualAndEndDateGreaterThanEqual(date, date)
                .isEmpty();
    }
}

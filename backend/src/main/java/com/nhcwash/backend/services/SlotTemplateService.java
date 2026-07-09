package com.nhcwash.backend.services;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.dtos.RecurringSlotTemplateDto;
import com.nhcwash.backend.models.dtos.RecurringSlotTemplateRequest;
import com.nhcwash.backend.models.dtos.SeedStandardWeekRequest;
import com.nhcwash.backend.models.dtos.SeedStandardWeekResultDto;
import com.nhcwash.backend.models.dtos.SlotGenerationResultDto;
import com.nhcwash.backend.models.entities.RecurringSlotTemplate;
import com.nhcwash.backend.models.enumerations.SlotType;
import com.nhcwash.backend.repositories.RecurringSlotTemplateRepository;

import lombok.RequiredArgsConstructor;

/** CRUD des règles récurrentes de génération de créneaux (admin). */
@Service
@RequiredArgsConstructor
public class SlotTemplateService {

    private static final int DEFAULT_CAPACITY = 8;

    /** Créneaux d'une journée complète (lun–ven). */
    private static final LocalTime[][] WEEKDAY_RANGES = {
            {LocalTime.of(9, 0), LocalTime.of(11, 0)},
            {LocalTime.of(11, 0), LocalTime.of(13, 0)},
            {LocalTime.of(14, 0), LocalTime.of(16, 0)},
            {LocalTime.of(16, 0), LocalTime.of(18, 0)},
    };

    /** Demi-journée du samedi (9h–13h). */
    private static final LocalTime[][] SATURDAY_RANGES = {
            {LocalTime.of(9, 0), LocalTime.of(11, 0)},
            {LocalTime.of(11, 0), LocalTime.of(13, 0)},
    };

    private final RecurringSlotTemplateRepository templateRepository;
    private final TimeSlotAutoGenerationService timeSlotAutoGenerationService;
    private final DtoConverter dtoConverter;

    @Transactional(readOnly = true)
    public List<RecurringSlotTemplateDto> listAll() {
        return templateRepository.findAllByOrderByDayOfWeekAscStartTimeAsc().stream()
                .map(dtoConverter::toRecurringSlotTemplateDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public RecurringSlotTemplateDto create(RecurringSlotTemplateRequest req) {
        validateTimeRange(req);
        RecurringSlotTemplate template = new RecurringSlotTemplate();
        template.setDayOfWeek(req.getDayOfWeek());
        template.setSlotType(req.getSlotType());
        template.setStartTime(req.getStartTime());
        template.setEndTime(req.getEndTime());
        template.setCapacityMax(req.getCapacityMax());
        template.setIsActive(req.getActive() == null ? Boolean.TRUE : req.getActive());
        return dtoConverter.toRecurringSlotTemplateDto(templateRepository.save(template));
    }

    @Transactional
    public RecurringSlotTemplateDto update(Long id, RecurringSlotTemplateRequest req) {
        validateTimeRange(req);
        RecurringSlotTemplate template = templateRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Règle introuvable"));
        template.setDayOfWeek(req.getDayOfWeek());
        template.setSlotType(req.getSlotType());
        template.setStartTime(req.getStartTime());
        template.setEndTime(req.getEndTime());
        template.setCapacityMax(req.getCapacityMax());
        if (req.getActive() != null) {
            template.setIsActive(req.getActive());
        }
        return dtoConverter.toRecurringSlotTemplateDto(templateRepository.save(template));
    }

    @Transactional
    public void delete(Long id) {
        if (!templateRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Règle introuvable");
        }
        templateRepository.deleteById(id);
    }

    private void validateTimeRange(RecurringSlotTemplateRequest req) {
        if (!req.getEndTime().isAfter(req.getStartTime())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "L'heure de fin doit être après l'heure de début");
        }
    }

    /**
     * Crée idempotemment la grille standard de règles récurrentes (lun–ven journée complète,
     * samedi demi-journée, dimanche rien) pour les deux types PICKUP et DELIVERY, puis — si
     * demandé — déclenche la génération des créneaux via {@link TimeSlotAutoGenerationService}.
     */
    @Transactional
    public SeedStandardWeekResultDto seedStandardWeek(SeedStandardWeekRequest req) {
        int capacity = req != null && req.getCapacityMax() != null ? req.getCapacityMax() : DEFAULT_CAPACITY;
        boolean alsoGenerate = req == null || req.getAlsoGenerate() == null || req.getAlsoGenerate();

        int created = 0;
        int skipped = 0;

        for (DayOfWeek day : DayOfWeek.values()) {
            LocalTime[][] ranges = rangesForDay(day);
            for (LocalTime[] range : ranges) {
                for (SlotType type : SlotType.values()) {
                    if (upsertTemplate(day, type, range[0], range[1], capacity)) {
                        created++;
                    } else {
                        skipped++;
                    }
                }
            }
        }

        int slotsCreated = 0;
        if (alsoGenerate) {
            SlotGenerationResultDto genResult = timeSlotAutoGenerationService.generate();
            slotsCreated = genResult.getCreated();
        }

        return new SeedStandardWeekResultDto(created, skipped, slotsCreated);
    }

    private LocalTime[][] rangesForDay(DayOfWeek day) {
        return switch (day) {
            case SATURDAY -> SATURDAY_RANGES;
            case SUNDAY -> new LocalTime[0][];
            default -> WEEKDAY_RANGES;
        };
    }

    /** Crée la règle si elle n'existe pas déjà (même jour + type + heure de début). Renvoie true si créée. */
    private boolean upsertTemplate(DayOfWeek day, SlotType type, LocalTime start, LocalTime end, int capacity) {
        if (templateRepository.existsByDayOfWeekAndSlotTypeAndStartTime(day, type, start)) {
            return false;
        }
        RecurringSlotTemplate template = new RecurringSlotTemplate();
        template.setDayOfWeek(day);
        template.setSlotType(type);
        template.setStartTime(start);
        template.setEndTime(end);
        template.setCapacityMax(capacity);
        template.setIsActive(true);
        templateRepository.save(template);
        return true;
    }
}

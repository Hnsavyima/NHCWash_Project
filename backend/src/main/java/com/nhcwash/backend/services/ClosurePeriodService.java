package com.nhcwash.backend.services;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nhcwash.backend.models.dtos.ClosurePeriodDto;
import com.nhcwash.backend.models.dtos.ClosurePeriodRequest;
import com.nhcwash.backend.models.dtos.DTOConvertor.DtoConverter;
import com.nhcwash.backend.models.entities.ClosurePeriod;
import com.nhcwash.backend.repositories.ClosurePeriodRepository;

import lombok.RequiredArgsConstructor;

/** CRUD des périodes de fermeture (congés / jours fériés) — admin. */
@Service
@RequiredArgsConstructor
public class ClosurePeriodService {

    private final ClosurePeriodRepository closurePeriodRepository;
    private final DtoConverter dtoConverter;

    @Transactional(readOnly = true)
    public List<ClosurePeriodDto> listAll() {
        return closurePeriodRepository.findAllByOrderByStartDateAsc().stream()
                .map(dtoConverter::toClosurePeriodDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public ClosurePeriodDto create(ClosurePeriodRequest req) {
        if (req.getEndDate().isBefore(req.getStartDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La date de fin doit être postérieure ou égale à la date de début");
        }
        ClosurePeriod period = new ClosurePeriod();
        period.setStartDate(req.getStartDate());
        period.setEndDate(req.getEndDate());
        period.setReason(req.getReason() == null ? null : req.getReason().trim());
        return dtoConverter.toClosurePeriodDto(closurePeriodRepository.save(period));
    }

    @Transactional
    public void delete(Long id) {
        if (!closurePeriodRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Période de fermeture introuvable");
        }
        closurePeriodRepository.deleteById(id);
    }
}

package com.nhcwash.backend.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nhcwash.backend.models.entities.SiteLanguage;

public interface SiteLanguageRepository extends JpaRepository<SiteLanguage, String> {

    long countByActiveTrue();

    List<SiteLanguage> findAllByOrderBySortOrderAsc();

    List<SiteLanguage> findAllByActiveTrueOrderBySortOrderAsc();
}

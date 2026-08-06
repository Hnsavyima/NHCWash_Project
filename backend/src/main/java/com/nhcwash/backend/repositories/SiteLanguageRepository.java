package com.nhcwash.backend.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nhcwash.backend.models.entities.SiteLanguage;

public interface SiteLanguageRepository extends JpaRepository<SiteLanguage, String> {

    long countByActiveTrue();

    /** Langue par défaut du site. {@code findFirst} et non {@code findOne} : une base incohérente
     *  (deux lignes à {@code is_default = 1}) doit rester lisible plutôt que lever une exception.
     *  Le tri explicite rend alors la réponse déterministe — sans lui, deux lectures successives
     *  pourraient désigner deux langues différentes, et le site changerait de langue tout seul. */
    Optional<SiteLanguage> findFirstByDefaultLanguageTrueOrderBySortOrderAsc();

    List<SiteLanguage> findAllByOrderBySortOrderAsc();

    List<SiteLanguage> findAllByActiveTrueOrderBySortOrderAsc();
}

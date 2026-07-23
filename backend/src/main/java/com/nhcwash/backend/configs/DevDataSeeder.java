package com.nhcwash.backend.configs;

import java.math.BigDecimal;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nhcwash.backend.models.constants.RoleNames;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

import com.nhcwash.backend.models.entities.Role;
import com.nhcwash.backend.models.entities.Service;
import com.nhcwash.backend.models.entities.ServiceCategory;
import com.nhcwash.backend.models.entities.TimeSlot;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.PricingUnit;
import com.nhcwash.backend.models.enumerations.SlotType;
import com.nhcwash.backend.repositories.RoleRepository;
import com.nhcwash.backend.repositories.ServiceCategoryRepository;
import com.nhcwash.backend.repositories.ServiceRepository;
import com.nhcwash.backend.repositories.TimeSlotRepository;
import com.nhcwash.backend.repositories.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * Seeds catalogue services and staff test accounts when the DB has no services yet (idempotent for users by email).
 * Restricted to the {@code dev} profile: test accounts with known passwords must never be created in production.
 */
@Component
@Profile("dev")
@Order(2)
@RequiredArgsConstructor
public class DevDataSeeder implements CommandLineRunner {

    private static final String ADMIN_EMAIL = "admin@nhcwash.be";
    private static final String EMPLOYEE_EMAIL = "employee@nhcwash.be";

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ServiceRepository serviceRepository;
    private final ServiceCategoryRepository serviceCategoryRepository;
    private final TimeSlotRepository timeSlotRepository;

    private static final ZoneId BRUSSELS = ZoneId.of("Europe/Brussels");

    @Override
    @Transactional
    public void run(String... args) {
        if (serviceRepository.count() == 0) {
            seedServices();
        }
        if (timeSlotRepository.count() == 0) {
            seedBusinessHourSlots();
        }
        ensureStaffUser(ADMIN_EMAIL, "Admin@123", "Admin", "NHCWash", RoleNames.ADMIN);
        ensureStaffUser(EMPLOYEE_EMAIL, "Employee@123", "Employee", "NHCWash", RoleNames.EMPLOYEE);
    }

    private void seedServices() {
        ServiceCategory kilo = category("Linge au kilo", "Lavage au poids, rendu plié ou repassé.");
        addService(kilo, "Linge lavé, séché, plié", "Lavage, séchage et pliage de votre linge courant.", bd("5.00"), PricingUnit.PER_KG, 6, 48);
        addService(kilo, "Linge lavé, repassé, plié", "Lavage, repassage soigné puis pliage.", bd("8.00"), PricingUnit.PER_KG, 6, 48);
        addService(kilo, "Repassage seul", "Repassage de votre linge déjà propre.", bd("5.50"), PricingUnit.PER_KG, 4, 48);
        addService(kilo, "Linge de maison (draps, housses)", "Draps, housses de couette et linge de lit.", bd("4.50"), PricingUnit.PER_KG, 6, 72);

        ServiceCategory piece = category("Pressing à la pièce", "Nettoyage et pressing facturés à la pièce.");
        addService(piece, "Chemise lavée et repassée", "Lavage et repassage à la pièce.", bd("3.50"), PricingUnit.PER_ITEM, null, 48);
        addService(piece, "Nettoyage à sec — pantalon/jupe", "Nettoyage à sec des pantalons et jupes.", bd("7.00"), PricingUnit.PER_ITEM, null, 72);
        addService(piece, "Nettoyage à sec — costume 2 pcs", "Nettoyage à sec veste + pantalon.", bd("14.00"), PricingUnit.PER_ITEM, null, 72);
        addService(piece, "Nettoyage à sec — manteau/robe", "Nettoyage à sec des manteaux et robes.", bd("11.00"), PricingUnit.PER_ITEM, null, 72);
        addService(piece, "Couette synthétique", "Nettoyage de couette en fibres synthétiques.", bd("18.00"), PricingUnit.PER_ITEM, null, 96);
        addService(piece, "Couette plumes", "Nettoyage de couette en duvet / plumes.", bd("28.00"), PricingUnit.PER_ITEM, null, 96);
    }

    private ServiceCategory category(String name, String description) {
        ServiceCategory c = new ServiceCategory();
        c.setName(name);
        c.setDescription(description);
        c.setNameTranslations(CatalogTranslations.categoryByFrenchName(name));
        return serviceCategoryRepository.save(c);
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    private void addService(ServiceCategory category, String name, String description, BigDecimal price,
                            PricingUnit pricingUnit, Integer minQuantity, int delayHours) {
        Service s = new Service();
        s.setCategory(category);
        s.setName(name);
        s.setDescription(description);
        s.setBasePrice(price);
        s.setPricingUnit(pricingUnit);
        s.setMinQuantity(minQuantity);
        s.setEstimatedDelayHours(delayHours);
        s.setIsActive(true);
        CatalogTranslations.ServiceTr tr = CatalogTranslations.serviceByFrenchName(name);
        if (tr != null) {
            s.setNameTranslations(tr.name());
            s.setDescriptionTranslations(tr.description());
        }
        serviceRepository.save(s);
    }

    /** Weekday 2h windows: 09–11, 11–13, 14–16, 16–18 (matches frontend mock generator). */
    private void seedBusinessHourSlots() {
        LocalDate d = LocalDate.now(BRUSSELS).plusDays(1);
        int businessDays = 0;
        LocalTime[][] windows = new LocalTime[][] {
                { LocalTime.of(9, 0), LocalTime.of(11, 0) },
                { LocalTime.of(11, 0), LocalTime.of(13, 0) },
                { LocalTime.of(14, 0), LocalTime.of(16, 0) },
                { LocalTime.of(16, 0), LocalTime.of(18, 0) },
        };
        while (businessDays < 10) {
            DayOfWeek dow = d.getDayOfWeek();
            if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY) {
                for (LocalTime[] w : windows) {
                    saveSlot(SlotType.PICKUP, d, w[0], w[1]);
                    saveSlot(SlotType.DELIVERY, d, w[0], w[1]);
                }
                businessDays++;
            }
            d = d.plusDays(1);
        }
    }

    private void saveSlot(SlotType type, LocalDate day, LocalTime start, LocalTime end) {
        TimeSlot slot = new TimeSlot();
        slot.setSlotType(type);
        slot.setStartAt(LocalDateTime.of(day, start));
        slot.setEndAt(LocalDateTime.of(day, end));
        slot.setCapacityMax(8);
        slot.setIsActive(true);
        timeSlotRepository.save(slot);
    }

    private void ensureStaffUser(String email, String rawPassword, String firstName, String lastName, String roleName) {
        if (userRepository.existsByEmail(email)) {
            return;
        }
        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new IllegalStateException("Role missing: " + roleName + " — run RolesInitializer first"));
        User user = new User();
        user.setEmail(email);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setPhone(null);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setIsActive(true);
        user.setPreferredLanguage("FR");
        userRepository.save(user);
    }
}

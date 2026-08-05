package com.nhcwash.backend.services;

import java.time.LocalDateTime;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.util.Base64;

import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.dtos.AdminCreateUserDTO;
import com.nhcwash.backend.models.constants.PhoneRules;
import com.nhcwash.backend.models.dtos.UserPatchDTO;
import com.nhcwash.backend.models.dtos.UserUpdateDTO;
import com.nhcwash.backend.models.entities.Role;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.models.enumerations.EmployeeSubRole;
import com.nhcwash.backend.repositories.RoleRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.util.AuditLog;
import com.nhcwash.backend.util.LanguagePreference;
import com.nhcwash.backend.util.Messages;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final MailService mailService;
    private final PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;
    private final PasswordResetService passwordResetService;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * A random, unusable bootstrap password (~43 chars, well under BCrypt's 72-byte input limit).
     * The account holder never receives it — they set a real password via the reset-token email.
     */
    private static String randomBootstrapPassword() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Admin creates a CLIENT account. Bootstraps a random, unusable password and triggers the standard
     * password-reset email so the user sets their own password; the admin never sees any password.
     * A {@code role} other than CLIENT is rejected (extension point for A5).
     */
    @Transactional
    public User createUserByAdmin(AdminCreateUserDTO dto) {
        String email = dto.getEmail() == null ? "" : dto.getEmail().trim();
        if (email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "L'email est requis");
        }
        String roleName = normalizeCreatableRole(dto.getRole());
        EmployeeSubRole subRole = resolveSubRoleForRole(roleName, dto.getSubRole());

        if (Boolean.TRUE.equals(userRepository.existsByEmail(email))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "L'email est déjà utilisé");
        }
        // Normalisation AVANT le contrôle de format et AVANT le contrôle d'unicité : sans elle,
        // "+32 490 840 560", "+32490840560" et "0490840560" désignent la même ligne et passent tous
        // les trois, l'index unique de users.phone ne protégeant que des chaînes identiques.
        String phone = PhoneRules.normalise(dto.getPhone());
        if (phone != null && !PhoneRules.isCanonical(phone)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, Messages.get("error.phone.invalid"));
        }
        if (phone != null && userRepository.existsByPhone(phone)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce numéro de téléphone est déjà utilisé");
        }

        User user = new User();
        user.setEmail(email);
        user.setFirstName(dto.getFirstName().trim());
        user.setLastName(dto.getLastName().trim());
        user.setPhone(phone);
        user.setPreferredLanguage(LanguagePreference.normalize(dto.getPreferredLanguage()));
        // Random, unusable password — the user sets a real one via the reset-token email below.
        user.setPasswordHash(passwordEncoder.encode(randomBootstrapPassword()));
        user.setIsActive(true);
        user.setSubRole(subRole);
        final String finalRoleName = roleName;
        Role role = roleRepository.findByName(finalRoleName).orElseGet(() -> {
            Role r = new Role();
            r.setName(finalRoleName);
            return roleRepository.save(r);
        });
        user.setRole(role);
        User saved = userRepository.save(user);
        AuditLog.info("AUDIT admin-user-create userId={} email={} role={} subRole={}",
                saved.getUserId(), saved.getEmail(), finalRoleName, subRole);

        // Reuse the existing reset-token flow to let the user choose their password (best-effort email).
        passwordResetService.requestPasswordReset(saved.getEmail());
        return saved;
    }

    /** CLIENT or EMPLOYEE only; ADMIN and unknown roles are rejected. Returns the canonical {@code ROLE_*}. */
    private static String normalizeCreatableRole(String requested) {
        String r = requested == null || requested.isBlank() ? RoleNames.CLIENT : requested.trim().toUpperCase();
        r = r.startsWith("ROLE_") ? r : "ROLE_" + r;
        if (RoleNames.CLIENT.equals(r)) {
            return RoleNames.CLIENT;
        }
        if (RoleNames.EMPLOYEE.equals(r)) {
            return RoleNames.EMPLOYEE;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Rôle non autorisé : seuls CLIENT et EMPLOYEE peuvent être créés ici");
    }

    /** Sub-role is mandatory for EMPLOYEE and forbidden (nulled) for CLIENT. */
    private static EmployeeSubRole resolveSubRoleForRole(String roleName, String rawSubRole) {
        if (!RoleNames.EMPLOYEE.equals(roleName)) {
            return null;
        }
        if (rawSubRole == null || rawSubRole.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le sous-rôle (RECEPTION / LIVRAISON) est requis pour un employé");
        }
        try {
            return EmployeeSubRole.valueOf(rawSubRole.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sous-rôle invalide");
        }
    }

    /**
     * Admin triggers a password reset for a user, reusing the same reset-token email as forgot-password.
     * The admin never sees the value. Blocks self-targeting to prevent lockout.
     */
    @Transactional
    public void adminResetPassword(Long userId, Long actorUserId) {
        if (actorUserId != null && actorUserId.equals(userId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Utilisez votre propre écran de profil pour changer votre mot de passe");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
        passwordResetService.requestPasswordReset(user.getEmail());
        AuditLog.info("AUDIT admin-password-reset by={} target={}", actorUserId, user.getUserId());
    }

    /**
     * Self-service password change for the authenticated user: verifies the current password before
     * hashing and persisting the new one. Enforces the shared {@link com.nhcwash.backend.models.constants.PasswordRules}
     * policy (validated at the DTO layer).
     */
    @Transactional
    public void changeMyPassword(String email, String currentPassword, String newPassword) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Non authentifié");
        }
        User user = userRepository.findByEmail(email.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));

        if (user.getPasswordHash() == null
                || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mot de passe actuel incorrect");
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le nouveau mot de passe doit être différent de l'ancien");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        AuditLog.info("AUDIT password-change userId={}", user.getUserId());
    }

    /**
     * Décide de la valeur à stocker pour le téléphone lors d'une mise à jour de profil, en appliquant
     * l'antériorité approuvée par le propriétaire.
     *
     * <p>Comparaison faite sur la forme NORMALISÉE des deux côtés : re-soumettre « +32 490 840 560 »
     * alors que la base contient « +32490840560 » n'est pas un changement, et ne doit donc ni déclencher
     * le contrôle de format ni réécrire la ligne.
     *
     * <p>Quand la valeur est inchangée, on renvoie la chaîne STOCKÉE telle quelle — surtout pas sa forme
     * canonique : normaliser au passage réécrirait silencieusement les numéros existants, ce qui est
     * exactement la migration de données que le propriétaire a exclue de ce changement.
     */
    private String resolvePhoneOnUpdate(String submitted, User user, Long userId) {
        String stored = user.getPhone();
        String submittedCanonical = PhoneRules.normalise(submitted);
        String storedCanonical = PhoneRules.normalise(stored);

        if (java.util.Objects.equals(submittedCanonical, storedCanonical)) {
            return stored; // inchangé : aucune validation, aucune réécriture
        }
        if (submittedCanonical == null) {
            return null; // le client efface son numéro : autorisé, le champ est optionnel
        }
        if (!PhoneRules.isCanonical(submittedCanonical)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, Messages.get("error.phone.invalid"));
        }
        if (userRepository.existsByPhoneAndUserIdNot(submittedCanonical, userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce numéro de téléphone est déjà utilisé");
        }
        return submittedCanonical;
    }

    @Transactional
    public User updateProfile(Long userId, UserUpdateDTO dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));

        // Antériorité ("grandfather") : la règle belge ne s'applique QUE si le numéro change réellement.
        // Un client dont le numéro est invalide depuis avant la règle doit pouvoir corriger son prénom
        // sans être bloqué par un champ auquel il n'a pas touché. Une annotation ne peut pas décider
        // cela — elle ne voit pas la valeur en base —, d'où ce contrôle au niveau du service.
        String phone = resolvePhoneOnUpdate(dto.getPhone(), user, userId);

        user.setFirstName(dto.getFirstName().trim());
        user.setLastName(dto.getLastName().trim());
        user.setPhone(phone);
        if (dto.getPreferredLanguage() != null && !dto.getPreferredLanguage().isBlank()) {
            user.setPreferredLanguage(LanguagePreference.normalize(dto.getPreferredLanguage()));
        }

        return userRepository.save(user);
    }

    @Transactional
    public User patchProfile(Long userId, UserPatchDTO dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));

        if (dto.getFirstName() != null) {
            if (dto.getFirstName().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le prénom ne peut pas être vide");
            }
            user.setFirstName(dto.getFirstName().trim());
        }
        if (dto.getLastName() != null) {
            if (dto.getLastName().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le nom ne peut pas être vide");
            }
            user.setLastName(dto.getLastName().trim());
        }
        if (dto.getPhone() != null) {
            user.setPhone(resolvePhoneOnUpdate(dto.getPhone(), user, userId));
        }
        if (dto.getPreferredLanguage() != null && !dto.getPreferredLanguage().isBlank()) {
            user.setPreferredLanguage(LanguagePreference.normalize(dto.getPreferredLanguage()));
        }

        return userRepository.save(user);
    }

    @Transactional
    public User setUserActive(Long userId, boolean active, Long actorUserId, String reason) {
        if (actorUserId != null && actorUserId.equals(userId) && !active) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cannot modify or delete your own admin account.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
        if (Boolean.TRUE.equals(user.getIsDeleted()) || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Impossible de modifier le statut d'un utilisateur archivé");
        }
        user.setIsActive(active);
        if (active) {
            user.setSuspensionReason(null);
        } else {
            String trimmed = reason == null ? "" : reason.trim();
            if (trimmed.length() > 2000) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif ne peut pas dépasser 2000 caractères");
            }
            user.setSuspensionReason(trimmed.isEmpty() ? null : trimmed);
        }
        return userRepository.save(user);
    }

    @Transactional
    public User softDeleteUser(Long userId, Long actorUserId) {
        if (actorUserId != null && actorUserId.equals(userId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cannot modify or delete your own admin account.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
        user.setDeletedAt(LocalDateTime.now());
        user.setIsDeleted(true);
        user.setIsActive(false);
        user.setSuspensionReason(null);
        User saved = userRepository.save(user);
        Long deletedUserId = saved.getUserId();
        Runnable sendDeletedMail = () -> userRepository.findById(deletedUserId).ifPresent(u -> {
            log.debug("Triggering deletion email for userId={}", deletedUserId);
            mailService.sendAccountDeletedEmail(u, true);
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendDeletedMail.run();
                }
            });
        } else {
            sendDeletedMail.run();
        }
        return saved;
    }

    @Transactional
    public User restoreUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
        user.setIsDeleted(false);
        user.setDeletedAt(null);
        user.setIsActive(true);
        user.setSuspensionReason(null);
        User saved = userRepository.save(user);
        mailService.sendAccountRestoredEmail(saved);
        return saved;
    }

    /**
     * Client self-service GDPR soft delete: record kept; login blocked until admin restore.
     */
    @Transactional
    public void softDeleteMyAccountByEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Non authentifié");
        }
        User user = userRepository.findByEmail(email.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
        if (user.getRole() == null || !RoleNames.CLIENT.equals(user.getRole().getName())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Réservé aux comptes client");
        }
        if (user.getDeletedAt() != null || Boolean.TRUE.equals(user.getIsDeleted())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Ce compte a déjà été supprimé");
        }
        user.setDeletedAt(LocalDateTime.now());
        user.setIsDeleted(true);
        user.setIsActive(false);
        user.setSuspensionReason(null);
        userRepository.save(user);
        AuditLog.info("AUDIT account-self-delete userId={}", user.getUserId());
        mailService.sendAccountDeletedEmail(user, false);
    }
}

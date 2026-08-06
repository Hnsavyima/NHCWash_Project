package com.nhcwash.backend.controllers;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nhcwash.backend.configs.JwtUtils;
import com.nhcwash.backend.models.constants.PhoneRules;
import com.nhcwash.backend.models.constants.RoleNames;
import com.nhcwash.backend.models.dtos.JwtResponse;
import com.nhcwash.backend.models.dtos.LoginRequest;
import com.nhcwash.backend.models.dtos.MultipartSignupRequest;
import com.nhcwash.backend.models.dtos.PasswordResetConfirmDto;
import com.nhcwash.backend.models.dtos.PasswordResetRequestDto;
import com.nhcwash.backend.models.entities.Role;
import com.nhcwash.backend.models.entities.User;
import com.nhcwash.backend.repositories.RoleRepository;
import com.nhcwash.backend.repositories.UserRepository;
import com.nhcwash.backend.services.FileStorageService;
import com.nhcwash.backend.services.MailService;
import com.nhcwash.backend.services.PasswordResetService;
import com.nhcwash.backend.util.AuditLog;
import com.nhcwash.backend.util.LanguagePreference;
import com.nhcwash.backend.util.Messages;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@Tag(
        name = "Authentification",
        description = "Endpoints publics d'authentification: connexion (JWT), inscription et réinitialisation de mot de passe."
)
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder encoder;
    private final JwtUtils jwtUtils;
    private final FileStorageService fileStorageService;
    private final MailService mailService;
    private final PasswordResetService passwordResetService;

    @PostMapping("/login")
    @Operation(
            summary = "Connexion (JWT)",
            description = """
                    Authentifie un utilisateur via email/mot de passe et retourne un jeton JWT.

                    Le token doit ensuite être utilisé sur les endpoints protégés avec l'en-tête :
                    Authorization: Bearer <token>
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Authentification réussie, JWT retourné"),
            @ApiResponse(responseCode = "401", description = "Identifiants invalides"),
            @ApiResponse(responseCode = "403", description = "Compte suspendu/désactivé")
    })
    public ResponseEntity<?> authenticateUser(@Valid @RequestBody LoginRequest loginRequest) {
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(loginRequest.getEmail(), loginRequest.getPassword()));

            SecurityContextHolder.getContext().setAuthentication(authentication);

            String jwt = jwtUtils.generateJwtToken(authentication);

            org.springframework.security.core.userdetails.User userDetails =
                    (org.springframework.security.core.userdetails.User) authentication.getPrincipal();
            List<String> roles = userDetails.getAuthorities().stream()
                    .map(item -> item.getAuthority())
                    .collect(Collectors.toList());

            String preferred = userRepository.findByEmail(loginRequest.getEmail())
                    .map(u -> LanguagePreference.normalize(u.getPreferredLanguage()))
                    .orElse("FR");

            AuditLog.info("AUDIT login-success email={}", loginRequest.getEmail());
            return ResponseEntity.ok(new JwtResponse(jwt, userDetails.getUsername(), roles, preferred));
        } catch (LockedException e) {
            // Spring checks accountNonLocked before enabled: soft-deleted users hit LockedException, not Disabled.
            String emailKey = loginRequest.getEmail() == null ? "" : loginRequest.getEmail().trim();
            if (!emailKey.isBlank()) {
                var opt = userRepository.findByEmail(emailKey);
                if (opt.isPresent()) {
                    User u = opt.get();
                    boolean softDeleted = u.getDeletedAt() != null || Boolean.TRUE.equals(u.getIsDeleted());
                    if (softDeleted) {
                        String reason = Messages.get("error.auth.accountArchivedReason");
                        AuditLog.info("AUDIT login-blocked (archived) email={}", u.getEmail());
                        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                                "error", "ACCOUNT_SUSPENDED",
                                "message", Messages.get("error.auth.accountArchived"),
                                "reason", reason));
                    }
                }
            }
            // Repli quand Spring Security lève un LockedException sans message : on réutilise SA clé,
            // déjà traduite dans les quatre bundles, plutôt que d'en dupliquer le texte en littéral.
            String msg = e.getMessage() != null && !e.getMessage().isBlank()
                    ? e.getMessage()
                    : Messages.get("AbstractUserDetailsAuthenticationProvider.locked");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(singleMessage(msg));
        } catch (DisabledException e) {
            String emailKey = loginRequest.getEmail() == null ? "" : loginRequest.getEmail().trim();
            User user = null;
            if (!emailKey.isBlank()) {
                user = userRepository.findByEmail(emailKey).orElse(null);
            }
            String reason = user != null && user.getSuspensionReason() != null ? user.getSuspensionReason() : "";
            AuditLog.info("AUDIT login-blocked (disabled) email={}", emailKey);
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "error", "ACCOUNT_SUSPENDED",
                    "message", Messages.get("error.auth.accountDisabled"),
                    "reason", reason));
        } catch (BadCredentialsException e) {
            AuditLog.warn("AUDIT login-failure (bad credentials) email={}", loginRequest.getEmail());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(singleMessage(Messages.get("error.auth.badCredentials")));
        }
    }

    private static Map<String, String> singleMessage(String message) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("message", message);
        return m;
    }

    @PostMapping(value = "/register", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Inscription d'un client (multipart)",
            description = """
                    Inscrit un nouveau client et (optionnellement) enregistre un avatar.

                    Endpoint public (sans JWT). En cas de conflit (email ou téléphone déjà utilisé),
                    l'API renvoie une erreur de validation (ex. 400).
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inscription réussie"),
            @ApiResponse(responseCode = "400", description = "Données invalides ou email/téléphone déjà utilisé")
    })
    public ResponseEntity<String> registerUser(
            @Valid @ModelAttribute MultipartSignupRequest signUpRequest,
            @RequestParam(name = "avatar", required = false) MultipartFile avatar) {
        if (userRepository.existsByEmail(signUpRequest.getEmail())) {
            return ResponseEntity.badRequest().body(Messages.get("error.auth.emailAlreadyUsed"));
        }

        // Normalisation avant le contrôle de format ET avant celui d'unicité : deux inscriptions avec le
        // même numéro écrit différemment ("+32 490 840 560" puis "0490840560") doivent se voir refuser la
        // seconde, ce que la comparaison de chaînes brutes laissait passer.
        String phoneNormalised = PhoneRules.normalise(signUpRequest.getPhone());
        if (!PhoneRules.isCanonical(phoneNormalised)) {
            return ResponseEntity.badRequest().body(Messages.get("error.phone.invalid"));
        }
        if (userRepository.existsByPhone(phoneNormalised)) {
            return ResponseEntity.badRequest().body(Messages.get("error.auth.phoneAlreadyUsed"));
        }

        User user = new User();
        user.setEmail(signUpRequest.getEmail());
        user.setFirstName(signUpRequest.getFirstName());
        user.setLastName(signUpRequest.getLastName());
        user.setPhone(phoneNormalised);

        user.setPasswordHash(encoder.encode(signUpRequest.getPassword()));
        user.setPreferredLanguage(LanguagePreference.normalize(signUpRequest.getPreferredLanguage()));
        // Mandatory consent (validated as true above) — record when it was given.
        java.time.LocalDateTime consentAt = java.time.LocalDateTime.now();
        user.setTermsAcceptedAt(consentAt);
        user.setPrivacyPolicyAcceptedAt(consentAt);

        Role role = roleRepository.findByName(RoleNames.CLIENT).orElseGet(() -> {
            Role r = new Role();
            r.setName(RoleNames.CLIENT);
            return roleRepository.save(r);
        });
        user.setRole(role);
        userRepository.save(user);

        if (avatar != null && !avatar.isEmpty()) {
            String url = fileStorageService.storeAvatar(avatar);
            user.setAvatarUrl(url);
            userRepository.save(user);
        }

        mailService.sendWelcomeEmail(user);

        return ResponseEntity.ok(Messages.get("success.auth.registered"));
    }

    @PostMapping("/password-reset/request")
    @Operation(
            summary = "Demander une réinitialisation de mot de passe",
            description = """
                    Démarre le processus de réinitialisation : l'utilisateur fournit son email et reçoit un lien/token
                    via email (selon la configuration SMTP).

                    Endpoint public (sans JWT). Réponse attendue: 202 Accepted.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Demande acceptée")
    })
    public ResponseEntity<Void> requestPasswordReset(@Valid @RequestBody PasswordResetRequestDto dto) {
        passwordResetService.requestPasswordReset(dto.getEmail());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password-reset/confirm")
    @Operation(
            summary = "Confirmer le nouveau mot de passe (token)",
            description = """
                    Finalise la réinitialisation : l'utilisateur fournit le token reçu et le nouveau mot de passe.

                    Endpoint public (sans JWT).
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Mot de passe mis à jour")
    })
    public ResponseEntity<Void> confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmDto dto) {
        passwordResetService.confirmPasswordReset(dto.getToken(), dto.getNewPassword());
        return ResponseEntity.ok().build();
    }
}

package com.nhcwash.backend.models.dtos;

import java.time.LocalDateTime;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

@Data
public class AdminUserListDTO {
    private Long id;
    private String email;
    private String firstName;
    private String lastName;
    /** Optional; enables the admin edit form to prefill. */
    private String phone;
    /** UI/email locale (FR/EN/NL/DE). */
    private String preferredLanguage;
    private Set<String> roles;
    /** EMPLOYEE sub-role (RECEPTION / LIVRAISON); null for clients and admins. */
    private String subRole;
    private boolean active;

    @JsonProperty("isDeleted")
    private boolean deleted;

    /** When set, the account is soft-deleted (GDPR archival). */
    private LocalDateTime deletedAt;

    /** Shown on login when the account is suspended. */
    private String suspensionReason;
}

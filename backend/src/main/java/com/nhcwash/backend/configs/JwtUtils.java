package com.nhcwash.backend.configs;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import com.nhcwash.backend.models.constants.RoleNames;

import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

@Component
@Slf4j
public class JwtUtils {

    @Value("${nhcwash.app.jwt-secret}")
    private String jwtSecret;

    @Value("${nhcwash.app.jwt-expiration-ms}")
    private int jwtExpirationMs;

    /** Longueur minimale du secret : HS256 exige une clé d'au moins 256 bits, soit 32 octets. */
    private static final int MIN_SECRET_BYTES = 32;

    /**
     * Refuse le démarrage si le secret JWT est absent, vide ou trop court (fail-fast).
     *
     * <p>Auparavant, {@code application.properties} portait un secret par défaut en dur : une
     * installation sans {@code JWT_SECRET} démarrait silencieusement avec une clé publiquement
     * connue (versionnée dans git), permettant à quiconque de forger des tokens valides. Le défaut a
     * été retiré ; cette validation transforme l'échec en message actionnable plutôt qu'en erreur
     * obscure de résolution de placeholder ou en {@code WeakKeyException} tardive de jjwt.</p>
     *
     * <p>Le secret lui-même n'est JAMAIS journalisé ni inclus dans le message d'erreur — seule sa
     * longueur est mentionnée.</p>
     *
     * @throws IllegalStateException si le secret est absent, vide ou fait moins de 256 bits.
     */
    @PostConstruct
    void validateJwtSecret() {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException("""
                    JWT_SECRET est absent ou vide : l'application ne peut pas démarrer.
                    Aucun secret par défaut n'est fourni (un défaut en dur serait public via git).
                    Générer un secret :   openssl rand -base64 48
                    Puis le renseigner dans backend/.env :   JWT_SECRET=<valeur générée>
                    (ou via une vraie variable d'environnement, qui reste prioritaire).
                    Attention : une valeur VIDE dans .env est ignorée et équivaut à un secret absent.""");
        }

        int lengthBytes = jwtSecret.getBytes(StandardCharsets.UTF_8).length;
        if (lengthBytes < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET est trop court : %d octets fournis, %d minimum (256 bits requis par HS256). "
                            .formatted(lengthBytes, MIN_SECRET_BYTES)
                            + "Générer un secret robuste :   openssl rand -base64 48");
        }
    }

    // Crée une clé sécurisée à partir de la String jwtSecret
    private Key key() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes());
    }

    public String generateJwtToken(Authentication authentication) {
        UserDetails userPrincipal = (UserDetails) authentication.getPrincipal();
        List<String> roles = userPrincipal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        return Jwts.builder()
                .setSubject(userPrincipal.getUsername())
                .claim("roles", roles)
                .setIssuedAt(new Date())
                .setExpiration(new Date((new Date()).getTime() + jwtExpirationMs))
                .signWith(key(), SignatureAlgorithm.HS256) // Utilisation de la nouvelle méthode signWith
                .compact();
    }

    public String getUserNameFromJwtToken(String token) {
        return Jwts.parserBuilder() // parser() -> parserBuilder()
                .setSigningKey(key()) // setSigningKey(String) -> setSigningKey(Key)
                .build()
                .parseClaimsJws(token)
                .getBody()
                .getSubject();
    }

    public List<GrantedAuthority> getAuthoritiesFromJwtToken(String token) {
        Object raw = Jwts.parserBuilder()
                .setSigningKey(key())
                .build()
                .parseClaimsJws(token)
                .getBody()
                .get("roles");
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof List<?> list)) {
            return null;
        }
        List<GrantedAuthority> out = new ArrayList<>();
        for (Object el : list) {
            if (el != null) {
                String norm = normalizeAuthority(String.valueOf(el));
                if (norm != null) {
                    out.add(new SimpleGrantedAuthority(norm));
                }
            }
        }
        return out.isEmpty() ? null : out;
    }

    /**
     * Maps JWT role strings to Spring {@code GrantedAuthority} names ({@code ROLE_*}).
     */
    private static String normalizeAuthority(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return null;
        }
        if (s.startsWith("ROLE_")) {
            return s;
        }
        String upper = s.toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "ADMIN" -> RoleNames.ADMIN;
            case "EMPLOYEE" -> RoleNames.EMPLOYEE;
            case "CLIENT" -> RoleNames.CLIENT;
            default -> "ROLE_" + upper;
        };
    }

    public boolean validateJwtToken(String authToken) {
        try {
            Jwts.parserBuilder()
                    .setSigningKey(key())
                    .build()
                    .parseClaimsJws(authToken);
            return true;
        } catch (MalformedJwtException e) {
            log.debug("Invalid JWT token: {}", e.getMessage());
        } catch (ExpiredJwtException e) {
            log.debug("JWT token is expired: {}", e.getMessage());
        } catch (UnsupportedJwtException e) {
            log.debug("JWT token is unsupported: {}", e.getMessage());
        } catch (IllegalArgumentException e) {
            log.debug("JWT claims string is empty: {}", e.getMessage());
        }
        return false;
    }
}
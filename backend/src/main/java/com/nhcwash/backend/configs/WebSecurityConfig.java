package com.nhcwash.backend.configs;


import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.nhcwash.backend.models.constants.RoleNames;

import jakarta.servlet.DispatcherType;

import java.util.Arrays;
import java.util.List;

@Configuration
public class WebSecurityConfig {

    /** Paths under {@code /api/orders} — allow Spring-style {@code ROLE_*} and plain names from JWT / DB. */
    private static final String[] ORDER_ENDPOINT_AUTHORITIES = {
            RoleNames.CLIENT, "CLIENT",
            RoleNames.ADMIN, "ADMIN",
            RoleNames.EMPLOYEE, "EMPLOYEE",
    };

    @Bean
    public AuthTokenFilter authenticationJwtTokenFilter() {
        return new AuthTokenFilter();
    }

    @Bean
    public RateLimitFilter rateLimitFilter() {
        return new RateLimitFilter();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    /**
     * Origines autorisées, surchargeables par {@code APP_CORS_ORIGINS} sans recompilation. La valeur par
     * défaut reproduit à l'identique les quatre origines de développement, donc rien à configurer en local.
     * Analysée par {@link CorsOrigins}, partagée avec {@link CorsConfig} pour que les deux ne divergent pas.
     */
    @Value("${app.cors.allowed-origins:" + CorsOrigins.DEFAULT + "}")
    private String allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(CorsOrigins.parse(allowedOrigins));
        // Include PATCH explicitly — browsers send Access-Control-Request-Method: PATCH on preflight.
        configuration.setAllowedMethods(Arrays.asList(
                "GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        // CSRF is disabled for this stateless API. CORS allows DELETE (see corsConfigurationSource + CorsConfig).
        http.csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Internal ERROR dispatches (Spring Boot forwards to /error) must not be re-authorized —
                        // otherwise a real controller exception (e.g. 503 "clé Stripe non configurée") is masked as
                        // an empty-body 403 by the default Http403ForbiddenEntryPoint. This does NOT expose any
                        // protected endpoint: the original REQUEST dispatch is still authorized normally.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // springdoc: include base + yaml + webjars ("/v3/api-docs/**" does not match "/v3/api-docs.yaml")
                        .requestMatchers(
                                "/v3/api-docs",
                                "/v3/api-docs/**",
                                "/v3/api-docs.yaml",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/webjars/**")
                        .permitAll()
                        // Must be first among remaining rules: specific path before any broader /api/users/** style matchers.
                        .requestMatchers(HttpMethod.DELETE, "/api/users/me")
                                .hasAnyAuthority("ROLE_CLIENT", "CLIENT")
                        .requestMatchers(HttpMethod.GET, "/uploads/**").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/password-reset/request",
                                "/api/auth/password-reset/confirm",
                                "/api/contact")
                        .permitAll()
                        .requestMatchers("/api/auth/**").permitAll() // Login, register, password reset — publics
                        .requestMatchers(HttpMethod.GET, "/api/public/settings", "/api/public/site-languages").permitAll()
                        // Surcharges de texte appliquées par-dessus les traductions embarquées du front.
                        // Lecture seule, GET uniquement : ne renvoie que des libellés déjà affichés publiquement.
                        .requestMatchers(HttpMethod.GET, "/api/public/translations/*").permitAll()
                        // Données liées (JSON-LD) : projection schema.org en lecture seule de données DÉJÀ publiques
                        // (/api/services et /api/reviews). Chemins exacts, GET uniquement — aucun élargissement.
                        .requestMatchers(HttpMethod.GET, "/api/linked-data/services", "/api/linked-data/reviews").permitAll()
                        // Flux Atom des avis publiés : même projection publique que GET /api/reviews,
                        // en lecture seule. Chemin exact, GET uniquement — aucun élargissement.
                        .requestMatchers(HttpMethod.GET, "/feed.atom").permitAll()
                        .requestMatchers("/api/services/**").permitAll() // Catalogue public
                        // Stripe webhook: authenticated by Stripe signature, not JWT (see PaymentController#handleStripeWebhook).
                        .requestMatchers(HttpMethod.POST, "/api/payments/webhook").permitAll()
                        // Invoice PDF — explicit before generic /api/orders/** (clients + staff).
                        .requestMatchers(HttpMethod.GET, "/api/orders/*/invoice")
                                .hasAnyAuthority(ORDER_ENDPOINT_AUTHORITIES)
                        .requestMatchers("/api/orders", "/api/orders/**")
                                .hasAnyAuthority(ORDER_ENDPOINT_AUTHORITIES)
                        .requestMatchers(HttpMethod.POST, "/api/admin/orders/*/mark-as-paid")
                                .hasAnyAuthority(RoleNames.ADMIN, RoleNames.EMPLOYEE)
                        .requestMatchers(HttpMethod.POST, "/api/admin/orders/*/refund")
                                .hasAnyAuthority(RoleNames.ADMIN, RoleNames.EMPLOYEE)
                        .requestMatchers(HttpMethod.GET, "/api/admin/services", "/api/admin/services/**")
                                .hasAnyAuthority("ROLE_ADMIN", "ADMIN", "ROLE_Admin", "Admin")
                        // Broad admin API (after specific /api/admin/orders/* and admin services GET rules above).
                        .requestMatchers("/api/admin/**").hasAnyAuthority(RoleNames.ADMIN, "ADMIN")
                        // Cloche du back-office. Couverte par la règle /api/employee/** juste en dessous ;
                        // déclarée explicitement pour que la restriction au personnel reste lisible ici
                        // même si le préfixe des notifications changeait un jour. Doublée d'un
                        // @PreAuthorize sur chaque méthode de StaffNotificationController.
                        .requestMatchers("/api/employee/notifications", "/api/employee/notifications/**")
                                .hasAnyAuthority(RoleNames.ADMIN, "ADMIN", RoleNames.EMPLOYEE, "EMPLOYEE")
                        .requestMatchers("/api/employee/**")
                                .hasAnyAuthority(RoleNames.ADMIN, "ADMIN", RoleNames.EMPLOYEE, "EMPLOYEE")
                        // Reviews: the public wall is open; posting/editing/deleting is a CLIENT right.
                        // (Admin moderation lives under /api/admin/reviews → the /api/admin/** rule above.)
                        .requestMatchers(HttpMethod.GET, "/api/reviews").permitAll()
                        // Traduction à la demande d'un avis publié : même ouverture que le mur qu'elle sert.
                        // Verbe et forme de chemin exacts (un seul segment d'identifiant), placés AVANT la
                        // règle CLIENT ci-dessous — sinon "/api/reviews/**" l'absorberait. Le service refuse
                        // les avis masqués, et RateLimitFilter plafonne l'appel : c'est le seul POST public
                        // du contrôleur.
                        .requestMatchers(HttpMethod.POST, "/api/reviews/*/translate").permitAll()
                        .requestMatchers("/api/reviews", "/api/reviews/**")
                                .hasAnyAuthority(RoleNames.CLIENT, "CLIENT")
                        .anyRequest().authenticated());

        // Rate limiter runs first so brute-force attempts on auth endpoints are throttled before authentication.
        http.addFilterBefore(authenticationJwtTokenFilter(), UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(rateLimitFilter(), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}

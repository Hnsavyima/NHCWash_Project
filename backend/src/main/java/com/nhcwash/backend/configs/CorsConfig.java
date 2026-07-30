package com.nhcwash.backend.configs;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {

    /**
     * Même propriété que {@link WebSecurityConfig} : les deux configurations CORS du projet doivent rester
     * alignées, faute de quoi elles divergent sans erreur visible. Analyse partagée dans {@link CorsOrigins}.
     */
    @Value("${app.cors.allowed-origins:" + CorsOrigins.DEFAULT + "}")
    private String allowedOrigins;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(CorsOrigins.parse(allowedOrigins).toArray(String[]::new))
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}

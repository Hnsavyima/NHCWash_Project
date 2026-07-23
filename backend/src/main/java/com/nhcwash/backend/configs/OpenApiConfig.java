package com.nhcwash.backend.configs;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
        servers = {
                @Server(
                        url = "http://localhost:8080",
                        description = "Serveur local de développement"
                )
        },
        info = @Info(
                title = "NHCWash API",
                version = "1.0.0",
                description = """
                        API REST de l'application NHCWash (gestion de blanchisserie locale).

                        Cette API couvre notamment :
                        - la gestion des clients et du profil utilisateur ;
                        - le catalogue public des services et prestations ;
                        - la création et le suivi des commandes (client et back-office) ;
                        - les paiements (Stripe Checkout et confirmation) ;
                        - la génération et la consultation des factures (dont PDF) ;
                        - la réservation de rendez-vous et le planning (employé/admin) ;
                        - l'administration (utilisateurs, services, paiements, créneaux, paramètres, i18n, clés API, sauvegarde) ;
                        - des endpoints publics utilisés pour la partie « Open Data / données publiques » (catalogue, réglages, langues).

                        Authentification :
                        - Une partie des endpoints est publique (sans jeton).
                        - Les endpoints protégés requièrent un JWT via l'en-tête HTTP :
                          Authorization: Bearer <token>

                        Versioning :
                        - L'API est actuellement exposée sous le préfixe /api (sans /api/v1).
                        - La version 1.0.0 est indiquée dans la documentation OpenAPI.
                        - Une évolution future pourra introduire un préfixe d'URL de type /api/v1.
                        """,
                contact = @Contact(name = "NHCWash", email = "contact@nhcwash.local"),
                license = @License(name = "Projet académique / usage pédagogique")
        )
)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        in = SecuritySchemeIn.HEADER
)
public class OpenApiConfig {}

package com.teamflow.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/* Règles de sécurité HTTP de l'application.
Une requête traverse une « chaîne de filtres » avant d'atteindre nos contrôleurs. 
Cette classe décrit cette chaîne : qui a le droit d'appeler quoi, et comment on identifie l'appelant.*/

@Configuration 
@EnableWebSecurity
public class SecurityConfig {
    
    @Bean 
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception{
        http
         // Pas de session côté serveur : chaque requête porte son token. 
         // L'identité de l'appelantvient uniquement du JWT, jamais d'un état mémorisé par le serveur.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // La protection CSRF de Spring est désactivée de façon assumée : 
                // l'API n'utilise pas de cookie pour s'authentifier (elle lit l'en-tête Authorization). 
                // Les deux seuls endpoints qui lisent un cookie (/refresh et /logout) seront protégés par SameSite=Strict 
                // et par un contrôle de l'en-tête Origin.
                .csrf(csrf -> csrf.disable())

                // Aucune configuration CORS : par défaut, un autre site ne peut pas lire nos réponses.
                // L'application et l'API partagent la même origine.
                .authorizeHttpRequests(auth -> auth
                        // Contrôle de santé : nécessaire à Docker, à la supervision et à notre carte Angular
                        .requestMatchers("/actuator/health/**").permitAll()
                        // Authentification : accessible sans token 
                        .requestMatchers("/api/auth/register", "/api/auth/login",
                                "/api/auth/refresh", "/api/auth/logout").permitAll()
                        // Tout le reste exige un token valide
                        .anyRequest().authenticated())

                // Valide le JWT de l'en-tête « Authorization: Bearer ... » avec le JwtDecoder défini dans JwtConfig
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));

        return http.build();

    }
}

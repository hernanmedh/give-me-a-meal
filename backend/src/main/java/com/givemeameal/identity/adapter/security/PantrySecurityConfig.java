package com.givemeameal.identity.adapter.security;

import com.givemeameal.identity.application.AuthenticatedActor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
public class PantrySecurityConfig {
    @Bean
    SecurityFilterChain pantrySecurity(HttpSecurity http) throws Exception {
        var bearer = new BearerTokenAuthenticationEntryPoint();
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
                .oauth2ResourceServer(server -> server
                        .authenticationEntryPoint((request, response, failure) -> {
                            bearer.commence(request, response, new InsufficientAuthenticationException("Authentication required"));
                            response.setContentType("application/problem+json");
                            response.getWriter().write("""
                                    {"type":"about:blank","title":"Unauthorized","status":401,"code":"AUTHENTICATION_REQUIRED"}
                                    """);
                        })
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                            actorFrom(token);
                            return new JwtAuthenticationToken(token, java.util.List.of());
                        })))
                .build();
    }

    public static AuthenticatedActor actorFrom(Jwt jwt) {
        String issuer = jwt.getClaimAsString("iss");
        String subject = jwt.getSubject();
        if (issuer == null || issuer.isBlank() || subject == null || subject.isBlank()
                || jwt.getExpiresAt() == null) {
            throw new InvalidBearerTokenException("Token is missing required claims");
        }
        return new AuthenticatedActor(issuer, subject);
    }
}

package com.lms.exam.config;

import com.lms.exam.tenantmanagement.context.TenantContextFilter;
import com.lms.exam.tenantmanagement.context.TenantContextResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.config.http.SessionCreationPolicy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, TenantContextResolver tenantContextResolver) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**",
                                "/swagger-ui.html", "/api/v1/public/branding").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .addFilterAfter(new TenantContextFilter(tenantContextResolver), BearerTokenAuthenticationFilter.class)
                .build();
    }

    @Bean
    @ConditionalOnProperty(name = "app.jwt.mode", havingValue = "shared-secret", matchIfMissing = true)
    JwtDecoder jwtDecoder(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.issuer:auth-service}") String issuer,
            @Value("${app.jwt.audience:examination-service}") String audience) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 characters");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        configureValidation(decoder, issuer, audience);
        return decoder;
    }

    @Bean
    @ConditionalOnProperty(name = "app.jwt.mode", havingValue = "keycloak")
    JwtDecoder keycloakJwtDecoder(
            @Value("${app.jwt.keycloak.issuer}") String issuer,
            @Value("${app.jwt.keycloak.jwk-set-uri}") String jwkSetUri,
            @Value("${app.jwt.audience:examination-service}") String audience) {
        if (issuer.isBlank() || jwkSetUri.isBlank() || audience.isBlank()) {
            throw new IllegalStateException("Keycloak issuer, JWK set URI and JWT audience are required");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        configureValidation(decoder, issuer, audience);
        return decoder;
    }

    private void configureValidation(NimbusJwtDecoder decoder, String issuer, String audience) {
        OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getAudience().contains(audience)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Required JWT audience is missing", null));
        decoder.setJwtValidator(jwt -> {
            OAuth2TokenValidatorResult issuerResult = issuerValidator.validate(jwt);
            if (issuerResult.hasErrors()) return issuerResult;
            if (jwt.getExpiresAt() == null) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "JWT expiry is required", null));
            }
            return audienceValidator.validate(jwt);
        });
    }

    Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter scopeConverter = new JwtGrantedAuthoritiesConverter();
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            List<org.springframework.security.core.GrantedAuthority> authorities = new ArrayList<>();
            Collection<org.springframework.security.core.GrantedAuthority> scopes = scopeConverter.convert(jwt);
            if (scopes != null) authorities.addAll(scopes);
            addRoles(authorities, jwt.getClaim("realm_access"));
            addRoles(authorities, jwt.getClaim("roles"));
            addRoles(authorities, jwt.getClaim("role"));
            return authorities;
        });
        return converter;
    }

    private void addRoles(
            List<org.springframework.security.core.GrantedAuthority> authorities, Object claimValue) {
        Collection<?> roles;
        if (claimValue instanceof Map<?, ?> claims
                && claims.get("roles") instanceof Collection<?> roleCollection) {
            roles = roleCollection;
        } else if (claimValue instanceof Collection<?> roleCollection) {
            roles = roleCollection;
        } else if (claimValue instanceof String roleName) {
            roles = List.of(roleName);
        } else {
            return;
        }
        for (Object role : roles) {
            if (role instanceof String name
                    && List.of("PLATFORM_SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
                            "SUPER_ADMIN", "ADMIN", "UNIVERSITY_ADMIN", "DEPARTMENT_ADMIN",
                            "FACULTY", "EXAM_CONTROLLER", "EVALUATOR", "INVIGILATOR",
                            "EXAMINER", "PROCTOR", "CANDIDATE", "STUDENT",
                            "DEPARTMENT", "CONSULTANT", "TEAMLEADER", "VENDOR")
                            .contains(name)) {
                if (name.equals("STUDENT")) name = "CANDIDATE";
                authorities.add(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "ROLE_" + name));
            }
        }
    }
}

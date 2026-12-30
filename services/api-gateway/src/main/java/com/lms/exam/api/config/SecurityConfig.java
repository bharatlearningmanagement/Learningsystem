package com.lms.exam.api.config;


import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.SecurityWebFiltersOrder;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import com.lms.exam.api.filter.SessionValidationFilter;



import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

	@Bean
	public SecurityWebFilterChain securityWebFilterChain(
	        ServerHttpSecurity http,
	        ReactiveStringRedisTemplate redis,
	        @Value("${app.session.idle-timeout-seconds}") long idleSeconds) {
 
        ServerAuthenticationEntryPoint unauthorized = (exchange, ex) ->
                ErrorResponses.write(exchange, HttpStatus.UNAUTHORIZED,
                        "UNAUTHENTICATED", "Authentication required");
        ServerAccessDeniedHandler forbidden = (exchange, ex) ->
                ErrorResponses.write(exchange, HttpStatus.FORBIDDEN,
                        "ACCESS_DENIED", "Access denied");

        http.csrf(ServerHttpSecurity.CsrfSpec::disable)       // token is sent in a header, not a cookie
            .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
            .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
            .cors(Customizer.withDefaults())
            .exceptionHandling(e -> e
                .authenticationEntryPoint(unauthorized)
                .accessDeniedHandler(forbidden))
            .authorizeExchange(a -> a
                .pathMatchers(HttpMethod.OPTIONS).permitAll()
                // TODO: restrict register to ADMIN once an admin user is seeded
                .pathMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register",
                        "/api/auth/forgot-password", "/api/auth/reset-password").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/v1/public/branding").permitAll()
                .pathMatchers("/actuator/health").permitAll()
                .pathMatchers("/api/exam/inspector/**").hasRole("INSPECTOR")
                .pathMatchers("/api/evaluation/**").hasAnyRole("EVALUATOR", "ADMIN")
                .pathMatchers("/api/admin/**").hasRole("ADMIN")
                .anyExchange().authenticated())
            .oauth2ResourceServer(o -> o
                .authenticationEntryPoint(unauthorized)       // JSON body for bad or expired tokens
                .accessDeniedHandler(forbidden)
                .jwt(j -> j.jwtAuthenticationConverter(jwtAuthConverter())));
        http.addFilterAfter(
                new SessionValidationFilter(redis, Duration.ofSeconds(idleSeconds)),
                SecurityWebFiltersOrder.AUTHENTICATION);
       // http.addFilterAfter(new SessionValidationFilter(redis), SecurityWebFiltersOrder.AUTHENTICATION);
        return http.build();
    }

    // Turns the token claim "role": "STUDENT" into the authority ROLE_STUDENT
    private ReactiveJwtAuthenticationConverterAdapter jwtAuthConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return new ReactiveJwtAuthenticationConverterAdapter(converter);
    }

    @Bean
    public ReactiveJwtDecoder jwtDecoder(@Value("${app.jwt.secret}") String secret) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);   // same as auth-service
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 characters");
        }
        return NimbusReactiveJwtDecoder
                .withSecretKey(new SecretKeySpec(keyBytes, "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origin}") String origin) {
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOrigins(List.of(origin));                 // exact origin, never "*"
        c.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        c.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Request-Id", "X-Correlation-Id", "If-Match", "X-Tenant-Id", "X-University-Id"));
        c.setExposedHeaders(List.of("X-Request-Id", "X-Correlation-Id", "Content-Disposition"));
        c.setAllowCredentials(true);
        c.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", c);
        return source;
    }
}

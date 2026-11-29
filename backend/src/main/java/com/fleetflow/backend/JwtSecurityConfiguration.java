package com.fleetflow.backend;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Set;

@Configuration
public class JwtSecurityConfiguration {

    @Bean
    SecretKey jwtSecretKey(
            @Value("${fleetflow.security.jwt-secret}") String secret) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            throw new IllegalStateException(
                    "FLEETFLOW_JWT_SECRET must contain at least 32 bytes.");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
    }

    @Bean
    JwtDecoder jwtDecoder(
            SecretKey jwtSecretKey,
            AuthSessionRepository sessionRepository,
            @Value("${fleetflow.security.jwt-issuer}") String issuer) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        OAuth2TokenValidator<Jwt> sessionValidator = jwt -> {
            if (jwt.getId() != null
                    && sessionRepository.isActive(
                            jwt.getId(),
                            OffsetDateTime.now(ZoneOffset.UTC))) {
                return OAuth2TokenValidatorResult.success();
            }
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error(
                            "invalid_token",
                            "Session is expired or revoked.",
                            null));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer),
                sessionValidator));
        return decoder;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtDecoder jwtDecoder,
            @Value("${fleetflow.security.cookie-secure:true}") boolean secureCookie)
            throws Exception {
        CookieCsrfTokenRepository csrfTokenRepository =
                CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfTokenRepository.setCookiePath("/");
        csrfTokenRepository.setCookieCustomizer(cookie -> cookie
                .sameSite("Strict")
                .secure(secureCookie));
        http.csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .ignoringRequestMatchers(
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/invitations/accept"))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(apiAuthenticationEntryPoint())
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.getWriter().write(
                                    "{\"error\":\"Forbidden\","
                                            + "\"message\":\"Access is denied.\"}");
                        }))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(
                                "/actuator/health",
                                "/api/v1/health",
                                "/api/v1/auth/csrf",
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/invitations/accept")
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole(UserRole.SUPER_ADMIN.name())
                        .requestMatchers("/api/v1/reports/**", "/api/v1/finance/**")
                        .hasAnyRole(
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FINANCE.name())
                        .requestMatchers("/api/v1/auth/invitations")
                        .hasAnyRole(
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name())
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/vehicles/**")
                        .hasAnyRole(
                                UserRole.SUPER_ADMIN.name(),
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name(),
                                UserRole.DISPATCHER.name(),
                                UserRole.VIEWER.name(),
                                UserRole.FINANCE.name())
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/vehicles/**")
                        .hasAnyRole(
                                UserRole.SUPER_ADMIN.name(),
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name())
                        .requestMatchers("/api/v1/vehicles/**")
                        .hasAnyRole(
                                UserRole.SUPER_ADMIN.name(),
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name())
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/drivers/**")
                        .hasAnyRole(
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name(),
                                UserRole.DISPATCHER.name(),
                                UserRole.VIEWER.name())
                        .requestMatchers("/api/v1/drivers/**")
                        .hasAnyRole(
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name())
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/customers/**",
                                "/api/v1/transport-requests/**",
                                "/api/v1/trips/**")
                        .hasAnyRole(
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name(),
                                UserRole.DISPATCHER.name(),
                                UserRole.VIEWER.name())
                        .requestMatchers("/api/v1/customers/**")
                        .hasAnyRole(
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name(),
                                UserRole.DISPATCHER.name())
                        .requestMatchers("/api/v1/transport-requests/**")
                        .hasAnyRole(
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.DISPATCHER.name())
                        .requestMatchers("/api/v1/trips/**")
                        .hasAnyRole(
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name(),
                                UserRole.DISPATCHER.name())
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/maintenance/**",
                                "/api/v1/fuel/**")
                        .hasAnyRole(
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name(),
                                UserRole.FINANCE.name(),
                                UserRole.VIEWER.name())
                        .requestMatchers(
                                "/api/v1/maintenance/**",
                                "/api/v1/fuel/**")
                        .hasAnyRole(
                                UserRole.BUSINESS_ADMIN.name(),
                                UserRole.FLEET_MANAGER.name())
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationEntryPoint(apiAuthenticationEntryPoint())
                        .jwt(jwt -> jwt
                                .decoder(jwtDecoder)
                                .jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .bearerTokenResolver(cookieOrBearerTokenResolver()))
                .addFilterBefore(
                        new CookieCsrfProtectionFilter(),
                        AuthorizationFilter.class)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);
        return http.build();
    }

    private static AuthenticationEntryPoint apiAuthenticationEntryPoint() {
        return (request, response, exception) -> {
            response.setStatus(401);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                    "{\"error\":\"Unauthorized\","
                            + "\"message\":\"Authentication required.\"}");
        };
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    private static BearerTokenResolver cookieOrBearerTokenResolver() {
        DefaultBearerTokenResolver bearerTokenResolver =
                new DefaultBearerTokenResolver();
        Set<String> publicAuthEndpoints = Set.of(
                "/api/v1/auth/register",
                "/api/v1/auth/login",
                "/api/v1/auth/invitations/accept");
        return request -> {
            if (publicAuthEndpoints.contains(request.getServletPath())) {
                return bearerTokenResolver.resolve(request);
            }
            String cookieToken = findCookie(request, "FLEETFLOW_SESSION");
            return cookieToken != null
                    ? cookieToken
                    : bearerTokenResolver.resolve(request);
        };
    }

    private static String findCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }
}

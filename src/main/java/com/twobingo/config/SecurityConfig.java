package com.twobingo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import com.twobingo.service.AccessService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twobingo.dto.ApiError;
import com.twobingo.exceptions.ErrorCode;

import java.util.Arrays;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Autowired
    private AccessService accessService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AllowedOrigins allowedOrigins;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        // TB-19: only the configured frontend origins (twobingo.cors.allowed-origins), never "*"
        configuration.setAllowedOrigins(allowedOrigins.getOrigins());
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(Arrays.asList("*"));
        configuration.setExposedHeaders(Arrays.asList("Authorization"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        source.registerCorsConfiguration("/actuator/**", configuration);
        return source;
    }

    /**
     * Custom AuthorizationManager that validates tokens from Authorization header.
     * Supports Bearer tokens: Authorization: Bearer <token>
     * The token is the connection token of a user, or the guest token of an anonymous player (TB-10).
     */
    @Bean
    public AuthorizationManager<RequestAuthorizationContext> tokenAuthorizationManager() {
        return (authentication, context) -> {
            String authHeader = context.getRequest().getHeader("Authorization");

            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7); // Remove "Bearer " prefix
                if (accessService.resolveToken(token).isPresent()) {
                    return new AuthorizationDecision(true);
                }
            }

            return new AuthorizationDecision(false);
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(authz -> authz
                        // Public endpoints - no authentication required
                        .requestMatchers("/api/twobingo/health").permitAll()
                        .requestMatchers("/api/twobingo/users/login").permitAll()
                        .requestMatchers("/api/twobingo/users/register").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        // anonymous players join with a pseudo only (TB-10); the token is checked in the service
                        .requestMatchers(HttpMethod.POST, "/api/twobingo/join/*").permitAll()

                        // Protected endpoints - require valid bearer token
                        .requestMatchers("/api/twobingo/**").access(tokenAuthorizationManager())
                        .requestMatchers("/actuator/**").access(tokenAuthorizationManager())

                        // Deny everything else by default
                        .anyRequest().denyAll())
                // TBBUG-004: a missing or invalid token is 401 Unauthorized (it was 403 Forbidden)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(invalidTokenEntryPoint()))
                .formLogin(formLogin -> formLogin.disable())
                .httpBasic(httpBasic -> httpBasic.disable());

        return http.build();
    }

    /** Answer 401 with the code E001-invalid-token, like the GlobalExceptionHandler does. */
    private AuthenticationEntryPoint invalidTokenEntryPoint() {
        return (request, response, authException) -> {
            ErrorCode errorCode = ErrorCode.INVALID_TOKEN;
            response.setStatus(errorCode.getStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(objectMapper.writeValueAsString(ApiError.of(errorCode)));
        };
    }

}

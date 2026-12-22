package com.palais.config;

import com.palais.identity.JwtAuthFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final String allowedOrigins;

    public SecurityConfig(
            JwtAuthFilter jwtAuthFilter,
            @Value("${cloud-rasoi.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}") String allowedOrigins) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable()) // Stateless Bearer JWT API + explicit Origin/SameSite cookie checks on refresh/logout
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers -> headers
                .frameOptions(frame -> frame.deny())
                .contentTypeOptions(cto -> {})
                .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
            )
            .authorizeHttpRequests(auth -> auth
                // Health endpoints
                .requestMatchers(HttpMethod.GET, "/actuator/health/**").permitAll()
                // Public Auth bootstrap (Phone.Email redirect callback + OTP + local staff login)
                .requestMatchers("/api/auth/phone-email/status", "/api/auth/phone-email/start", "/api/auth/phone-email/callback").permitAll()
                .requestMatchers("/api/v1/auth/csrf", "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout", "/api/v1/auth/otp/request", "/api/v1/auth/otp/verify", "/api/v1/auth/forgot-password").permitAll()
                // Public catalog & discovery reads
                .requestMatchers(HttpMethod.GET, "/api/v1/kitchens", "/api/v1/kitchens/**", "/api/v1/search", "/api/v1/products", "/api/v1/recipes", "/api/v1/recipes/**", "/api/v1/featured").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/restaurants/**", "/api/products/**", "/api/recipes/**").permitAll()
                // Public support intake
                .requestMatchers(HttpMethod.POST, "/api/v1/newsletter/subscribe", "/api/v1/contact", "/api/newsletter/subscribe", "/api/contact/submit").permitAll()
                // Public catalog assistant (private actions enforce authentication inside service)
                .requestMatchers(HttpMethod.POST, "/api/v1/assistant/chat", "/api/v1/assistant/plan", "/api/v1/assistant/feedback", "/api/v1/assistant/transcriptions").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/assistant/status").permitAll()
                .requestMatchers(HttpMethod.DELETE, "/api/v1/assistant/threads/**").permitAll()
                // Operations require staff roles
                .requestMatchers("/api/v1/operations/**").hasAnyRole("KITCHEN_MANAGER", "DISPATCHER", "RIDER", "ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/kitchens/*/items/*").hasAnyRole("KITCHEN_MANAGER", "ADMIN")
                // Authenticated customer & private endpoints
                .requestMatchers("/api/v1/me/**", "/api/v1/quotes", "/api/v1/orders/**", "/api/v1/assistant/proposals/**", "/api/v1/support/tickets").authenticated()
                // Legacy private routes locked down (no anonymous access)
                .requestMatchers("/api/auth/**", "/api/orders/**", "/api/users/**").authenticated()
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !s.equals("*"))
                .toList();
        configuration.setAllowedOrigins(origins.isEmpty() ? List.of("http://localhost:5173") : origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-XSRF-TOKEN", "X-Requested-With"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}

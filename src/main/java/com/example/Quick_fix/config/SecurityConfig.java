package com.example.Quick_fix.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import lombok.RequiredArgsConstructor;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Value("${app.websocket.allowed-origins}")
    private String allowedOrigins;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers -> headers.frameOptions(frame -> frame.disable()))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/ws/**").permitAll()
                .requestMatchers("/api/bookings/*/tracking/**").authenticated()
                .requestMatchers(
                    "/h2-console/**",
                    "/swagger-ui/**",
                    "/v3/api-docs/**",
                    "/swagger-resources/**"
                ).permitAll()
                .requestMatchers("/api/customers/auth/**", "/api/providers/auth/**").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/support/tickets").hasAnyRole("CUSTOMER", "PROVIDER", "SUPPORT", "ADMIN")
                .requestMatchers("/api/support/**").hasAnyRole("SUPPORT", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/provider/service-applications/my").hasRole("PROVIDER")
                .requestMatchers(HttpMethod.POST, "/api/provider/service-applications").hasRole("PROVIDER")
                .requestMatchers("/api/provider/service-applications/**").hasAnyRole("PROVIDER", "ADMIN")
                .requestMatchers("/api/services/**", "/api/guidance/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/providers", "/api/providers/unique/**", "/api/providers/*").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/reviews/provider/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/payments/webhook").permitAll()
                .requestMatchers("/api/finance/ledger").hasRole("ADMIN")
                .requestMatchers("/api/finance/provider/**").hasAnyRole("PROVIDER", "ADMIN")
                .requestMatchers("/api/customers/**").hasAnyRole("CUSTOMER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/bookings").hasAnyRole("CUSTOMER", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/bookings/customer/**").hasAnyRole("CUSTOMER", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/bookings/provider/**").hasAnyRole("PROVIDER", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/bookings").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/bookings/*/provider", "/api/bookings/*/cancel").hasAnyRole("CUSTOMER", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/bookings/*/accept", "/api/bookings/*/reject", "/api/bookings/*/start", "/api/bookings/*/complete", "/api/bookings/*/provider-cancel", "/api/bookings/*/en-route", "/api/bookings/*/nearby", "/api/bookings/*/arrived").hasAnyRole("PROVIDER", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/bookings/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/reviews").hasAnyRole("CUSTOMER", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/reviews/customer/**").hasAnyRole("CUSTOMER", "ADMIN")
                // The service methods enforce booking/payment ownership for these routes.
                .requestMatchers(HttpMethod.POST, "/api/payments/orders", "/api/payments/verify").authenticated()
                .requestMatchers("/api/payments/**", "/api/bookings/*/payment").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/providers/**").hasAnyRole("PROVIDER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/providers/**").hasAnyRole("PROVIDER", "ADMIN")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().authenticated()
            );

        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim).filter(origin -> !origin.isEmpty()).toList());
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", "X-Requested-With", "Accept", "Origin", "Access-Control-Request-Method", "Access-Control-Request-Headers"));
        configuration.setExposedHeaders(List.of("Authorization"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}

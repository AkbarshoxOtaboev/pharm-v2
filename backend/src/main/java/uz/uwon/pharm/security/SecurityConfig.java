package uz.uwon.pharm.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import uz.uwon.pharm.audit.AuditLogFilter;
import uz.uwon.pharm.auth.JwtFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtFilter jwtFilter;
    private final AuditLogFilter auditLogFilter;
    private final CustomUserDetailsService customUserDetailsService;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .userDetailsService(customUserDetailsService)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/files/**").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/users/couriers").hasAnyRole("ADMIN", "OPERATOR", "VIEWER")
                        .requestMatchers("/api/v1/users/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/audit-logs", "/api/v1/audit-logs/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/store", "/api/v1/store/**").hasAnyRole("ADMIN", "VIEWER")
                        .requestMatchers("/api/v1/store/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/inventory/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/statistics/courier/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/courier-stock/transfer", "/api/v1/courier-stock/return",
                                "/api/v1/courier-stock/history",
                                "/api/v1/cash-register/summary", "/api/v1/cash-register/page",
                                "/api/v1/cash-register/daily-report/page",
                                "/api/v1/cash-register/courier/*/return-all")
                            .hasRole("ADMIN")
                        .requestMatchers("/api/v1/courier/**").hasRole("COURIER")
                        .requestMatchers("/api/v1/auth/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/orders/export").hasAnyRole("ADMIN", "OPERATOR", "VIEWER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/**").hasAnyRole("ADMIN", "OPERATOR", "COURIER", "VIEWER")
                        .requestMatchers("/api/v1/**").hasAnyRole("ADMIN", "OPERATOR", "COURIER")
                        .requestMatchers(HttpMethod.GET,
                                "/",
                                "/index.html",
                                "/favicon.svg",
                                "/icons.svg",
                                "/login-hero.jpg",
                                "/login-bg.png",
                                "/*.jpg",
                                "/*.jpeg",
                                "/*.png",
                                "/*.webp",
                                "/*.gif",
                                "/*.svg",
                                "/*.ico",
                                "/assets/**",
                                "/avatars/**",
                                "/login",
                                "/admin",
                                "/admin/**",
                                "/operator",
                                "/operator/**",
                                "/courier",
                                "/courier/**",
                                "/viewer",
                                "/viewer/**"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(auditLogFilter, JwtFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}

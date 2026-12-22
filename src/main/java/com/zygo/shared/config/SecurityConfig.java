package com.zygo.shared.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import com.zygo.shared.security.JwtAuthenticationFilter;
import java.time.Instant;
import java.util.UUID;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        /*
         * Security flow:
         *
         * 1. CSRF is disabled because the API uses stateless bearer JWTs rather
         *    than browser session cookies.
         *
         * 2. The application creates no HTTP session.
         *
         * 3. JwtAuthenticationFilter runs before Spring's standard username/
         *    password filter. It recognizes the Authorization: Bearer header.
         *
         * 4. Public request matchers bypass authentication:
         *      - health endpoint
         *      - OTP send and verify endpoints
         *      - refresh endpoint
         *      - Razorpay webhook
         *
         * 5. Every other request requires an authenticated principal.
         *
         * 6. If an unauthenticated principal reaches a protected route,
         *    Spring invokes authenticationEntryPoint and returns JSON 401.
         */
        http
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health").permitAll()
.requestMatchers(
    "/api/v1/auth/login",
    "/api/v1/auth/otp/**",
    "/api/v1/auth/send-otp",
    "/api/v1/auth/verify-otp",
    "/api/v1/auth/refresh"
).permitAll()                .requestMatchers("/api/v1/webhooks/razorpay").permitAll()
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                    String body = """
                        {"success":false,"data":null,"error":{"code":"UNAUTHORIZED","message":"Authentication required"},"traceId":"%s","timestamp":"%s"}
                        """.formatted(traceId, Instant.now()).trim();
                    response.getWriter().write(body);
                })
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public UserDetailsService userDetailsService() {
        return new InMemoryUserDetailsManager();
    }
}
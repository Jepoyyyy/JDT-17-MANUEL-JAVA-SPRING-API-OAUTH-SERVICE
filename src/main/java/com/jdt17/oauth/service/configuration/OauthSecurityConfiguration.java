package com.jdt17.oauth.service.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security configuration for the OAuth service.
 * <p>
 * <b>Why everything is disabled:</b><br>
 * This service sits behind an API gateway that handles token validation and routing.
 * The gateway is responsible for authenticating requests and forwarding the user's UUID
 * via the {@code X-User-ID} header. Therefore, this service does NOT need Spring Security
 * filters — all endpoints are open ({@code permitAll()}).
 * <p>
 * <b>What this class provides:</b>
 * <ul>
 *   <li>{@link #filterChain} — Disables CSRF, HTTP Basic, and Form Login; permits all requests.</li>
 *   <li>{@link #passwordEncoder} — Provides a BCrypt encoder bean used by
 *       {@code RegisterImplementation} to hash passwords and by {@code LoginImplementation}
 *       to validate them.</li>
 * </ul>
 * <p>
 * <b>Security flow:</b>
 * <pre>
 * Client → API Gateway (validates JWT, extracts user ID) → This Service (open endpoints)
 * </pre>
 *
 * @see com.jdt17.oauth.service.service.module.RegisterImplementation
 * @see com.jdt17.oauth.service.service.module.LoginImplementation
 */
@Configuration
@EnableWebSecurity
public class OauthSecurityConfiguration {

    /**
     * Configures the HTTP security filter chain.
     * <p>
     * Since authentication is handled by the gateway, this service:
     * <ul>
     *   <li>Disables CSRF — not needed for stateless REST APIs behind a gateway</li>
     *   <li>Permits all requests — no Spring Security authorization checks</li>
     *   <li>Disables HTTP Basic and Form Login — no built-in auth mechanisms</li>
     * </ul>
     *
     * @param http The {@link HttpSecurity} builder provided by Spring Security
     * @return The configured {@link SecurityFilterChain}
     * @throws Exception If security configuration fails
     */
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable());
        return http.build();
    }

    /**
     * Provides a BCrypt password encoder bean.
     * <p>
     * <b>How BCrypt works:</b>
     * <ul>
     *   <li>{@code encode(rawPassword)} — Hashes a plain-text password with a random salt.
     *       Each call produces a different hash for the same input (salt is embedded in the output).</li>
     *   <li>{@code matches(rawPassword, encodedPassword)} — Compares a plain-text password
     *       against a stored BCrypt hash. Returns {@code true} if they match.</li>
     * </ul>
     * <p>
     * <b>Usage in this project:</b>
     * <ul>
     *   <li>Register: {@code passwordEncoder.encode(password)} → stores hashed password in DB</li>
     *   <li>Login: {@code passwordEncoder.matches(inputPassword, dbHash)} → validates credentials</li>
     * </ul>
     *
     * @return A new {@link BCryptPasswordEncoder} instance
     */
    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

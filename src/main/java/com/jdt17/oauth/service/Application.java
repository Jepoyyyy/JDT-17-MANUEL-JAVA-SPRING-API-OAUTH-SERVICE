package com.jdt17.oauth.service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Main entry point for the JDT-17 OAuth Service.
 * <p>
 * This is a Spring Boot application that provides OAuth authentication and registration
 * services. It exposes RESTful endpoints under {@code /api/v1/oauth/} for:
 * <ul>
 *   <li><b>Login</b> — {@code POST /api/v1/oauth/login} — Authenticates a user and returns a JWE token.</li>
 *   <li><b>Register</b> — {@code POST /api/v1/oauth/register} — Registers a new user with BCrypt-hashed password.</li>
 *   <li><b>Profile</b> — {@code GET /api/v1/oauth/profile} — Retrieves user profile by UUID (expects gateway to pass X-User-ID).</li>
 * </ul>
 * <p>
 * <b>Tech stack:</b>
 * <ul>
 *   <li>Spring Boot (Servlet/MVC, not WebFlux)</li>
 *   <li>PostgreSQL via Spring Data JPA + HikariCP connection pool</li>
 *   <li>Redis for caching (planned, not yet fully integrated)</li>
 *   <li>Nimbus JOSE+JWT for JWE (encrypted JWT) token generation</li>
 *   <li>BCrypt for password hashing</li>
 *   <li>i18n support via Accept-Language header (English and Indonesian)</li>
 * </ul>
 * <p>
 * <b>Architecture layers (request flow):</b>
 * <pre>
 * Client → Controller → Interface → Implementation → Repository → Database
 *                          ↓
 *                    RequestWrapperDTO (body + headers)
 *                          ↓
 *                    RestApiResponse&lt;T&gt; (code + result + message + error)
 * </pre>
 * <p>
 * <b>Configuration files:</b>
 * <ul>
 *   <li>{@code application.yaml} — DB connection, HikariCP pool, server port (default 8083)</li>
 *   <li>{@code certs/} — RSA key pair for JWE encryption (public-key.pem, private-key.pem)</li>
 *   <li>{@code language/messages/} — i18n properties (messages_en.properties, messages_id.properties)</li>
 * </ul>
 *
 * @see com.jdt17.oauth.service.configuration.OauthSecurityConfiguration
 * @see com.jdt17.oauth.service.configuration.JWTConfiguration
 * @see com.jdt17.oauth.service.configuration.InternationalizationConfiguration
 */
@SpringBootApplication
public class Application {

    /**
     * Bootstraps the Spring Boot application.
     * <p>
     * {@link SpringApplication#run} does the following:
     * <ol>
     *   <li>Creates the Spring ApplicationContext (IoC container)</li>
     *   <li>Scans for {@code @Configuration}, {@code @Service}, {@code @Repository}, {@code @Controller} beans</li>
     *   <li>Auto-configures DataSource, JPA, Redis, and web MVC based on classpath dependencies</li>
     *   <li>Starts the embedded Tomcat server on the configured port</li>
     * </ol>
     *
     * @param args Command-line arguments passed to the application (e.g., {@code --server.port=9090})
     */
    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}

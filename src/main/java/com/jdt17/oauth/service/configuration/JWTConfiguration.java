package com.jdt17.oauth.service.configuration;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * JWT (JSON Web Token) configuration for the OAuth service.
 * <p>
 * This class sets up RSA-based encryption for JWE (JSON Web Encryption) tokens.
 * Unlike a standard signed JWT (JWS), a JWE token is <b>encrypted</b> — meaning the
 * payload is unreadable without the private key. This provides an extra layer of security.
 * <p>
 * <b>How it works:</b>
 * <ol>
 *   <li>An RSA key pair is stored in {@code src/main/resources/certs/}:
 *       <ul>
 *         <li>{@code public-key.pem} — Used to <b>encrypt</b> the JWT (generate token)</li>
 *         <li>{@code private-key.pem} — Used to <b>decrypt</b> the JWT (validate token)</li>
 *       </ul>
 *   </li>
 *   <li>The {@link #jwtEncoder} bean is registered for Spring Security's OAuth2 support.</li>
 *   <li>The {@link #jwtDecoder} bean is registered for validating incoming tokens.</li>
 *   <li>Static helper methods ({@link #loadPublicKey}, {@link #loadPrivateKey}) are used
 *       by {@link com.jdt17.oauth.service.service.utility.OauthJWTUtility} for manual
 *       JWE encryption/decryption using the Nimbus JOSE+JWT library.</li>
 * </ol>
 * <p>
 * <b>JWE vs JWS:</b>
 * <pre>
 * JWS (signed):  header.payload.signature     → Anyone can read, but can't tamper
 * JWE (encrypted): header.encrypted_key.iv.ciphertext.tag → Nobody can read without the private key
 * </pre>
 * <p>
 * <b>Key files location:</b> {@code src/main/resources/certs/}
 *
 * @see com.jdt17.oauth.service.service.utility.OauthJWTUtility
 */
@Configuration
public class JWTConfiguration {

    /**
     * Creates a JWT encoder that can sign and encrypt JWTs using the RSA key pair.
     * <p>
     * Uses {@link NimbusJwtEncoder} with a JWK (JSON Web Key) source containing
     * both the public and private RSA keys.
     *
     * @return A configured {@link JwtEncoder} bean
     * @throws GeneralSecurityException If RSA key parsing fails
     * @throws IOException              If PEM file cannot be read
     */
    @Bean
    public JwtEncoder jwtEncoder() throws GeneralSecurityException, IOException {
        // Load RSA private and public keys from the resources directory
        RSAPrivateKey privateKey = loadPrivateKey("certs/private-key.pem");
        RSAPublicKey publicKey = loadPublicKey("certs/public-key.pem");

        // Create RSA key representation for JWK
        JWK jwk = new RSAKey.Builder(publicKey).privateKey(privateKey).build();
        JWKSource<SecurityContext> jwkSource = new ImmutableJWKSet<>(new JWKSet(jwk));
        return new NimbusJwtEncoder(jwkSource);
    }

    /**
     * Creates a JWT decoder that can verify and decrypt JWTs using the RSA public key.
     *
     * @return A configured {@link JwtDecoder} bean
     * @throws GeneralSecurityException If RSA key parsing fails
     * @throws IOException              If PEM file cannot be read
     */
    @Bean
    public JwtDecoder jwtDecoder() throws GeneralSecurityException, IOException {
        // Use the public key to create the JwtDecoder
        RSAPublicKey publicKey = loadPublicKey("certs/public-key.pem");
        return NimbusJwtDecoder.withPublicKey(publicKey).build();
    }


    /**
     * Loads and parses an RSA private key from a PEM file in the classpath resources.
     * <p>
     * <b>Steps:</b>
     * <ol>
     *   <li>Reads the PEM file content from the classpath</li>
     *   <li>Strips the PEM markers ({@code -----BEGIN PRIVATE KEY-----} / {@code -----END PRIVATE KEY-----})</li>
     *   <li>Base64-decodes the remaining content into raw key bytes</li>
     *   <li>Converts bytes to an {@link RSAPrivateKey} using PKCS#8 encoding</li>
     * </ol>
     *
     * @param path Classpath-relative path to the PEM file (e.g., {@code "certs/private-key.pem"})
     * @return The parsed {@link RSAPrivateKey}
     * @throws IllegalStateException If the key file is missing, malformed, or cannot be parsed
     */
    public static RSAPrivateKey loadPrivateKey(String path) {
        try {
            // Load PEM file from resources
            String key = readKeyFromFile(path);

            // Remove PEM file markers
            key = key.replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");

            // Decode base64-encoded key
            byte[] keyBytes = Base64.getDecoder().decode(key);

            // Generate RSA private key
            PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(keyBytes);
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            return (RSAPrivateKey) keyFactory.generatePrivate(keySpec);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load private key from path: " + path, e);
        }
    }

    /**
     * Loads and parses an RSA public key from a PEM file in the classpath resources.
     * <p>
     * <b>Steps:</b>
     * <ol>
     *   <li>Reads the PEM file content from the classpath</li>
     *   <li>Strips the PEM markers ({@code -----BEGIN PUBLIC KEY-----} / {@code -----END PUBLIC KEY-----})</li>
     *   <li>Base64-decodes the remaining content into raw key bytes</li>
     *   <li>Converts bytes to an {@link RSAPublicKey} using X.509 encoding</li>
     * </ol>
     *
     * @param path Classpath-relative path to the PEM file (e.g., {@code "certs/public-key.pem"})
     * @return The parsed {@link RSAPublicKey}
     * @throws IOException              If the PEM file cannot be read
     * @throws GeneralSecurityException If the key cannot be parsed or is invalid
     */
    public static RSAPublicKey loadPublicKey(String path) throws IOException, GeneralSecurityException {
        try {
            // Load PEM file from resources
            String key = readKeyFromFile(path);

            // Remove PEM file markers
            key = key.replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s", "");

            // Decode base64-encoded key
            byte[] keyBytes = Base64.getDecoder().decode(key);

            // Generate RSA public key
            X509EncodedKeySpec keySpec = new X509EncodedKeySpec(keyBytes);
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            return (RSAPublicKey) keyFactory.generatePublic(keySpec);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load public key from path: " + path, e);
        }
    }

    /**
     * Helper method to read a PEM key file from the classpath resources.
     * <p>
     * Uses Spring's {@link ClassPathResource} to load the file, then reads all lines
     * into a single string. This string is then processed by the caller to strip PEM
     * markers and Base64-decode the key material.
     *
     * @param path Classpath-relative path (e.g., {@code "certs/public-key.pem"})
     * @return The full text content of the PEM file
     * @throws Exception If the file cannot be read
     */
    private static String readKeyFromFile(String path) throws Exception {
        Resource resource = new ClassPathResource(path);
        try (BufferedReader br = new BufferedReader(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder keyBuilder = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                keyBuilder.append(line).append("\n");
            }
            return keyBuilder.toString();
        }
    }
}

package com.jdt17.oauth.service.service.utility;

import com.jdt17.oauth.service.components.runtime.exception.CoreThrowHandler;
import com.jdt17.oauth.service.configuration.JWTConfiguration;
import com.jdt17.oauth.service.data.module.UserDTO;
import com.jdt17.oauth.service.data.response.RestApiError;
import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.crypto.RSADecrypter;
import com.nimbusds.jose.crypto.RSAEncrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * Utility class for generating and decrypting JWE (JSON Web Encryption) tokens.
 * <p>
 * Unlike a standard signed JWT (JWS), a JWE token is <b>fully encrypted</b> — the payload
 * is unreadable without the RSA private key. This service uses the Nimbus JOSE+JWT library
 * for all cryptographic operations.
 * <p>
 * <b>Encryption details:</b>
 * <ul>
 *   <li>Key encryption: {@code RSA-OAEP-256} (RSA with OAEP padding and SHA-256)</li>
 *   <li>Content encryption: {@code A256GCM} (AES-256 in GCM mode)</li>
 *   <li>Public key: {@code certs/public-key.pem} — used for encryption</li>
 *   <li>Private key: {@code certs/private-key.pem} — used for decryption</li>
 * </ul>
 * <p>
 * <b>JWE token structure (serialized):</b>
 * <pre>
 * header.encrypted_key.iv.ciphertext.authentication_tag
 * </pre>
 * <p>
 * <b>Usage in this project:</b>
 * <ul>
 *   <li>{@link #generateOAUTHToken} — Called by LoginImplementation and RegisterImplementation to create access tokens</li>
 *   <li>{@link #resolveSubjectFromEncryptedToken} — Called by ProfileImplementation or the gateway to validate and extract the user ID from a token</li>
 * </ul>
 * <p>
 * <b>JWT Claims included in the token:</b>
 * <ul>
 *   <li>{@code sub} — User UUID (primary key from mt_users)</li>
 *   <li>{@code iss} — Client IP address (from X-User-IP header)</li>
 *   <li>{@code exp} — Expiration time (issued_at + TTL)</li>
 *   <li>{@code iat} — Issued-at time</li>
 *   <li>{@code AUTH_ACCESS} — User UUID (duplicate claim for compatibility)</li>
 *   <li>{@code user_id} — User UUID</li>
 *   <li>{@code user_full_name} — User's full name</li>
 *   <li>{@code user_email} — User's email address</li>
 * </ul>
 *
 * @see com.jdt17.oauth.service.configuration.JWTConfiguration
 * @see com.jdt17.oauth.service.service.module.LoginImplementation
 * @see com.jdt17.oauth.service.service.module.RegisterImplementation
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class OauthJWTUtility {

    private final MessageSource messageSource;

    /**
     * Generates an encrypted JWE (JSON Web Encryption) access token for an authenticated user.
     * <p>
     * <b>Process:</b>
     * <ol>
     *   <li>Computes issued-at and expiration timestamps using the provided TTL</li>
     *   <li>Loads the RSA public key from {@code certs/public-key.pem}</li>
     *   <li>Builds a {@link JWTClaimsSet} with user identity claims (sub, user_id, email, etc.)</li>
     *   <li>Encrypts the JWT using RSA-OAEP-256 + A256GCM algorithms</li>
     *   <li>Serializes and returns the compact JWE string</li>
     * </ol>
     * <p>
     * <b>On failure:</b> Logs the error and throws {@link CoreThrowHandler} with
     * {@link RestApiError#INTERNAL_SERVER_ERROR}.
     *
     * @param userDTO  The authenticated user's data (provides UUID, name, email for claims)
     * @param TTL      Token time-to-live in seconds (default: 90 seconds)
     * @param remoteIP The client's IP address (stored as the {@code iss} claim)
     * @return The serialized encrypted JWE token string
     * @throws CoreThrowHandler If encryption fails (key loading error, JOSE exception, etc.)
     */
    public String generateOAUTHToken(
            UserDTO userDTO,
            int TTL,
            String remoteIP
    )  {
        try {
            // 1. Define token issuance and expiration times
            Instant ISSUED_AT = Instant.now();
            Instant EXPIRE_AT = ISSUED_AT.plusSeconds(TTL);

            // 2. Load RSA public key for encryption
            RSAPublicKey publicKey = JWTConfiguration.loadPublicKey("certs/public-key.pem");

            // 3. Build the JWT Claims Set
            JWTClaimsSet.Builder claimsBuilder = new JWTClaimsSet.Builder()
                    .subject(String.valueOf(userDTO.getUsersId()))
                    .issuer(remoteIP)
                    .expirationTime(Date.from(EXPIRE_AT))
                    .issueTime(Date.from(ISSUED_AT))
                    .claim("AUTH_ACCESS", userDTO.getUsersId());


            Map<String, String> additionalClaims = getAdditionalClaims(userDTO);
            additionalClaims.forEach(claimsBuilder::claim);

            JWTClaimsSet jwtClaimsSet = claimsBuilder.build();

            // 4. Encrypt the JWT
            JWEHeader header = new JWEHeader.Builder(
                    JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM
            ).contentType("JWT") // Optional header parameter for nested JWT
                    .build();

            EncryptedJWT encryptedJWT = new EncryptedJWT(header, jwtClaimsSet);

            // Perform encryption with the public key
            RSAEncrypter encrypter = new RSAEncrypter(publicKey);
            encryptedJWT.encrypt(encrypter);

            // 5. Serialize and return the JWT
            String jwtToken = encryptedJWT.serialize();

            log.info("[OauthJWTUtility:GENERATE_ACCESS_TOKEN] Token CREATION completed for:{}", userDTO.getUsersFullname());

            return jwtToken;
        } catch (JOSEException | GeneralSecurityException | IOException e) {
            log.error("[OauthJWTUtility:GENERATE_ACCESS_TOKEN] Token CREATION failed for:{}", userDTO.getUsersFullname());
            log.error("[OauthJWTUtility:GENERATE_ACCESS_TOKEN] Exception:{}", e.getMessage());
            throw new CoreThrowHandler(RestApiError.INTERNAL_SERVER_ERROR, null, messageSource);
        }
    }

    /**
     * Decrypts a JWE token and extracts the subject claim (user UUID).
     * <p>
     * <b>Process:</b>
     * <ol>
     *   <li>Loads the RSA private key from {@code certs/private-key.pem}</li>
     *   <li>Parses the compact serialized JWE string</li>
     *   <li>Decrypts using {@link RSADecrypter} with the private key</li>
     *   <li>Extracts and validates the {@code sub} (subject) claim</li>
     * </ol>
     * <p>
     * <b>On failure:</b> Throws {@link CoreThrowHandler} with {@link RestApiError#UNAUTHORIZED}.
     * This happens when:
     * <ul>
     *   <li>The token is malformed or corrupted</li>
     *   <li>The token was encrypted with a different public key</li>
     *   <li>The subject claim is null or blank</li>
     * </ul>
     *
     * @param serializedJwt The compact serialized JWE token from the client
     * @return The subject claim (user UUID as string)
     * @throws CoreThrowHandler If decryption fails or subject is missing
     */
    public String resolveSubjectFromEncryptedToken(String serializedJwt) {
        try {
            RSAPrivateKey privateKey = JWTConfiguration.loadPrivateKey("certs/private-key.pem");
            EncryptedJWT encryptedJWT = EncryptedJWT.parse(serializedJwt);
            encryptedJWT.decrypt(new RSADecrypter(privateKey));
            String subject = encryptedJWT.getJWTClaimsSet().getSubject();
            if (subject == null || subject.isBlank()) {
                throw new CoreThrowHandler(RestApiError.UNAUTHORIZED, messageSource);
            }
            return subject;
        } catch (JOSEException | ParseException e) {
            log.warn("[OauthJWTUtility:RESOLVE_SUBJECT] Invalid or unreadable token: {}", e.getMessage());
            throw new CoreThrowHandler(RestApiError.UNAUTHORIZED, messageSource);
        }
    }

    /**
     * Builds a map of additional claims to include in the JWT token.
     * <p>
     * These claims are added on top of the standard JWT claims (sub, iss, exp, iat)
     * to provide easy access to user information without needing a database lookup.
     *
     * @param userDTO The user whose data will be embedded as claims
     * @return A map of claim name to claim value
     */
    private static Map<String, String> getAdditionalClaims(UserDTO userDTO) {
        Map<String, String> additionalClaims = new HashMap<>();
        additionalClaims.put("user_id", String.valueOf(userDTO.getUsersId()));
        additionalClaims.put("user_full_name", userDTO.getUsersFullname());
        additionalClaims.put("user_email", userDTO.getUsersEmail());

        return additionalClaims;
    }
}

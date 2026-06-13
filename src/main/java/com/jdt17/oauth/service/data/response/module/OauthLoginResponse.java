package com.jdt17.oauth.service.data.response.module;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

/**
 * Response DTO returned after successful login or profile retrieval.
 * <p>
 * This object is wrapped inside a {@link com.jdt17.oauth.service.data.response.RestApiResponse}
 * and sent back to the client. It contains the encrypted JWE token and the user's full name.
 * <p>
 * <b>JSON output example:</b>
 * <pre>{@code
 * {
 *   "code": 200,
 *   "result": {
 *     "token": "eyJjdHkiOiJKV1QiLCJlbmMiOiJBMjU2R0NNIiwiYWxnIjoiUlNBLU9BRVAtMjU2In0...",
 *     "users_full_name": "John Doe"
 *   },
 *   "message": "KAMU BERHASIL LOGIN"
 * }
 * }</pre>
 * <p>
 * <b>How it's used:</b>
 * <ul>
 *   <li>Created in {@link com.jdt17.oauth.service.service.module.LoginImplementation#login} after successful authentication.</li>
 *   <li>Also used by {@link com.jdt17.oauth.service.service.module.ProfileImplementation#getProfile} for profile retrieval.</li>
 *   <li>The {@code token} is a JWE (encrypted JWT) — clients must pass it to the gateway for subsequent requests.</li>
 *   <li>Token TTL is 90 seconds by default (configured in the implementation layer).</li>
 * </ul>
 *
 * @see com.jdt17.oauth.service.data.response.RestApiResponse
 * @see com.jdt17.oauth.service.service.module.LoginImplementation
 */
@Getter
@Setter
public class OauthLoginResponse {

    /**
     * The encrypted JWE (JSON Web Encryption) access token.
     * <p>
     * Serialized as {@code "token"} in JSON. This token is:
     * <ul>
     *   <li>Encrypted using RSA-OAEP-256 + A256GCM algorithms</li>
     *   <li>Contains claims: {@code sub} (user UUID), {@code iss} (client IP), {@code exp}, {@code iat},
     *       {@code user_id}, {@code user_full_name}, {@code user_email}, {@code AUTH_ACCESS}</li>
     *   <li>Expires after 90 seconds (configurable via {@code ATT_ACCESS_TTL_SECONDS})</li>
     *   <li>Must be decrypted with the RSA private key ({@code certs/private-key.pem})</li>
     * </ul>
     */
    @JsonProperty("token")
    private String authToken;

    /**
     * The full name of the authenticated user.
     * <p>
     * Serialized as {@code "users_full_name"} in JSON. Retrieved from the
     * {@code users_fullname} column in the {@code mt_users} database table.
     */
    @JsonProperty("users_full_name")
    private String usersFullName;
}

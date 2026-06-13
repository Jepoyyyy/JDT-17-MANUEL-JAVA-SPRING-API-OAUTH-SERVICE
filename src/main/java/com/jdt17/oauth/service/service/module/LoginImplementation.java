package com.jdt17.oauth.service.service.module;

import com.jdt17.oauth.service.components.runtime.exception.CoreThrowHandler;
import com.jdt17.oauth.service.data.module.UserDTO;
import com.jdt17.oauth.service.data.request.OauthLoginRequest;
import com.jdt17.oauth.service.data.request.RequestWrapperDTO;
import com.jdt17.oauth.service.data.response.RestApiError;
import com.jdt17.oauth.service.data.response.RestApiResponse;
import com.jdt17.oauth.service.data.response.module.OauthLoginResponse;
import com.jdt17.oauth.service.service.repository.OauthRepository;
import com.jdt17.oauth.service.service.utility.OauthJWTUtility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.ZonedDateTime;
import java.util.Optional;

/**
 * Service implementation for user login authentication.
 * <p>
 * This class implements {@link LoginInterface} and contains the core business logic for
 * authenticating users. It is the only class that should be modified when changing login behavior.
 * <p>
 * <b>Login flow:</b>
 * <pre>
 * 1. Extract OauthLoginRequest from the RequestWrapperDTO
 * 2. Query database for user by email via OauthRepository.getByUsersEmail()
 * 3. If user not found → throw CoreThrowHandler(ACCOUNT_NOT_FOUND)
 * 4. Generate encrypted JWE token via OauthJWTUtility.generateOAUTHToken()
 * 5. Set token + user's full name into OauthLoginResponse
 * 6. Return wrapped in RestApiResponse with HTTP 200
 * </pre>
 * <p>
 * <b>Dependencies:</b>
 * <ul>
 *   <li>{@link OauthRepository} — Queries the {@code mt_users} table in PostgreSQL</li>
 *   <li>{@link OauthJWTUtility} — Generates JWE (encrypted JWT) tokens</li>
 *   <li>{@link MessageSource} — Provides i18n message resolution for error messages</li>
 *   <li>{@link org.springframework.data.redis.core.RedisTemplate} — Injected but not yet used
 *       (planned for session/token caching in future iterations)</li>
 * </ul>
 * <p>
 * <b>Token details:</b>
 * <ul>
 *   <li>TTL: 90 seconds ({@code ATT_ACCESS_TTL_SECONDS})</li>
 *   <li>Issuer: Client's IP address (from X-User-IP header, passed via RequestWrapperDTO)</li>
 *   <li>Encryption: RSA-OAEP-256 + A256GCM</li>
 * </ul>
 * <p>
 * <b>Error handling:</b>
 * <ul>
 *   <li>Account not found: throws {@link CoreThrowHandler} with {@link RestApiError#ACCOUNT_NOT_FOUND} (HTTP 400)</li>
 *   <li>JWT generation failure: thrown internally by {@link OauthJWTUtility} as INTERNAL_SERVER_ERROR</li>
 * </ul>
 * <p>
 * <b>Note:</b> Password validation against the stored BCrypt hash is NOT yet implemented.
 * Currently, any valid email in the database will receive a token regardless of password.
 * This should be fixed by adding a {@code BCryptPasswordEncoder.matches()} check.
 *
 * @see LoginInterface
 * @see com.jdt17.oauth.service.controller.module.LoginController
 * @see OauthJWTUtility
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LoginImplementation implements LoginInterface {

    /** Token time-to-live in seconds. After this, the JWE token expires and cannot be decrypted. */
    private static final int ATT_ACCESS_TTL_SECONDS = 90;

    /**
     * Redis template for future session/token caching.
     * <p>
     * Currently injected but unused. Planned for storing active sessions,
     * rate limiting login attempts, or caching user data.
     */
    /* ini but integrate redis */
    private final RedisTemplate<String, Object> redisTemplate;

    /** JWT utility for generating and decrypting JWE tokens. */
    private final OauthJWTUtility oauthJWTUtility;

    /** Repository for querying the {@code mt_users} table. */
    private final OauthRepository oauthRepository;

    /** i18n message source for translating error messages based on Accept-Language header. */
    private final MessageSource messageSource;


    /**
     * Authenticates a user and returns an encrypted JWT token.
     * <p>
     * This method is called by {@link com.jdt17.oauth.service.controller.module.LoginController#getUserLogin}
     * after request validation has passed.
     * <p>
     * <b>Step-by-step:</b>
     * <ol>
     *   <li>Extracts the {@link OauthLoginRequest} from the wrapper</li>
     *   <li>Queries the database for a user with the provided email</li>
     *   <li>If not found → throws {@link CoreThrowHandler} with ACCOUNT_NOT_FOUND error</li>
     *   <li>Generates a JWE token with 90-second TTL using the user's data</li>
     *   <li>Sets the token and user's full name into the response DTO</li>
     *   <li>Returns a success response wrapped in {@link RestApiResponse}</li>
     * </ol>
     *
     * @param requestWrapperDTO Contains the {@link OauthLoginRequest} body plus all request headers
     *                          (IP, timezone, device info, etc.)
     * @return A {@link RestApiResponse} containing {@link OauthLoginResponse} with the JWE token and user's full name
     * @throws CoreThrowHandler If the email is not found in the database ({@link RestApiError#ACCOUNT_NOT_FOUND})
     */
    @Override
    public RestApiResponse<OauthLoginResponse> login(RequestWrapperDTO<OauthLoginRequest> requestWrapperDTO) throws CoreThrowHandler {

        /* LOGIN BUAT LOGIC */

        OauthLoginResponse oauthLoginResponse = new OauthLoginResponse();

        OauthLoginRequest request = requestWrapperDTO.getRequest();

        Optional<UserDTO> userDTO = oauthRepository.getByUsersEmail(request.getOauthLoginRequestEmail());

        if(userDTO.isEmpty()) {
            throw new CoreThrowHandler(RestApiError.ACCOUNT_NOT_FOUND, messageSource);
        }

        String jwt = oauthJWTUtility.generateOAUTHToken(userDTO.get(), ATT_ACCESS_TTL_SECONDS, requestWrapperDTO.getRequestRemoteIp());

        oauthLoginResponse.setAuthToken(jwt);
        oauthLoginResponse.setUsersFullName(userDTO.get().getUsersFullname());

        return RestApiResponse.<OauthLoginResponse>builder()
                .restApiResponseHttpCode(HttpStatus.OK.value())
                .restApiResponseResult(oauthLoginResponse)
                .restApiResponseMessage("KAMU BERHASIL LOGIN")
                .build();
    }
}

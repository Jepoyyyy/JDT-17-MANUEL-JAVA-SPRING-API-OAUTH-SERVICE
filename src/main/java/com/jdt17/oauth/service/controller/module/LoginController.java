package com.jdt17.oauth.service.controller.module;


import com.jdt17.oauth.service.components.runtime.exception.CoreThrowHandler;
import com.jdt17.oauth.service.data.request.OauthLoginRequest;
import com.jdt17.oauth.service.data.request.RequestWrapperDTO;
import com.jdt17.oauth.service.data.response.RestApiPath;
import com.jdt17.oauth.service.data.response.RestApiResponse;
import com.jdt17.oauth.service.data.response.module.OauthLoginResponse;
import com.jdt17.oauth.service.service.module.LoginInterface;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import static com.jdt17.oauth.service.data.utility.OauthVariable.*;

/**
 * REST controller for user login authentication.
 * <p>
 * Exposes the {@code POST /api/v1/oauth/login} endpoint that accepts user credentials
 * (email + password) and returns an encrypted JWE token on success.
 * <p>
 * <b>Endpoint:</b> {@code POST /api/v1/oauth/login}<br>
 * <b>Base path:</b> {@link com.jdt17.oauth.service.data.response.RestApiPath#BASE_PATH} +
 *                  {@link com.jdt17.oauth.service.data.response.RestApiPath#OAUTH_BASE_PATH}
 * <p>
 * <b>Request flow:</b>
 * <pre>
 * Client POST JSON body (email + password)
 *        ↓
 * @Valid triggers Jakarta Bean Validation (email not blank, password not blank + min 4 chars)
 *        ↓ (if valid)
 * All inputs + headers wrapped into RequestWrapperDTO
 *        ↓
 * Delegated to LoginInterface.login() → LoginImplementation (business logic)
 *        ↓
 * RestApiResponse&lt;OauthLoginResponse&gt; returned to client
 * </pre>
 * <p>
 * <b>Validation:</b><br>
 * The {@code @Valid} annotation on {@code @RequestBody} triggers Jakarta Bean Validation
 * BEFORE the method body executes. If validation fails, a {@code MethodArgumentNotValidException}
 * is thrown and caught by {@link com.jdt17.oauth.service.controller.handler.RestControllerAdviceHandler}.
 * <p>
 * <b>Headers collected for tracking/logging:</b>
 * <ul>
 *   <li>{@code X-User-IP} — Client's IP address</li>
 *   <li>{@code X-Timezone} — Client's timezone</li>
 *   <li>{@code X-FCM-Token} — Firebase Cloud Messaging push notification token</li>
 *   <li>{@code X-Device-Id} — Device identifier</li>
 *   <li>{@code X-Device-Real} — Real device model info</li>
 *   <li>{@code X-Device-Platform} — Platform (Android/iOS/Web)</li>
 *   <li>{@code X-User-Agent} — Browser/app user agent string</li>
 *   <li>{@code X-Fingerprint} — Device fingerprint for fraud detection</li>
 * </ul>
 * <p>
 * All headers are optional ({@code required = false}) except the request body.
 * They are passed to the service layer via {@link com.jdt17.oauth.service.data.request.RequestWrapperDTO}
 * for logging, audit trails, and future security features (rate limiting, device binding).
 *
 * @see com.jdt17.oauth.service.service.module.LoginInterface
 * @see com.jdt17.oauth.service.service.module.LoginImplementation
 * @see com.jdt17.oauth.service.data.request.OauthLoginRequest
 * @see com.jdt17.oauth.service.data.request.RequestWrapperDTO
 */
@RestController
@RequiredArgsConstructor
@RequestMapping(RestApiPath.BASE_PATH + RestApiPath.OAUTH_BASE_PATH)
@Slf4j
public class LoginController {

    /** Service interface for login logic. Injected via constructor by Lombok's @RequiredArgsConstructor. */
    private final LoginInterface loginInterface;

    /**
     * Handles user login request.
     * <p>
     * This endpoint authenticates a user using their username and password.
     * It also supports additional headers for IP, timezone, user agent, and device fingerprint for logging and tracking.
     * </p>
     *
     * @param oauthLoginRequest The login request containing user credentials.
     * @param remoteIP The IP address of the client making the request.
     * @param remoteTimeZone The timezone of the client making the request.
     * @param userAgent The user agent of the client making the request.
     * @param deviceFingerprint The fingerprint of the client's device.
     * @return The OAuth login result wrapped in a RestApiResponse.
     * @throws CoreThrowHandler If there is an error during the login process.
     */
    @PostMapping(RestApiPath.OAUTH_LOGIN_PATH)
    public RestApiResponse<OauthLoginResponse> getUserLogin(
            @Valid @RequestBody OauthLoginRequest oauthLoginRequest,
            @RequestHeader(value = HEADER_NAME_USER_IP, required = false) String remoteIP,
            @RequestHeader(value = HEADER_NAME_USER_TIMEZONE, required = false) String remoteTimeZone,
            @RequestHeader(value = HEADER_NAME_FCM_TOKEN, required = false) String fcmToken,
            @RequestHeader(value = HEADER_NAME_DEVICE_ID, required = false) String deviceId,
            @RequestHeader(value = HEADER_NAME_DEVICE_REAL, required = false) String deviceReal,
            @RequestHeader(value = HEADER_NAME_DEVICE_PLATFORM, required = false) String devicePlatform,
            @RequestHeader(value = HEADER_NAME_USER_AGENT, required = false) String userAgent,
            @RequestHeader(value = HEADER_NAME_USER_FINGERPRINT, required = false) String deviceFingerprint
    ) throws CoreThrowHandler {
        RequestWrapperDTO<OauthLoginRequest> requestWrapperDTO = new RequestWrapperDTO<>(
                oauthLoginRequest,
                null,
                remoteIP,
                remoteTimeZone,
                userAgent,
                deviceFingerprint,
                fcmToken,
                deviceId,
                deviceReal,
                devicePlatform
        );

        return loginInterface.login(requestWrapperDTO);
    }
}

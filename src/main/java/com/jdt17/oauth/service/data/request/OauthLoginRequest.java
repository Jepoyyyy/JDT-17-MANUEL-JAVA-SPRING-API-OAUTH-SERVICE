package com.jdt17.oauth.service.data.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Request DTO for the login endpoint ({@code POST /api/v1/oauth/login}).
 * <p>
 * This class represents the JSON body sent by the client during login.
 * Jackson's {@link JsonProperty} maps JSON keys to Java fields, while Jakarta
 * Bean Validation annotations enforce input rules before the request reaches the service layer.
 * <p>
 * <b>Expected JSON input:</b>
 * <pre>{@code
 * {
 *   "email": "user@example.com",
 *   "password": "secret123"
 * }
 * }</pre>
 * <p>
 * <b>Validation rules:</b>
 * <ul>
 *   <li>{@code email} — Must not be blank. Message: {@code "Fill in your e-mail or cellphone number"}</li>
 *   <li>{@code password} — Must not be blank, minimum 4 characters. Message: {@code "Password is required"} / {@code "Minimum 4 characters in password"}</li>
 * </ul>
 * <p>
 * <b>Validation trigger:</b><br>
 * The {@code @Valid} annotation in {@link com.jdt17.oauth.service.controller.module.LoginController#getUserLogin}
 * triggers Jakarta Bean Validation. If validation fails, a {@code MethodArgumentNotValidException} is thrown
 * and caught by {@link com.jdt17.oauth.service.controller.handler.RestControllerAdviceHandler#handleValidationException}.
 * <p>
 * <b>Note:</b> The Java field names ({@code oauthLoginRequestEmail}, {@code oauthLoginRequestPassword})
 * differ from the JSON keys ({@code email}, {@code password}) because the {@code @JsonProperty}
 * annotation controls serialization/deserialization naming.
 *
 * @see com.jdt17.oauth.service.controller.module.LoginController
 * @see com.jdt17.oauth.service.service.module.LoginImplementation
 */
@Getter
@Setter
public class OauthLoginRequest {

    /**
     * The user's email address for authentication.
     * <p>
     * Mapped from JSON key {@code "email"}. Validated with {@link NotBlank} to ensure
     * it's not null, empty, or whitespace-only. This value is used to look up the user
     * in the {@code mt_users} table via {@code OauthRepository.getByUsersEmail()}.
     */
    @JsonProperty("email")
    @NotBlank(message = "Fill in your e-mail or cellphone number")
    private String oauthLoginRequestEmail;

    /**
     * The user's password for authentication.
     * <p>
     * Mapped from JSON key {@code "password"}. Validated with:
     * <ul>
     *   <li>{@link NotBlank} — Must not be null, empty, or whitespace-only</li>
     *   <li>{@link Size} — Minimum 4 characters required</li>
     * </ul>
     * This value is compared against the BCrypt hash stored in {@code mt_users.users_credentials}
     * during the login process.
     */
    @JsonProperty("password")
    @NotBlank(message = "Password is required")
    @Size(min = 4, message = "Minimum 4 characters in password")
    private String oauthLoginRequestPassword;
}

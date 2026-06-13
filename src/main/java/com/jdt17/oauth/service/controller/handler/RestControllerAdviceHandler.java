package com.jdt17.oauth.service.controller.handler;

import com.jdt17.oauth.service.components.runtime.exception.CoreThrowHandler;
import com.jdt17.oauth.service.data.response.RestApiError;
import com.jdt17.oauth.service.data.response.RestApiResponse;
import com.jdt17.oauth.service.data.response.ValidationErrorApiResponse;
import jakarta.servlet.ServletException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.io.Serializable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.springframework.http.HttpStatus.*;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Global exception handler for all REST controllers in the OAuth service.
 * <p>
 * Annotated with {@link RestControllerAdvice}, this class intercepts ALL exceptions thrown
 * by any {@code @RestController} and converts them into structured JSON error responses.
 * This ensures clients always receive a consistent {@link RestApiResponse} format regardless
 * of what error occurs.
 * <p>
 * <b>Exception handling priority (most specific to most general):</b>
 * <pre>
 * 1. MethodArgumentNotValidException  → 400 (validation errors from @Valid)
 * 2. WebExchangeBindException          → 400 (reactive validation errors)
 * 3. MissingServletRequestPartException→ 400 (missing multipart parts)
 * 4. ServerWebInputException           → 400 (bad input)
 * 5. CoreThrowHandler                  → Dynamic (custom business errors with i18n)
 * 6. NoHandlerFoundException           → 404 (endpoint not found)
 * 7. NoResourceFoundException          → 404 (static resource not found)
 * 8. ResponseStatusException           → Dynamic (Spring's built-in status exceptions)
 * 9. ServletException                  → 500 (generic servlet errors)
 * 10. RuntimeException                 → 500 (unexpected runtime errors)
 * 11. Throwable                        → 500 (absolute fallback with errorId correlation)
 * </pre>
 * <p>
 * <b>i18n support:</b><br>
 * Validation error messages are resolved via {@link MessageSource} + {@link LocaleContextHolder},
 * so error messages are translated based on the {@code Accept-Language} request header.
 * <p>
 * <b>Validation error response format (different from other errors):</b>
 * <pre>{@code
 * {
 *   "field": {
 *     "account": "Fill in your e-mail or cellphone number",
 *     "password": "Password is required"
 *   },
 *   "message": null,
 *   "code": "BAD_REQUEST"
 * }
 * }</pre>
 * <p>
 * <b>All other error response format:</b>
 * <pre>{@code
 * {
 *   "code": 400,
 *   "result": null,
 *   "message": "Account not found",
 *   "error": {}
 * }
 * }</pre>
 *
 * @see CoreThrowHandler
 * @see RestApiResponse
 * @see ValidationErrorApiResponse
 */
@RestControllerAdvice
@Slf4j
@RequiredArgsConstructor
public class RestControllerAdviceHandler {

    /** i18n message source for translating validation and error messages. */
    private final MessageSource messageSource;

    /**
     * Handles Jakarta Bean Validation errors triggered by {@code @Valid}.
     * <p>
     * When a {@code @RequestBody} annotated with {@code @Valid} fails validation
     * (e.g., {@code @NotBlank}, {@code @Size}), Spring throws this exception.
     * This handler extracts all field-level errors and returns them in a
     * {@link ValidationErrorApiResponse} with HTTP 400.
     *
     * @param ex The validation exception containing field errors
     * @return A 400 response with per-field error messages
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ValidationErrorApiResponse> handleValidationException(MethodArgumentNotValidException ex) {
        return ResponseEntity.status(BAD_REQUEST).body(buildLegacyValidationBody(ex.getBindingResult().getFieldErrors()));
    }

    /**
     * Handles WebFlux validation errors (reactive stack equivalent).
     * <p>
     * Same logic as {@link #handleValidationException} but for the reactive binding exception.
     * Kept for compatibility even though this project uses MVC.
     *
     * @param ex The web exchange bind exception
     * @return A 400 response with per-field error messages
     */
    @ExceptionHandler(WebExchangeBindException.class)
    public ResponseEntity<ValidationErrorApiResponse> handleWebExchangeBindException(WebExchangeBindException ex) {
        return ResponseEntity.status(BAD_REQUEST).body(buildLegacyValidationBody(ex.getFieldErrors()));
    }

    /**
     * Builds the validation error response body from a collection of field errors.
     * <p>
     * Iterates over all {@link FieldError} entries, normalizes the field names
     * (e.g., {@code oauthLoginRequestEmail} → {@code account}), resolves the i18n error
     * message, and merges them into a {@link ValidationErrorApiResponse}.
     * <p>
     * <b>Field name normalization:</b><br>
     * Java field names like {@code oauthLoginRequestEmail} are converted to client-friendly
     * names like {@code account} or {@code email} depending on which endpoint is being called.
     *
     * @param fieldErrors The collection of validation field errors
     * @return A {@link ValidationErrorApiResponse} with normalized field names and translated messages
     */
    private ValidationErrorApiResponse buildLegacyValidationBody(Iterable<FieldError> fieldErrors) {
        Map<String, String> field = new LinkedHashMap<>();
        for (FieldError fieldError : fieldErrors) {
            String apiKey = normalizeValidationField(fieldError);
            String text = resolveFieldErrorMessage(fieldError);
            field.merge(apiKey, text, (a, b) -> b);
        }
        return ValidationErrorApiResponse.builder()
                .field(field)
                .message(null)
                .code("BAD_REQUEST")
                .build();
    }

    /**
     * OAuth {@code /oauth/login} uses JSON {@code account} — errors expose {@code account}.
     * Admin login uses {@code account}/{@code email} — errors expose {@code email}.
     */
    /**
     * Normalizes Java field names to client-friendly API field names.
     * <p>
     * <b>Why this is needed:</b><br>
     * Java field names are verbose (e.g., {@code oauthLoginRequestEmail}) but the client
     * expects short names (e.g., {@code account} or {@code email}). This method maps between them
     * based on which request DTO and endpoint are involved.
     * <p>
     * <b>Mapping rules:</b>
     * <ul>
     *   <li>{@code oauthLoginRequestPassword} → {@code "password"}</li>
     *   <li>{@code oauthLoginRequestEmail} → {@code "account"} (for OAuth login) or {@code "email"} (for admin login)</li>
     *   <li>All other fields → returned as-is</li>
     * </ul>
     *
     * @param fieldError The field error containing the raw Java field name and object name
     * @return The normalized client-facing field name
     */
    private String normalizeValidationField(FieldError fieldError) {
        String raw = fieldError.getField();
        String objectName = fieldError.getObjectName();
        if (raw == null || raw.isBlank()) {
            return raw;
        }
        boolean oauthLoginBody = "oauthLoginRequest".equals(objectName)
                || ("request".equals(objectName) && isRequestUriSuffix("/oauth/login"));
        boolean adminLoginBody = "adminLoginRequest".equals(objectName)
                || ("request".equals(objectName) && isRequestUriSuffix("/admin/login"));

        if ("oauthLoginRequestPassword".equals(raw)) {
            return "password";
        }
        if ("oauthLoginRequestEmail".equals(raw) || "account".equals(raw)) {
            if (oauthLoginBody) {
                return "account";
            }
            if (adminLoginBody) {
                return "email";
            }
            return "email";
        }
        return raw;
    }

    /**
     * Checks if the current request URI ends with the given suffix.
     * <p>
     * Used by {@link #normalizeValidationField} to determine which endpoint
     * is being called (e.g., {@code /oauth/login} vs {@code /admin/login})
     * so field names can be normalized appropriately.
     *
     * @param suffix The URI suffix to check (e.g., {@code "/oauth/login"})
     * @return {@code true} if the current request URI ends with the suffix
     */
    private static boolean isRequestUriSuffix(String suffix) {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes servletAttrs)) {
            return false;
        }
        String uri = servletAttrs.getRequest().getRequestURI();
        return uri != null && uri.endsWith(suffix);
    }

    /**
     * Resolves the error message for a field error using i18n.
     * <p>
     * Tries to get a translated message from {@link MessageSource} based on the current locale.
     * If no translation is found, falls back to the field error's default message
     * (the one specified in the {@code @NotBlank(message = "...")} annotation).
     *
     * @param fieldError The field error containing the message code and default message
     * @return The resolved (translated) error message, or the default message if no translation exists
     */
    private String resolveFieldErrorMessage(FieldError fieldError) {
        try {
            return messageSource.getMessage(fieldError, LocaleContextHolder.getLocale());
        } catch (NoSuchMessageException e) {
            return fieldError.getDefaultMessage() != null ? fieldError.getDefaultMessage() : "";
        }
    }

    /**
     * Handles missing multipart request parts (e.g., file upload field not provided).
     *
     * @param ex The exception indicating which request part is missing
     * @return A 400 response with the missing field name in the error map
     */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<RestApiResponse<Void>> handleMissingServletRequestPartException(MissingServletRequestPartException ex) {
        Map<String, Serializable> errors = new HashMap<>();

        // put the missing field name and a custom message
        errors.put(ex.getRequestPartName(), "Field is required but not present in the request");

        RestApiResponse<Void> apiResponse = new RestApiResponse<>();
        apiResponse.setRestApiResponseHttpCode(HttpStatus.BAD_REQUEST.value());
        apiResponse.setRestApiResponseError(errors);
        apiResponse.setRestApiResponseMessage(BAD_REQUEST.getReasonPhrase());

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(apiResponse);
    }

    /**
     * Handles invalid web input errors (malformed request body, type mismatches).
     *
     * @param ex The server web input exception
     * @return A 400 response with the error message
     */
    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<RestApiResponse<Void>> handleServerWebInputException(ServerWebInputException ex) {
        RestApiResponse<Void> apiResponse = new RestApiResponse<>();
        apiResponse.setRestApiResponseHttpCode(BAD_REQUEST.value());
        apiResponse.setRestApiResponseMessage(ex.getMessage());

        return ResponseEntity.status(BAD_REQUEST).body(apiResponse);
    }

    /**
     * Handles requests to non-existent endpoints (404 for unmapped URLs).
     *
     * @param ex The no-handler-found exception
     * @return A 404 response with the error message
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<RestApiResponse<Void>> handleNoHandlerFoundException(NoHandlerFoundException ex) {
        RestApiResponse<Void> apiResponse = new RestApiResponse<>();
        apiResponse.setRestApiResponseHttpCode(ex.getStatusCode().value());
        apiResponse.setRestApiResponseMessage(ex.getMessage());

        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(apiResponse);
    }

    /**
     * Handles Spring's built-in response status exceptions (e.g., 403 Forbidden from security).
     *
     * @param ex The response status exception containing the HTTP status code
     * @return A response with the exception's status code and message
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<RestApiResponse<Void>> handleResponseStatusException(ResponseStatusException ex) {
        RestApiResponse<Void> apiResponse = new RestApiResponse<>();
        apiResponse.setRestApiResponseHttpCode(ex.getStatusCode().value());
        apiResponse.setRestApiResponseMessage(ex.getMessage());

        return ResponseEntity.status(ex.getStatusCode()).body(apiResponse);
    }

    /**
     * Handles generic servlet exceptions (e.g., request parsing failures).
     *
     * @param ex The servlet exception
     * @return A 500 response with the error message
     */
    @ExceptionHandler(ServletException.class)
    public ResponseEntity<RestApiResponse<Void>> handleServletException(ServletException ex) {
        RestApiResponse<Void> apiResponse = new RestApiResponse<>();
        apiResponse.setRestApiResponseHttpCode(INTERNAL_SERVER_ERROR.value());
        apiResponse.setRestApiResponseMessage(ex.getMessage());

        return ResponseEntity.status(INTERNAL_SERVER_ERROR).body(apiResponse);
    }

    /**
     * Handles missing static resources (e.g., requesting a non-existent file or path).
     *
     * @param ex The no-resource-found exception
     * @return A 404 response with the error message
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<RestApiResponse<Void>> handleNoResourceFoundException(ServletException ex) {
        RestApiResponse<Void> apiResponse = new RestApiResponse<>();
        apiResponse.setRestApiResponseHttpCode(NOT_FOUND.value());
        apiResponse.setRestApiResponseMessage(ex.getMessage());

        return ResponseEntity.status(NOT_FOUND).body(apiResponse);
    }

    /**
     * Handles the custom {@link CoreThrowHandler} exception thrown by service-layer business logic.
     * <p>
     * <b>This is the most important handler for business errors.</b> It maps the exception's
     * HTTP code, i18n message, and error details directly into the response.
     * <p>
     * <b>Triggered by:</b>
     * <ul>
     *   <li>Login: Account not found → {@code throw new CoreThrowHandler(RestApiError.ACCOUNT_NOT_FOUND, messageSource)}</li>
     *   <li>Register: Email already exists → {@code throw new CoreThrowHandler(RestApiError.EMAIL_ALREADY_EXISTS, messageSource)}</li>
     *   <li>JWT: Token generation/decryption failure → {@code throw new CoreThrowHandler(RestApiError.INTERNAL_SERVER_ERROR, ...)}</li>
     * </ul>
     *
     * @param ex The custom exception containing HTTP code, translated message, and error map
     * @return A response with the exception's HTTP status and all error details
     */
    @ExceptionHandler(CoreThrowHandler.class)
    public ResponseEntity<RestApiResponse<Void>> handleCoreThrowHandler(CoreThrowHandler ex) {
        RestApiResponse<Void> apiResponse = new RestApiResponse<>();
        apiResponse.setRestApiResponseHttpCode(ex.getCode());
        apiResponse.setRestApiResponseError(ex.getError());
        apiResponse.setRestApiResponseMessage(ex.getMessage());

        return ResponseEntity.status(ex.getCode()).body(apiResponse);
    }


    /**
     * Handles all uncaught RuntimeExceptions.
     * <p>
     * Delegates to {@link #handleAnyThrowable} for generic 500 error handling.
     *
     * @param ex The runtime exception
     * @return A 500 response with errorId correlation
     */
    /** (Optional) narrower catch for RuntimeException if you want */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<RestApiResponse<Void>> handleRuntime(RuntimeException ex) {
        return handleAnyThrowable(ex);
    }


    /**
     * Absolute fallback handler for ANY uncaught exception.
     * <p>
     * <b>This is the last safety net.</b> It:
     * <ol>
     *   <li>Generates a unique errorId (UUID) for log-to-response correlation</li>
     *   <li>Logs the full stack trace with the errorId</li>
     *   <li>Returns a generic i18n "internal server error" message</li>
     *   <li>Includes the errorId in the response so clients can report it for debugging</li>
     * </ol>
     * <p>
     * <b>Why errorId?</b><br>
     * In production, you never expose stack traces to clients. The errorId lets you
     * search your logs for {@code [errorId] Unhandled exception} to find the exact
     * stack trace when a user reports the issue.
     *
     * @param ex The uncaught exception
     * @return A 500 response with errorId and generic error message
     */
    /** Fallback: anything not matched above -> 500 */
    @ExceptionHandler(Throwable.class)
    public ResponseEntity<RestApiResponse<Void>> handleAnyThrowable(Throwable ex) {
        // generate an errorId so you can correlate logs <-> response
        String errorId = java.util.UUID.randomUUID().toString();
        log.error("[{}] Unhandled exception", errorId, ex);

        RestApiResponse<Void> api = new RestApiResponse<>();
        api.setRestApiResponseHttpCode(HttpStatus.INTERNAL_SERVER_ERROR.value());

        String message = new CoreThrowHandler(RestApiError.INTERNAL_SERVER_ERROR, null, messageSource).getMessage();

        api.setRestApiResponseMessage(message);
        // optional: include safe diagnostics for a client
        Map<String, Serializable> err = new HashMap<>();
        err.put("errorId", errorId);
        err.put("reason", "Unexpected error");
        api.setRestApiResponseError(err);

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(api);
    }

}

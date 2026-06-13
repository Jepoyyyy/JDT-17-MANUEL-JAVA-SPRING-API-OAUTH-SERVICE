package com.jdt17.oauth.service.components.runtime.exception;

import com.jdt17.oauth.service.data.response.RestApiError;
import lombok.Getter;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Custom runtime exception for all business-logic errors in the OAuth service.
 * <p>
 * This is the <b>single exception type</b> thrown throughout the application for any
 * expected error (account not found, email already exists, unauthorized, etc.). It carries:
 * <ul>
 *   <li>{@code code} — The HTTP status code (e.g., 400, 401, 500)</li>
 *   <li>{@code message} — An i18n-aware translated error message</li>
 *   <li>{@code error} — An optional map of additional error details</li>
 * </ul>
 * <p>
 * <b>How it flows:</b>
 * <pre>
 * Service throws CoreThrowHandler
 *        ↓
 * RestControllerAdviceHandler.handleCoreThrowHandler() catches it
 *        ↓
 * Maps code + message + error into RestApiResponse&lt;Void&gt;
 *        ↓
 * Returns ResponseEntity with appropriate HTTP status
 * </pre>
 * <p>
 * <b>i18n support:</b><br>
 * The constructors use {@link MessageSource#getMessage(String, Object[], String, Locale)}
 * to resolve translated messages from {@code messages_en.properties} or {@code messages_id.properties}
 * based on the current {@link LocaleContextHolder} locale (set by {@code HeaderLocaleResolver}
 * from the {@code Accept-Language} request header).
 * <p>
 * <b>Usage examples:</b>
 * <pre>{@code
 * // Simple — error enum + i18n message (most common)
 * throw new CoreThrowHandler(RestApiError.ACCOUNT_NOT_FOUND, messageSource);
 *
 * // With extra error details appended to the message
 * throw new CoreThrowHandler(RestApiError.INTERNAL_SERVER_ERROR, null, "DB connection timeout", messageSource);
 *
 * // With custom error map (for additional diagnostic data)
 * Map<String, Serializable> errorMap = new HashMap<>();
 * errorMap.put("field", "email");
 * throw new CoreThrowHandler(RestApiError.EMAIL_ALREADY_EXISTS, errorMap, messageSource);
 * }</pre>
 *
 * @see com.jdt17.oauth.service.data.response.RestApiError
 * @see com.jdt17.oauth.service.controller.handler.RestControllerAdviceHandler#handleCoreThrowHandler
 */
@Getter
public class CoreThrowHandler extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * The i18n-resolved error message.
     * <p>
     * Resolved from {@code messages_en.properties} or {@code messages_id.properties}
     * based on the {@code Accept-Language} header. If the message key is not found,
     * falls back to the raw key string from {@link RestApiError#getMessage()}.
     */
    private final String message;

    /**
     * The HTTP status code for this error (e.g., 400, 401, 500).
     * <p>
     * Typically comes from {@link RestApiError#getCode()}. Used by the exception handler
     * to set the HTTP response status via {@code ResponseEntity.status(ex.getCode())}.
     */
    private final Integer code;

    /**
     * Optional map of additional error details.
     * <p>
     * Can contain diagnostic data, field names, or any extra information about the error.
     * Serialized into the {@code "error"} field of the JSON response. May be empty
     * ({@link Collections#emptyMap()}) if no extra details are needed.
     */
    private final Map<String, Serializable> error;

    /**
     * Raw constructor — creates an exception with explicit values (no i18n resolution).
     * <p>
     * Use this when you already have the final message string and don't need
     * {@link MessageSource} translation.
     *
     * @param status  HTTP status code
     * @param message The error message
     * @param error   Additional error details map (can be empty)
     */
    public CoreThrowHandler(Integer status,
                            String message,
                            Map<String, Serializable> error
    ) {
        super(message);
        this.code = status;
        this.message = message;
        this.error = error;
    }

    /**
     * Reactive factory method for WebFlux-based error creation (legacy/unused).
     * <p>
     * Creates a {@link Mono} that emits a {@link CoreThrowHandler} after resolving
     * the error message via {@link RestApiError#getRestApiError(MessageSource, ServerWebExchange)}.
     * This method is kept for compatibility but is not actively used in the current MVC-based flow.
     *
     * @param serverWebExchange The current reactive web exchange (provides request headers for locale)
     * @param restApiError      The error enum entry containing code and message key
     * @param messageSource     The i18n message source for translation
     * @return A {@link Mono} emitting the constructed {@link CoreThrowHandler}
     */
    public static Mono<CoreThrowHandler> create(
            ServerWebExchange serverWebExchange,
            RestApiError restApiError,
            MessageSource messageSource
    ) {
        Map<String, Serializable> error = new HashMap<>();

        return restApiError.getRestApiError(messageSource, serverWebExchange)
                .map(restApiErrorDTO -> new CoreThrowHandler(
                        restApiErrorDTO.getCode(),
                        restApiErrorDTO.getMessage(),
                        error
                ));
    }


    /**
     * Creates an exception with an i18n-resolved message and custom error map.
     * <p>
     * Resolves the message key from {@link RestApiError#getMessage()} using the current
     * locale from {@link LocaleContextHolder}. Falls back to the raw key if not found.
     *
     * @param restApiError  The error enum entry (provides HTTP code + i18n message key)
     * @param error         Additional error details map
     * @param messageSource The i18n message source for translation
     */
    public CoreThrowHandler(RestApiError restApiError,
                            Map<String, Serializable> error,
                            MessageSource messageSource
    ) {
        super();
        this.code = restApiError.getCode();
        this.error = error;

        Locale locale = LocaleContextHolder.getLocale();

        this.message = messageSource.getMessage(
                restApiError.getMessage(),
                null,
                restApiError.getMessage(),
                locale
        );
    }

    /**
     * Creates an exception with an i18n-resolved message + extra error text appended.
     * <p>
     * The final message becomes: {@code "<translated_message> <extraErrorMessage>"}
     * <p>
     * <b>Example:</b>
     * <pre>{@code
     * throw new CoreThrowHandler(RestApiError.INTERNAL_SERVER_ERROR, null, "DB timeout", messageSource);
     * // Result: "System is under maintenance, please try again later DB timeout"
     * }</pre>
     *
     * @param restApiError    The error enum entry
     * @param error           Additional error details map
     * @param extraErrorMessage Extra text appended to the translated message
     * @param messageSource   The i18n message source for translation
     */
    public CoreThrowHandler(
            RestApiError restApiError,
            Map<String, Serializable> error,
            String extraErrorMessage,
            MessageSource messageSource
    ) {
        super();

        this.code = restApiError.getCode();
        this.error = error;

        Locale locale = LocaleContextHolder.getLocale();


        this.message = messageSource.getMessage(
                restApiError.getMessage(),
                null,
                restApiError.getMessage(),
                locale
        ) + " " + extraErrorMessage;
    }

    /**
     * Creates a simple exception with an i18n-resolved message and empty error map.
     * <p>
     * <b>This is the most commonly used constructor.</b> It's the one called in login
     * and register when a business rule is violated:
     * <pre>{@code
     * throw new CoreThrowHandler(RestApiError.ACCOUNT_NOT_FOUND, messageSource);
     * throw new CoreThrowHandler(RestApiError.EMAIL_ALREADY_EXISTS, messageSource);
     * }</pre>
     * The locale is automatically resolved from the {@code Accept-Language} header
     * via {@link LocaleContextHolder}, so the same code returns English or Indonesian
     * messages depending on the client's request.
     *
     * @param restApiError  The error enum entry (provides HTTP code + i18n message key)
     * @param messageSource The i18n message source for translation
     */
    public CoreThrowHandler(RestApiError restApiError, MessageSource messageSource) {
        super();
        this.code = restApiError.getCode();
        this.error = Collections.emptyMap();
        Locale locale = LocaleContextHolder.getLocale();
        // Fetch the translated message using the message key from the enum
        this.message = messageSource.getMessage(restApiError.getMessage(), null, restApiError.getMessage(), locale);
    }

}

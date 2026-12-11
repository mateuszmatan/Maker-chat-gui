package com.bbh.itss.makerchat.service.exception;

import static com.bbh.itss.makerchat.utils.ErrorMessages.abbreviate;
import static com.bbh.itss.makerchat.utils.ErrorMessages.rootMessage;

/**
 * Thrown when the SQL-generation step (AI Lab / LLM call) fails.
 * <p>
 * Carries a user-friendly message (shown in the chat UI) and a technical message
 * (used for logs / Splunk), so the caller can tell the user WHY the answer could not be produced.
 */
public class AiLabException extends RuntimeException {

    public enum Reason {
        UNAUTHORIZED,
        RATE_LIMITED,
        CLIENT_ERROR,
        UNAVAILABLE,
        TIMEOUT,
        SERVER_ERROR,
        CONNECTION,
        INVALID_RESPONSE,
        EMPTY_SQL,
        UNEXPECTED
    }

    private final Reason reason;
    private final Integer httpStatus;
    private final String userMessage;

    public AiLabException(Reason reason, Integer httpStatus, String userMessage,
                          String technicalMessage, Throwable cause) {
        super(technicalMessage, cause);
        this.reason = reason;
        this.httpStatus = httpStatus;
        this.userMessage = userMessage;
    }

    public Reason getReason() {
        return reason;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    /** Text that is safe to show in the chat UI. */
    public String getUserMessage() {
        return userMessage;
    }

    public static AiLabException fromHttpStatus(int status, String body) {
        String technical = "AI service returned HTTP " + status
                + (body == null || body.isBlank() ? "" : ": " + abbreviate(body, 500));

        if (status == 401 || status == 403) {
            return new AiLabException(Reason.UNAUTHORIZED, status,
                    "The AI service rejected our credentials (HTTP " + status + "). Please contact support.",
                    technical, null);
        }
        if (status == 408 || status == 504) {
            return new AiLabException(Reason.TIMEOUT, status,
                    "The AI service did not answer in time (HTTP " + status + "). Please try again.",
                    technical, null);
        }
        if (status == 429) {
            return new AiLabException(Reason.RATE_LIMITED, status,
                    "The AI service is receiving too many requests (HTTP 429). Please try again in a moment.",
                    technical, null);
        }
        if (status == 503) {
            return new AiLabException(Reason.UNAVAILABLE, status,
                    "The AI service is temporarily unavailable (HTTP 503). Please try again in a few minutes.",
                    technical, null);
        }
        if (status >= 500) {
            return new AiLabException(Reason.SERVER_ERROR, status,
                    "The AI service reported an internal error (HTTP " + status + ").",
                    technical, null);
        }
        return new AiLabException(Reason.CLIENT_ERROR, status,
                "The AI service rejected the request (HTTP " + status + ").",
                technical, null);
    }

    public static AiLabException timeout(Throwable cause) {
        return new AiLabException(Reason.TIMEOUT, null,
                "The AI service did not answer in time. Please try again.",
                "AI service call timed out: " + rootMessage(cause), cause);
    }

    public static AiLabException connection(Throwable cause) {
        String root = rootMessage(cause);
        return new AiLabException(Reason.CONNECTION, null,
                "The AI service could not be reached (" + root + "). Please try again later.",
                "AI service connection failure: " + root, cause);
    }

    public static AiLabException invalidResponse(String detail, Throwable cause) {
        return new AiLabException(Reason.INVALID_RESPONSE, null,
                "The AI service returned a response that could not be understood (" + detail + ").",
                "Invalid AI service response: " + detail, cause);
    }

    public static AiLabException emptySql() {
        return new AiLabException(Reason.EMPTY_SQL, null,
                "The AI service returned an empty SQL statement.",
                "AI service returned an empty 'result.sql'", null);
    }

    public static AiLabException unexpected(Throwable cause) {
        String root = rootMessage(cause);
        return new AiLabException(Reason.UNEXPECTED, null,
                "Unexpected error while calling the AI service (" + root + ").",
                "Unexpected error calling AI service: " + root, cause);
    }
}

package com.bbh.itss.makerchat.utils;

/**
 * Small helpers to turn exceptions / raw payloads into short, single-line text
 * that is safe to log and to show to the user.
 */
public final class ErrorMessages {

    private static final int DEFAULT_MAX_LENGTH = 300;

    private ErrorMessages() {
    }

    /** Message of the deepest cause (or its class name when it has no message). */
    public static String rootMessage(Throwable t) {
        if (t == null) {
            return "unknown error";
        }
        Throwable root = t;
        int depth = 0;
        while (root.getCause() != null && root.getCause() != root && depth++ < 20) {
            root = root.getCause();
        }
        String msg = root.getMessage();
        return (msg == null || msg.isBlank())
                ? root.getClass().getSimpleName()
                : abbreviate(msg);
    }

    /** Collapses whitespace/newlines and cuts the text to {@link #DEFAULT_MAX_LENGTH} characters. */
    public static String abbreviate(String text) {
        return abbreviate(text, DEFAULT_MAX_LENGTH);
    }

    public static String abbreviate(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        String flat = text.replaceAll("\\s+", " ").trim();
        return flat.length() > maxLength ? flat.substring(0, maxLength) + "..." : flat;
    }
}

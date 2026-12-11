package com.bbh.itss.makerchat.utils;

public final class ErrorMessages {

    private static final int DEFAULT_MAX_LENGTH = 300;

    private ErrorMessages() {
    }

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

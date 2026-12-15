package com.bbh.itss.makerchat.utils;

import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;

public final class ErrorMessages {

    private static final int DEFAULT_MAX_LENGTH = 300;
    private static final int MAX_CAUSE_DEPTH = 20;
    private static final String UNKNOWN_HOST = "Unknown host";
    private static final List<String> CONNECTION_FAILURES =
            List.of("Connection refused", "Connection timed out", "Connection reset", "Connection prematurely closed");

    private ErrorMessages() {
    }

    public static String rootMessage(Throwable t) {
        if (t == null) {
            return "unknown error";
        }
        Throwable root = t;
        int depth = 0;
        while (root.getCause() != null && root.getCause() != root && depth++ < MAX_CAUSE_DEPTH) {
            root = root.getCause();
        }
        String msg = root.getMessage();
        return (msg == null || msg.isBlank())
                ? root.getClass().getSimpleName()
                : abbreviate(msg);
    }

    public static String connectionFailure(Throwable t) {
        if (Stream.iterate(t, Objects::nonNull, Throwable::getCause).limit(MAX_CAUSE_DEPTH).anyMatch(UnknownHostException.class::isInstance)) {
            return UNKNOWN_HOST;
        }
        String root = rootMessage(t);
        String comparable = root.toLowerCase(Locale.ROOT);
        return CONNECTION_FAILURES.stream().filter(known -> comparable.contains(known.toLowerCase(Locale.ROOT))).findFirst().orElse(root);
    }

    public static String notResponding(String service, String reason) {
        return service + " is not responding" + (reason == null || reason.isBlank() ? "" : " (" + reason + ")") + ".";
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

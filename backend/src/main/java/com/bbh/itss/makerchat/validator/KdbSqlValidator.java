package com.bbh.itss.makerchat.validator;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Cheap pre-flight checks on LLM generated SQL before it is sent to KDB.
 * Returns a human readable reason when the SQL is not worth executing.
 */
public final class KdbSqlValidator {

    private static final Pattern STARTS_WITH_SELECT =
            Pattern.compile("^\\s*SELECT\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern UNRESOLVED_PLACEHOLDER =
            Pattern.compile("\\{\\{|}}|CURRENT_YEAR|LAST_YEAR|START_DATE|END_DATE");

    private static final Pattern UNSUPPORTED_DATE_FUNCTIONS =
            Pattern.compile("\\b(DATEDIFF|DATE_DIFF|TIMESTAMPDIFF|AGE)\\s*\\(", Pattern.CASE_INSENSITIVE);

    private static final Pattern FETCH_FIRST =
            Pattern.compile("\\bFETCH\\s+FIRST\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern MUTATION =
            Pattern.compile("\\b(INSERT|UPDATE|DELETE|DROP|ALTER|MERGE|TRUNCATE|CREATE)\\b",
                    Pattern.CASE_INSENSITIVE);

    private KdbSqlValidator() {
    }

    public static Optional<String> validate(String sql) {
        if (sql == null || sql.isBlank()) {
            return Optional.of("The generated SQL is empty.");
        }
        if (!STARTS_WITH_SELECT.matcher(sql).find()) {
            return Optional.of("The generated SQL is not a SELECT statement.");
        }
        if (MUTATION.matcher(sql).find()) {
            return Optional.of("The generated SQL contains a data-modifying keyword.");
        }
        if (UNRESOLVED_PLACEHOLDER.matcher(sql).find()) {
            return Optional.of("The generated SQL contains unresolved template placeholders.");
        }
        if (UNSUPPORTED_DATE_FUNCTIONS.matcher(sql).find()) {
            return Optional.of("The generated SQL uses date functions not supported by KDB.");
        }
        if (FETCH_FIRST.matcher(sql).find()) {
            return Optional.of("The generated SQL uses FETCH FIRST; LIMIT is required for KDB.");
        }
        return Optional.empty();
    }
}

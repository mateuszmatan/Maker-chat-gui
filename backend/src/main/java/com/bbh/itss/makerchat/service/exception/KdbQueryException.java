package com.bbh.itss.makerchat.service.exception;

import lombok.Getter;

/**
 * Thrown when the KDB microservice answers with a non-2xx status (typically 500).
 * Carries the SQL that was sent plus whatever the KDB service reported, so the
 * caller can still show the generated SQL to the user.
 */
@Getter
public class KdbQueryException extends RuntimeException {

    private final String sql;
    private final String kdbSql;
    private final String kdbError;
    private final Integer httpStatus;

    public KdbQueryException(String sql, String kdbSql, String kdbError, Integer httpStatus) {
        super(kdbError != null ? kdbError : "KDB service returned an error");
        this.sql = sql;
        this.kdbSql = kdbSql;
        this.kdbError = kdbError;
        this.httpStatus = httpStatus;
    }
}

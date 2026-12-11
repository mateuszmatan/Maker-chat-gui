package com.bbh.itss.makerchat.service.exception;

public class NoConfigFoundException extends RuntimeException {

    public NoConfigFoundException() {
        super("No config found at database!");
    }
}

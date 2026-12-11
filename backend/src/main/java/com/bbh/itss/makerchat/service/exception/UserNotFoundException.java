package com.bbh.itss.makerchat.service.exception;

public class UserNotFoundException extends RuntimeException {

    public UserNotFoundException() {
        super("No user found !");
    }
}

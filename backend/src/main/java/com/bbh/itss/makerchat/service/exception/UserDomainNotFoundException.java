package com.bbh.itss.makerchat.service.exception;

public class UserDomainNotFoundException extends RuntimeException {

    public UserDomainNotFoundException() {
        super("No user domain found !");
    }
}

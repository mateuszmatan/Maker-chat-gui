package com.bbh.itss.makerchat.service.exception;

public class NoOntologyFilesFoundException extends RuntimeException {

    public NoOntologyFilesFoundException() {
        super("No ontology files found at database!");
    }
}

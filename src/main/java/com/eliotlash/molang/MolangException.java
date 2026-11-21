package com.eliotlash.molang;

/** Minimal stand-in for the Molang library's exception class. */
public class MolangException extends Exception {

    public MolangException(String message) {
        super(message);
    }

    public MolangException(String message, Throwable cause) {
        super(message, cause);
    }
}

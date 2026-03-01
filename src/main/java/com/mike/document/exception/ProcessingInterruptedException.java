package com.mike.document.exception;

public class ProcessingInterruptedException extends RuntimeException {
    public ProcessingInterruptedException(String message, Throwable cause) {
        super(message, cause);
    }
}
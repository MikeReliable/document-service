package com.mike.document.exception;

public class ConcurrentModificationException extends RuntimeException {
    public ConcurrentModificationException(Long id) {
        super("Document was concurrently modified: " + id);
    }
}
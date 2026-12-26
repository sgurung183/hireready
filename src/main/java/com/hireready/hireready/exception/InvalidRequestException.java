package com.hireready.hireready.exception;

// The request is well formed but we can't use what is in it, such as a PDF with no text.
public class InvalidRequestException extends RuntimeException {
    public InvalidRequestException(String message){
        super(message);
    }
}

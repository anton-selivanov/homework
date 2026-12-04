package com.homework.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception thrown when authentication fails due to invalid username or password.
 */
public class InvalidCredentialsException extends BusinessException {

	public InvalidCredentialsException(String message) {
		super(message, HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
	}

}

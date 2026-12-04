package com.homework.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception thrown when a request is malformed or semantically invalid for the current
 * state (e.g. an occasion ending before it starts). Maps to 400.
 */
public class BadRequestException extends BusinessException {

	public BadRequestException(String message) {
		super(message, HttpStatus.BAD_REQUEST, "BAD_REQUEST");
	}

}

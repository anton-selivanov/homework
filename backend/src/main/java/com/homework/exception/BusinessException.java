package com.homework.exception;

import org.springframework.http.HttpStatus;

/**
 * Base class for all domain-specific business exceptions. Allows the
 * GlobalExceptionHandler to handle a unified hierarchy.
 */
public abstract class BusinessException extends RuntimeException {

	private final HttpStatus status;

	private final String errorCode;

	protected BusinessException(String message, HttpStatus status, String errorCode) {
		this(message, status, errorCode, null);
	}

	protected BusinessException(String message, HttpStatus status, String errorCode, Throwable cause) {
		super(message, cause);
		this.status = status;
		this.errorCode = errorCode;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getErrorCode() {
		return errorCode;
	}

}

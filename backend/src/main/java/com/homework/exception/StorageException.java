package com.homework.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception thrown when media cannot be written to (or read from) storage. Maps to 500 —
 * a server-side I/O failure, not a client input error. Carries the underlying
 * {@link java.io.IOException} as the cause so the global handler can log the root
 * failure.
 */
public class StorageException extends BusinessException {

	public StorageException(String message) {
		super(message, HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR");
	}

	public StorageException(String message, Throwable cause) {
		super(message, HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", cause);
	}

}

package com.homework.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception thrown when a requested resource (post, subject, occasion, media, user) does
 * not exist or is not reachable through the given path. Maps to 404.
 */
public class ResourceNotFoundException extends BusinessException {

	public ResourceNotFoundException(String message) {
		super(message, HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
	}

}

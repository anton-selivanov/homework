package com.homework.exception;

import org.springframework.http.HttpStatus;

/**
 * Exception thrown when an account is not active.
 */
public class AccountDisabledException extends BusinessException {

	public AccountDisabledException(String message) {
		super(message, HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED");
	}

}

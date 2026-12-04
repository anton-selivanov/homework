package com.homework.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.error.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * The single owner of the API error contract.
 *
 * <p>
 * Two code paths emit error responses: the {@link GlobalExceptionHandler} (exceptions
 * raised by controller or service code) and the security filter chain (401/403 raised
 * before dispatch reaches a controller). Both build and write the standard
 * {@link ErrorResponse} JSON body through this class, so the two paths cannot drift
 * apart.
 */
@Component
public class ApiErrorWriter {

	private final ObjectMapper objectMapper;

	public ApiErrorWriter(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	/**
	 * Builds the standard error response, for use in {@code @ExceptionHandler} methods.
	 */
	public ResponseEntity<ErrorResponse> response(HttpStatus status, String errorCode, String message) {
		return new ResponseEntity<>(new ErrorResponse(status.value(), errorCode, message), status);
	}

	/**
	 * Writes the standard error JSON directly to the servlet response (filter-chain
	 * path).
	 */
	public void write(HttpServletResponse response, HttpStatus status, String errorCode, String message)
			throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.getWriter()
			.write(objectMapper.writeValueAsString(new ErrorResponse(status.value(), errorCode, message)));
	}

}

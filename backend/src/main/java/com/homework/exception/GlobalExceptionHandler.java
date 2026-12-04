package com.homework.exception;

import com.homework.dto.error.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * Global exception handler that maps API exceptions to a standardized
 * {@link ErrorResponse} payload with the appropriate HTTP status code. The payload shape
 * and the HTTP status mapping are the only concerns here; building/writing the payload
 * itself is delegated to {@link ApiErrorWriter}, which is shared with the security filter
 * chain.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private final ApiErrorWriter apiErrorWriter;

	public GlobalExceptionHandler(ApiErrorWriter apiErrorWriter) {
		this.apiErrorWriter = apiErrorWriter;
	}

	/**
	 * Handles all custom business exceptions, taking the HTTP status from the exception
	 * itself. 5xx business errors (e.g. {@code StorageException}) are logged with their
	 * root cause; 4xx client errors are not.
	 */
	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ErrorResponse> handleBusinessException(BusinessException ex) {
		if (ex.getStatus().is5xxServerError()) {
			log.error("Server error [{}]: {}", ex.getErrorCode(), ex.getMessage(), ex);
		}
		return apiErrorWriter.response(ex.getStatus(), ex.getErrorCode(), ex.getMessage());
	}

	/**
	 * Maps Jakarta validation failures (@Valid request bodies) to a 400 with the first
	 * field error.
	 */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException ex) {
		String message = ex.getBindingResult()
			.getFieldErrors()
			.stream()
			.findFirst()
			.map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
			.orElse("Invalid request body");
		return apiErrorWriter.response(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
	}

	/** Maps malformed JSON request bodies to a 400 response. */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ErrorResponse> handleUnreadableMessage(HttpMessageNotReadableException ex) {
		return apiErrorWriter.response(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Malformed request body");
	}

	/** Maps a missing required request parameter to a 400 response. */
	@ExceptionHandler(MissingServletRequestParameterException.class)
	public ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException ex) {
		return apiErrorWriter.response(HttpStatus.BAD_REQUEST, "BAD_REQUEST",
				"Missing required parameter: " + ex.getParameterName());
	}

	/**
	 * Maps an unconvertible request value (e.g. {@code /api/post/abc}) to a 400 response.
	 */
	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
		return apiErrorWriter.response(HttpStatus.BAD_REQUEST, "BAD_REQUEST",
				"Invalid value for parameter '" + ex.getName() + "'");
	}

	/** Maps an unsupported HTTP method to a 405 response. */
	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
		return apiErrorWriter.response(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
				"HTTP method " + ex.getMethod() + " is not supported");
	}

	/** Maps an unsupported Content-Type to a 415 response. */
	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<ErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
		return apiErrorWriter.response(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
				"Unsupported media type: " + ex.getContentType());
	}

	/** Maps an upload that exceeds the configured max size to a 413 response. */
	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
		return apiErrorWriter.response(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE",
				"Uploaded file exceeds the maximum allowed size");
	}

	/** Maps Spring Security authorization failures (@PreAuthorize) to a 403 response. */
	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
		return apiErrorWriter.response(HttpStatus.FORBIDDEN, "FORBIDDEN",
				"You do not have permission to perform this action.");
	}

	/**
	 * Catch-all for any unexpected system exception; the payload never leaks internals.
	 */
	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleGeneralException(Exception ex) {
		log.error("Unhandled exception", ex);
		return apiErrorWriter.response(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR",
				"An unexpected error occurred.");
	}

}

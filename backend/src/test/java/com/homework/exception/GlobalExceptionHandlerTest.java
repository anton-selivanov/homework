package com.homework.exception;

import com.homework.dto.error.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that API exceptions map to the correct HTTP status codes instead of leaking to
 * the generic 500 handler.
 */
class GlobalExceptionHandlerTest {

	private final GlobalExceptionHandler handler = new GlobalExceptionHandler(new ApiErrorWriter(new ObjectMapper()));

	static class Sample {

		public void dummy() {
		}

	}

	@Test
	void businessExceptionKeepsStatusAndCode() {
		ResponseEntity<ErrorResponse> res = handler
			.handleBusinessException(new ResourceNotFoundException("Post not found with id: 1"));
		assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode());
		assertEquals("RESOURCE_NOT_FOUND", res.getBody().errorCode());
	}

	@Test
	void invalidCredentialsMapTo401() {
		ResponseEntity<ErrorResponse> res = handler
			.handleBusinessException(new InvalidCredentialsException("Invalid username or password"));
		assertEquals(HttpStatus.UNAUTHORIZED, res.getStatusCode());
	}

	@Test
	void validationFailureMapsToBadRequestWithFieldMessage() throws Exception {
		MethodParameter parameter = new MethodParameter(Sample.class.getMethod("dummy"), -1);
		BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Sample(), "sample");
		result.addError(new FieldError("sample", "title", "must not be blank"));
		MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, result);

		ResponseEntity<ErrorResponse> res = handler.handleValidationException(ex);
		assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
		assertTrue(res.getBody().message().contains("title"));
	}

	@Test
	void accessDeniedMapsToForbidden() {
		ResponseEntity<ErrorResponse> res = handler.handleAccessDenied(new AccessDeniedException("denied"));
		assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
	}

	@Test
	void missingRequiredParameterMapsTo400() {
		ResponseEntity<ErrorResponse> res = handler
			.handleMissingParameter(new MissingServletRequestParameterException("start", "LocalDate"));
		assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
		assertTrue(res.getBody().message().contains("start"));
	}

	@Test
	void unconvertiblePathVariableMapsTo400() {
		MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException("abc", Long.class, null, null,
				null);
		ResponseEntity<ErrorResponse> res = handler.handleTypeMismatch(ex);
		assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
	}

	@Test
	void unsupportedMethodMapsTo405() {
		ResponseEntity<ErrorResponse> res = handler
			.handleMethodNotSupported(new HttpRequestMethodNotSupportedException("PATCH"));
		assertEquals(HttpStatus.METHOD_NOT_ALLOWED, res.getStatusCode());
	}

	@Test
	void unsupportedContentTypeMapsTo415() {
		HttpMediaTypeNotSupportedException ex = new HttpMediaTypeNotSupportedException(
				MediaType.parseMediaType("text/plain"), List.of(MediaType.APPLICATION_JSON));
		ResponseEntity<ErrorResponse> res = handler.handleMediaTypeNotSupported(ex);
		assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, res.getStatusCode());
	}

	@Test
	void oversizedUploadMapsTo413() {
		ResponseEntity<ErrorResponse> res = handler
			.handleMaxUploadSize(new MaxUploadSizeExceededException(10L * 1024 * 1024));
		assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, res.getStatusCode());
		assertEquals("PAYLOAD_TOO_LARGE", res.getBody().errorCode());
	}

	@Test
	void unexpectedExceptionMapsTo500WithoutLeakingDetails() {
		ResponseEntity<ErrorResponse> res = handler
			.handleGeneralException(new RuntimeException("secret-internal-detail"));
		assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, res.getStatusCode());
		assertEquals("An unexpected error occurred.", res.getBody().message());
	}

}

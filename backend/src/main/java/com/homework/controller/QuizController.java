package com.homework.controller;

import com.homework.dto.quiz.QuestionCreateRequest;
import com.homework.dto.quiz.QuestionResponse;
import com.homework.dto.quiz.QuestionUpdateRequest;
import com.homework.dto.quiz.QuizCreateRequest;
import com.homework.dto.quiz.QuizResponse;
import com.homework.dto.quiz.QuizUpdateRequest;
import java.util.UUID;
import com.homework.security.RolePolicy;
import com.homework.service.quiz.QuestionService;
import com.homework.service.quiz.QuizService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for quizzes (reusable question banks) and the questions within them.
 * Staff-only, like the rest of the errand domain.
 */
@RestController
@RequestMapping("/api/quiz")
@Tag(name = "Quizzes", description = "Staff-only quizzes (question banks) and questions")
public class QuizController {

	private final QuizService service;

	private final QuestionService questionService;

	public QuizController(QuizService service, QuestionService questionService) {
		this.service = service;
		this.questionService = questionService;
	}

	@GetMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "List quizzes", description = "Retrieves all quizzes with their question counts")
	public List<QuizResponse> listQuizzes() {
		return service.listQuizzes();
	}

	@GetMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Get a quiz", description = "Retrieves a single quiz")
	@ApiResponse(responseCode = "404", description = "Quiz not found")
	public QuizResponse getQuiz(@PathVariable UUID id) {
		return service.getQuiz(id);
	}

	@PostMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Create a quiz", description = "Creates a new quiz")
	public QuizResponse createQuiz(@Valid @RequestBody QuizCreateRequest request) {
		return service.createQuiz(request);
	}

	@PutMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Update a quiz", description = "Partially updates a quiz")
	@ApiResponse(responseCode = "404", description = "Quiz not found")
	public QuizResponse updateQuiz(@PathVariable UUID id, @Valid @RequestBody QuizUpdateRequest request) {
		return service.updateQuiz(id, request);
	}

	@DeleteMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete a quiz",
			description = "Deletes a quiz and its questions; rejected if referenced by an errand")
	@ApiResponse(responseCode = "204", description = "Quiz deleted")
	@ApiResponse(responseCode = "404", description = "Quiz not found")
	@ApiResponse(responseCode = "400", description = "Quiz is in use")
	public void deleteQuiz(@PathVariable UUID id) {
		service.deleteQuiz(id);
	}

	@GetMapping("/{quizId}/questions")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "List a quiz's questions", description = "Retrieves the questions in a quiz")
	@ApiResponse(responseCode = "404", description = "Quiz not found")
	public List<QuestionResponse> listQuestions(@PathVariable UUID quizId) {
		return questionService.listQuestions(quizId);
	}

	@PostMapping("/{quizId}/questions")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Add a question", description = "Adds a question to a quiz")
	@ApiResponse(responseCode = "404", description = "Quiz not found")
	public QuestionResponse addQuestion(@PathVariable UUID quizId, @Valid @RequestBody QuestionCreateRequest request) {
		return questionService.addQuestion(quizId, request);
	}

	@PutMapping("/question/{questionId}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Update a question", description = "Partially updates a question")
	@ApiResponse(responseCode = "404", description = "Question not found")
	public QuestionResponse updateQuestion(@PathVariable UUID questionId,
			@Valid @RequestBody QuestionUpdateRequest request) {
		return questionService.updateQuestion(questionId, request);
	}

	@DeleteMapping("/question/{questionId}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete a question", description = "Removes a question from its quiz")
	@ApiResponse(responseCode = "204", description = "Question deleted")
	@ApiResponse(responseCode = "404", description = "Question not found")
	public void deleteQuestion(@PathVariable UUID questionId) {
		questionService.deleteQuestion(questionId);
	}

}

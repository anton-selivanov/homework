package com.homework.controller;

import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.quiz.QuestionTakeResponse;
import com.homework.dto.quiz.QuizLinkRequest;
import com.homework.dto.quiz.QuizSubmitRequest;
import com.homework.security.RolePolicy;
import com.homework.service.errand.ErrandQuizService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST endpoints for a QUIZ errand: link a pool, take the (sanitized) questions, and
 * submit an answer set.
 *
 * <p>
 * Staff-only (EDITOR/ADMIN), like the sibling errand controllers — see
 * {@link ErrandController} for the shared policy note.
 */
@RestController
@RequestMapping("/api/errand")
@Tag(name = "Errand Quiz", description = "Staff-only QUIZ errand: link pool, take, submit")
public class ErrandQuizController {

	private final ErrandQuizService quizService;

	public ErrandQuizController(ErrandQuizService quizService) {
		this.quizService = quizService;
	}

	@PutMapping("/{id}/quiz")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Link a quiz pool", description = "Links (or re-points) a quiz pool to a QUIZ errand")
	@ApiResponse(responseCode = "200", description = "Pool linked")
	@ApiResponse(responseCode = "404", description = "Errand not found or not QUIZ, or pool missing")
	public ErrandResponse linkQuiz(@PathVariable UUID id, @Valid @RequestBody QuizLinkRequest request) {
		return quizService.linkQuiz(id, request);
	}

	@GetMapping("/{id}/quiz/questions")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Take a quiz",
			description = "Returns the sanitized questions to answer — prompts and CHOICE option labels only. The answer key (item scores, TEXT keywords) is never exposed.")
	@ApiResponse(responseCode = "200", description = "Questions returned")
	@ApiResponse(responseCode = "404", description = "Errand not found or not QUIZ")
	@ApiResponse(responseCode = "400", description = "No quiz pool linked")
	public List<QuestionTakeResponse> takeQuiz(@PathVariable UUID id) {
		return quizService.takeQuestions(id);
	}

	@PostMapping("/{id}/quiz/submit")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Submit a quiz", description = "Scores the answers server-side and records the submission")
	@ApiResponse(responseCode = "200", description = "Submission recorded")
	@ApiResponse(responseCode = "404", description = "Errand not found or not QUIZ")
	public ErrandResponse submitQuiz(@PathVariable UUID id, @Valid @RequestBody QuizSubmitRequest request) {
		return quizService.submitQuiz(id, request);
	}

}

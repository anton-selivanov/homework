package com.homework.dto.search;

import com.homework.dto.occasion.OccasionResponse;
import com.homework.dto.assignment.AssignmentResponse;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.paging.PagedSection;
import com.homework.dto.post.PostResponse;
import com.homework.dto.quiz.QuestionResponse;
import com.homework.dto.quiz.QuizResponse;
import com.homework.dto.record.RecordResponse;

/**
 * Cross-domain search result: one independently paged section per searched domain.
 *
 * <p>
 * The staff-only sections (errands, quizzes, questions, tasks, answers, proofs,
 * assignments, records) are empty for READER callers — that content is excluded at the
 * source rather than filtered out.
 */
public record SearchResponse(PagedSection<PostResponse> posts, PagedSection<ErrandResponse> errands,
		PagedSection<OccasionResponse> occasions, PagedSection<QuizResponse> quizzes,
		PagedSection<QuestionResponse> questions, PagedSection<SearchTask> tasks, PagedSection<SearchAnswer> answers,
		PagedSection<SearchProof> proofs, PagedSection<AssignmentResponse> assignments,
		PagedSection<RecordResponse> records) {

	/** An empty search result (e.g. a blank query). */
	public static SearchResponse empty() {
		return new SearchResponse(PagedSection.empty(), PagedSection.empty(), PagedSection.empty(),
				PagedSection.empty(), PagedSection.empty(), PagedSection.empty(), PagedSection.empty(),
				PagedSection.empty(), PagedSection.empty(), PagedSection.empty());
	}

}

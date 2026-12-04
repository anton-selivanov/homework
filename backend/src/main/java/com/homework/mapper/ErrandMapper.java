package com.homework.mapper;

import com.homework.dto.errand.ErrandCreateRequest;
import com.homework.dto.errand.ErrandHabitResponse;
import com.homework.dto.errand.ErrandQuizResponse;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.errand.ErrandTaskResponse;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandTask;
import com.homework.service.errand.TaskState;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Maps errands to their API responses. Implemented by MapStruct.
 *
 * <p>
 * Base fields map by name from the {@code errand} argument; the name-supplied arguments
 * (owner/assignee/subject) and the kind-specific sections (tasks, habit, quiz) are loaded
 * by {@code ErrandService}. {@code progress} is derived from the task list. For
 * {@code toEntity}, id/owner/creator/audit timestamps are never supplied by the request
 * and are set by the service or JPA auditing.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface ErrandMapper {

	@Mapping(target = "id", source = "errand.id")
	@Mapping(target = "title", source = "errand.title")
	@Mapping(target = "description", source = "errand.content")
	@Mapping(target = "kind", source = "errand.kind")
	@Mapping(target = "ownerId", source = "errand.authorId")
	@Mapping(target = "ownerName", source = "ownerName")
	@Mapping(target = "assigneeId", source = "errand.assigneeId")
	@Mapping(target = "assigneeName", source = "assigneeName")
	@Mapping(target = "subjectId", source = "errand.subjectId")
	@Mapping(target = "subjectName", source = "subjectName")
	@Mapping(target = "dueAt", source = "errand.dueAt")
	@Mapping(target = "isRecurring", source = "errand.isRecurring")
	@Mapping(target = "recurrenceRule", source = "errand.recurrenceRule")
	@Mapping(target = "createdAt", source = "errand.createdAt")
	@Mapping(target = "updatedAt", source = "errand.updatedAt")
	@Mapping(target = "archivedAt", source = "archivedAt")
	@Mapping(target = "reportPostId", source = "reportPostId")
	@Mapping(target = "tasks", source = "tasks")
	@Mapping(target = "habit", source = "habit")
	@Mapping(target = "quiz", source = "quiz")
	@Mapping(target = "progress",
			expression = "java(com.homework.service.errand.TaskProgress.progressOf(errand.getKind(), tasks, quiz, habit))")
	ErrandResponse toResponse(Errand errand, String ownerName, String assigneeName, String subjectName,
			List<ErrandTaskResponse> tasks, ErrandHabitResponse habit, ErrandQuizResponse quiz, UUID reportPostId,
			Instant archivedAt);

	// id is DB-generated; authorId (the errand's owner) is set by the service (the acting
	// user); createdAt/updatedAt are stamped by JPA auditing — none come from the
	// request,
	// so ignore them to keep the generated build warning-free.
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "authorId", ignore = true)
	@Mapping(target = "createdAt", ignore = true)
	@Mapping(target = "updatedAt", ignore = true)
	@Mapping(target = "content", source = "request.description")
	Errand toEntity(ErrandCreateRequest request);

	@Mapping(target = "id", source = "task.id")
	@Mapping(target = "text", source = "task.text")
	@Mapping(target = "weight", source = "task.weight")
	@Mapping(target = "done", source = "state.done")
	@Mapping(target = "proofId", source = "state.proofId")
	ErrandTaskResponse toTaskResponse(ErrandTask task, TaskState state);

}

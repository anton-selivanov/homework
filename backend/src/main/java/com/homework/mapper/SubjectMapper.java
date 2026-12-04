package com.homework.mapper;

import com.homework.dto.subject.SubjectResponse;
import com.homework.dto.subject.SubjectCreateRequest;
import com.homework.carrier.Subject;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

/**
 * Mapper interface to convert between Subject entities and SubjectResponses. Implemented
 * automatically by MapStruct.
 *
 * <p>
 * {@code postCount} is supplied by the service (derived from the post table), not read
 * from the entity — mirroring {@code PostMapper}'s name-supplied arguments.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface SubjectMapper {

	@Mapping(target = "postCount", source = "postCount")
	SubjectResponse toResponse(Subject subject, Integer postCount);

	// id is DB-generated and never comes from the request.
	@Mapping(target = "id", ignore = true)
	Subject toEntity(SubjectCreateRequest request);

}

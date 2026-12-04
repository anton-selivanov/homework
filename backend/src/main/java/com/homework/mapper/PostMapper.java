package com.homework.mapper;

import com.homework.dto.post.MediaResponse;
import com.homework.dto.post.PostResponse;
import com.homework.dto.post.PostCreateRequest;
import com.homework.entity.Media;
import com.homework.carrier.Post;
import com.homework.util.markdown.PostContentAnalyzer;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.Named;

import java.util.List;
import java.util.UUID;

/**
 * Mapper interface to convert between Post entities and DTOs. Implemented automatically
 * by MapStruct.
 *
 * <p>
 * Most PostResponse fields map by name automatically; the derived {@code excerpt} plus
 * the supplied arguments (subject name, author name, media, and the derived errand-report
 * / comment flags computed by {@code PostEnricher}) need explicit mappings. Media are
 * supplied by {@code PostEnricher} (which loads them via {@code MediaRepository}) rather
 * than read from the entity association.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface PostMapper {

	@Mapping(target = "id", source = "post.id")
	@Mapping(target = "title", source = "post.title")
	@Mapping(target = "content", source = "post.content")
	@Mapping(target = "subjectId", source = "post.subjectId")
	@Mapping(target = "authorId", source = "post.authorId")
	@Mapping(target = "createdAt", source = "post.createdAt")
	@Mapping(target = "updatedAt", source = "post.updatedAt")
	@Mapping(target = "isErrandReport", source = "isErrandReport")
	@Mapping(target = "isComment", source = "isComment")
	@Mapping(target = "commentParentKind", source = "commentParentKind")
	@Mapping(target = "commentParentId", source = "commentParentId")
	@Mapping(target = "media", source = "media")
	@Mapping(target = "excerpt", source = "post.content", qualifiedByName = "generateExcerpt")
	@Mapping(target = "subjectName", source = "subjectName")
	@Mapping(target = "authorName", source = "authorName")
	PostResponse toResponse(Post post, String subjectName, String authorName, List<MediaResponse> media,
			boolean isErrandReport, boolean isComment, String commentParentKind, UUID commentParentId);

	// id is DB-generated; authorId is set by PostService (the acting user);
	// createdAt/updatedAt are stamped by JPA auditing — none are supplied by the
	// request, so mark them ignored to keep the build warning-free.
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "authorId", ignore = true)
	@Mapping(target = "createdAt", ignore = true)
	@Mapping(target = "updatedAt", ignore = true)
	Post toEntity(PostCreateRequest request);

	MediaResponse toResponse(Media media);

	@Named("generateExcerpt")
	default String generateExcerpt(String content) {
		return PostContentAnalyzer.generateExcerpt(content);
	}

}

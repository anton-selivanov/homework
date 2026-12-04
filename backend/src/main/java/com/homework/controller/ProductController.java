package com.homework.controller;

import com.homework.dto.paging.PagedResponse;
import com.homework.dto.product.ProductResponse;
import com.homework.exception.BadRequestException;
import com.homework.service.product.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Read API for {@code product} rows (the 5-table model's creation table, see
 * {@code docs/DATA_MODEL.md} §4.2) — a kinds-filtered paged list and a get-by-id. Reads
 * only.
 */
@RestController
@RequestMapping("/api/product")
@Tag(name = "Products", description = "Read access to the 5-table model's product rows")
public class ProductController {

	private final ProductService productService;

	public ProductController(ProductService productService) {
		this.productService = productService;
	}

	@GetMapping
	@Operation(summary = "Get products (paged)",
			description = "Retrieves products ordered by creation date descending. Optional ?kind= filter "
					+ "(the product's kinds list must contain the id, e.g. post · occasion · question); "
					+ "an unknown kind is rejected with 400. "
					+ "Optional ?subjectId= filter (the subject's own id — the product UUID is the "
					+ "content id) — needs a ?kind= filter; an unknown subject returns an "
					+ "empty list. Optional ?plain= scope (default false): when true, the plain-post "
					+ "surface applies — rows that are an errand's post base (an assignment's "
					+ "references.base) are excluded, so the kind=post feed never surfaces errands "
					+ "as posts. Paged: ?page= (0-based, default 0) and ?size= (default 10, max 100).")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved a page of products")
	@ApiResponse(responseCode = "400", description = "Unknown kind filter (or a subject filter without a kind)")
	public PagedResponse<ProductResponse> getProducts(@RequestParam(required = false) String kind,
			@RequestParam(required = false) UUID subjectId, @RequestParam(defaultValue = "false") boolean plain,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
		return productService.list(kind, subjectId, page, size, plain);
	}

	@GetMapping("/comments")
	@Operation(summary = "Get comments for a parent entity (paged)",
			description = "The comment section's read: the post rows that comment on the given parent "
					+ "entity — the top-level comments (the body starts with the [Re](...) link naming "
					+ "the parent) plus their nested replies — oldest first. ?parentKind= is the "
					+ "parent's kind (post · errand · occasion, case-insensitive) and ?parentId= its "
					+ "id (a missing parent returns an empty page). The parent/kid "
					+ "subject-visibility rule applies to every returned row. Paged: ?page= (0-based, "
					+ "default 0) and ?size= (default 10, max 100).")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved a page of comments")
	@ApiResponse(responseCode = "400", description = "Missing or unknown parentKind (or a missing parentId)")
	public PagedResponse<ProductResponse> getComments(@RequestParam(required = false) String parentKind,
			@RequestParam(required = false) UUID parentId, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "10") int size) {
		if (parentId == null) {
			throw new BadRequestException("A comment filter needs a parentId");
		}
		return productService.listComments(parentKind, parentId, page, size);
	}

	@GetMapping("/{id}")
	@Operation(summary = "Get product by ID", description = "Retrieves a single product by its unique ID")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved product")
	@ApiResponse(responseCode = "404", description = "Product not found")
	public ProductResponse getProductById(@PathVariable UUID id) {
		return productService.get(id);
	}

	@GetMapping("/legacy/{legacyId}")
	@Operation(summary = "Get product by content id and kind",
			description = "The read-side inverse of the response's legacyId field: resolves a content "
					+ "id to its product row (the product UUID is the content id itself). Needs a "
					+ "?kind= filter — post and occasion share the base-row space, so the kind selects "
					+ "the row (a row whose kinds lack it is a 404). Unknown id or a kind with no "
					+ "row → 404; hidden subject → 403.")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved product")
	@ApiResponse(responseCode = "400", description = "Unknown kind filter")
	@ApiResponse(responseCode = "404", description = "No such row, or the row is not of the requested kind")
	public ProductResponse getProductByLegacyId(@PathVariable UUID legacyId, @RequestParam String kind) {
		return productService.getByKindAndId(kind, legacyId);
	}

}

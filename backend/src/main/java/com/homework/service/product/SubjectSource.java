package com.homework.service.product;

import com.homework.entity.Product;
import com.homework.carrier.Subject;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.ProductRepository;
import com.homework.productkinds.SubjectSpec;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The read of the {@code subject} surface from the {@code product} table: subjects (kinds
 * {@code ["subject"]}) as wire-shaped {@link Subject} entities, plus the per-subject post
 * counts. Tolerant by design (D22).
 */
@Component
public class SubjectSource {

	private final ProductRepository productRepository;

	private final ProductReads reads;

	public SubjectSource(ProductRepository productRepository, ProductReads reads) {
		this.productRepository = productRepository;
		this.reads = reads;
	}

	/**
	 * All subjects (kinds {@code ["subject"]}) as wire-shaped {@link Subject} entities,
	 * natural order (id ascending).
	 */
	public List<Subject> subjects() {
		List<Product> products = productRepository.findByKindContaining(reads.kindJson("subject"));
		List<Subject> out = new ArrayList<>();
		for (Product p : products) {
			out.add(toSubject(p));
		}
		out.sort(Comparator.comparing(Subject::getId, Comparator.nullsLast(Comparator.naturalOrder())));
		return out;
	}

	/**
	 * A single subject by product id (a missing id — or a non-subject row — is a 404). A
	 * direct by-id fetch + kind check instead of loading every subject and scanning it.
	 */
	public Subject subjectById(UUID id) {
		Product product = productRepository.findById(id).orElse(null);
		if (product == null || !reads.containsText(product.getKinds(), "subject")) {
			throw new ResourceNotFoundException("Subject not found with id: " + id);
		}
		return toSubject(product);
	}

	/**
	 * The subjects whose name contains the given fragment (case-insensitive) — the search
	 * endpoint's contract.
	 */
	public List<Subject> subjectsNamed(String name) {
		String needle = name == null ? "" : name.toLowerCase(Locale.ROOT);
		return subjects().stream()
			.filter(s -> s.getName() != null && s.getName().toLowerCase(Locale.ROOT).contains(needle))
			.toList();
	}

	/**
	 * Post counts keyed by subject id: every content base row (plain posts and occasions,
	 * plus errand base rows) filed under the subject. Subjects with no content are absent
	 * (callers default to 0).
	 */
	public Map<UUID, Long> postCountsBySubject() {
		List<Product> posts = productRepository.findByKindContaining(reads.kindJson("post"));
		List<Product> occasions = productRepository.findByKindContaining(reads.kindJson("occasion"));
		Map<UUID, Long> counts = new HashMap<>();
		for (Product p : posts) {
			countSubject(p, counts);
		}
		for (Product p : occasions) {
			countSubject(p, counts);
		}
		return counts;
	}

	/** The post count for one subject product id (0 when none). */
	public long postCountForSubject(UUID subjectId) {
		return postCountsBySubject().getOrDefault(subjectId, 0L);
	}

	/**
	 * One {@code ["subject"]} product row → its wire-shaped {@link Subject} carrier
	 * (color/order/parent from the registry specs).
	 */
	private Subject toSubject(Product p) {
		SubjectSpec spec = reads.readSpecs(SubjectSpec.class, p.getSpecs(), SubjectSpec.defaults());
		Subject subject = new Subject();
		subject.setId(p.getId());
		subject.setName(p.getName());
		subject.setDescription(p.getBody());
		subject.setColor(spec.color());
		subject.setOrderNumber(spec.order());
		subject.setParent(spec.parent());
		return subject;
	}

	private void countSubject(Product p, Map<UUID, Long> counts) {
		reads.subjectProductOf(p).ifPresent(subjectId -> counts.merge(subjectId, 1L, Long::sum));
	}

}

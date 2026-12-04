package com.homework.service.product;

import com.homework.entity.Product;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.ProductRepository;
import com.homework.carrier.OccasionRow;
import com.homework.productkinds.OccasionSpec;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The read of the {@code occasion} surface from the {@code product} table: occasions
 * (kinds {@code ["occasion"]}) as {@link OccasionRow} carriers, the window / color /
 * location restored from the registry's {@code specs}. Tolerant by design (D22).
 */
@Component
public class OccasionSource {

	private final ProductRepository productRepository;

	private final ProductReads reads;

	public OccasionSource(ProductRepository productRepository, ProductReads reads) {
		this.productRepository = productRepository;
		this.reads = reads;
	}

	/**
	 * All occasions (kinds {@code ["occasion"]}) as {@link OccasionRow} carriers, natural
	 * order (id ascending).
	 */
	public List<OccasionRow> occasions() {
		return materializeOccasions(productRepository.findByKindContaining(reads.kindJson("occasion")));
	}

	/**
	 * A single occasion by product id (a missing id — or one that is a plain post — is a
	 * 404).
	 */
	public OccasionRow occasionById(UUID id) {
		List<OccasionRow> found = occasionsByIds(List.of(id));
		if (found.isEmpty()) {
			throw new ResourceNotFoundException("Occasion not found with id: " + id);
		}
		return found.get(0);
	}

	/**
	 * The given occasions by id (ids that are missing, or not occasions, are dropped
	 * silently — the batched-read contract).
	 */
	public List<OccasionRow> occasionsByIds(Collection<UUID> ids) {
		if (ids == null || ids.isEmpty()) {
			return List.of();
		}
		List<Product> products = productRepository.findByIdIn(new ArrayList<>(ids))
			.stream()
			.filter(p -> reads.containsText(p.getKinds(), "occasion"))
			.toList();
		if (products.isEmpty()) {
			return List.of();
		}
		return materializeOccasions(products);
	}

	/**
	 * Product rows (an {@code ["occasion"]} surface) → {@link OccasionRow} carriers, with
	 * the window / color / location from the registry's {@code specs}, natural order (id
	 * ascending).
	 */
	private List<OccasionRow> materializeOccasions(List<Product> products) {
		if (products == null || products.isEmpty()) {
			return List.of();
		}
		List<OccasionRow> out = new ArrayList<>();
		for (Product p : products) {
			OccasionSpec spec = reads.readSpecs(OccasionSpec.class, p.getSpecs(), OccasionSpec.defaults());
			out.add(new OccasionRow(p.getId(), p.getName(), p.getBody(), reads.firstLong(p.getAuthors()),
					reads.subjectProductOf(p).orElse(null), p.getCreated(), p.getUpdated(), spec.start(), spec.end(),
					spec.color(), spec.location()));
		}
		out.sort(Comparator.comparing(OccasionRow::id, Comparator.nullsLast(Comparator.naturalOrder())));
		return out;
	}

}

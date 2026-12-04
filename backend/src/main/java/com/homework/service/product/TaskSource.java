package com.homework.service.product;

import com.fasterxml.jackson.databind.JsonNode;
import com.homework.carrier.ErrandTask;
import com.homework.entity.Product;
import com.homework.repository.ProductRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The read of the SIMPLE-errand checklist-task surface from the {@code product} table:
 * the {@code ["task"]} product rows that link (their {@code references}) to an errand's
 * post base row, restored to the wire-shaped {@link ErrandTask} carriers. The done/proof
 * state is the record model's, not the product's — the enricher overlays it.
 */
@Component
public class TaskSource {

	private final ProductRepository productRepository;

	private final ProductReads reads;

	public TaskSource(ProductRepository productRepository, ProductReads reads) {
		this.productRepository = productRepository;
		this.reads = reads;
	}

	/**
	 * The checklist tasks of the given SIMPLE errands, keyed by the errand's base id and
	 * ordered by each checklist's {@code specs.order} (nulls last).
	 */
	public Map<UUID, List<ErrandTask>> tasksForErrands(Collection<UUID> errandIds) {
		if (errandIds == null || errandIds.isEmpty()) {
			return Map.of();
		}
		Set<UUID> bases = new LinkedHashSet<>(errandIds);
		List<Product> tasks = productRepository.findByKindContaining(reads.kindJson("task"));
		Map<UUID, List<ErrandTask>> result = new HashMap<>();
		for (Product p : tasks) {
			UUID base = firstReferenceId(p.getReferences());
			if (base == null || !bases.contains(base)) {
				continue;
			}
			ErrandTask task = new ErrandTask();
			task.setId(p.getId());
			task.setErrandId(base);
			task.setText(p.getName());
			JsonNode specs = reads.readTree(p.getSpecs());
			task.setOrderNumber(reads.intOrNull(specs, "order"));
			task.setWeight(reads.intOrNull(specs, "weight"));
			result.computeIfAbsent(base, key -> new ArrayList<>()).add(task);
		}
		result.values()
			.forEach(list -> list
				.sort(Comparator.comparing(ErrandTask::getOrderNumber, Comparator.nullsLast(Integer::compareTo))));
		return result;
	}

	/**
	 * The single {@code references} link a task product carries — its owning errand's
	 * post base product id; {@code null} when the link is absent or not a bare product
	 * id.
	 */
	private UUID firstReferenceId(String referencesJson) {
		JsonNode references = reads.readTree(referencesJson);
		if (!references.isArray() || references.isEmpty()) {
			return null;
		}
		return reads.uuidOf(references.get(0));
	}

}

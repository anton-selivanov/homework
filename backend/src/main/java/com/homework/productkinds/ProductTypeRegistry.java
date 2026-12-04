package com.homework.productkinds;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The {@code KINDS} registry: the set of product-kind definitions.
 *
 * <p>
 * Registering a kind is one line — no new table, service, or form (see
 * {@code docs/DATA_MODEL.md} §7). Lookups are by stable kind id.
 */
public final class ProductTypeRegistry {

	private static final Map<String, Supplier<? extends Kind<?>>> REGISTRY = new LinkedHashMap<>();

	private ProductTypeRegistry() {
	}

	/**
	 * Registers every kind introduced so far, skipping ones already present. Idempotent —
	 * safe to call on every boot and from tests.
	 */
	public static void boot() {
		registerIfAbsent(new PostKind());
		registerIfAbsent(new OccasionKind());
		registerIfAbsent(new QuestionKind());
		registerIfAbsent(new SubjectKind());
		registerIfAbsent(new QuizKind());
		registerIfAbsent(new AnswerKind());
		registerIfAbsent(new ProofKind());
		registerIfAbsent(new TaskKind());
	}

	private static <T> void registerIfAbsent(Kind<T> kind) {
		if (!isRegistered(kind.id())) {
			register(() -> kind);
		}
	}

	/**
	 * Register a kind factory under its id.
	 * @throws IllegalArgumentException if a kind with this id is already registered
	 */
	@SuppressWarnings("unchecked")
	public static synchronized <T> void register(Supplier<? extends Kind<T>> factory) {
		Kind<T> kind = factory.get();
		String id = kind.id();
		if (REGISTRY.containsKey(id)) {
			throw new IllegalArgumentException("Kind already registered: " + id);
		}
		REGISTRY.put(id, factory);
	}

	/** Resolve a kind by id. */
	@SuppressWarnings("unchecked")
	public static synchronized <T> Kind<T> byId(String id) {
		Supplier<? extends Kind<?>> factory = REGISTRY.get(id);
		if (factory == null) {
			throw new IllegalArgumentException("Unknown kind: " + id);
		}
		return (Kind<T>) factory.get();
	}

	/** Whether a kind with this id is registered. */
	public static synchronized boolean isRegistered(String id) {
		return REGISTRY.containsKey(id);
	}

	/** All registered kinds, in registration order. */
	public static synchronized List<Kind<?>> all() {
		List<Kind<?>> kinds = new ArrayList<>();
		for (Supplier<? extends Kind<?>> factory : REGISTRY.values()) {
			kinds.add(factory.get());
		}
		return List.copyOf(kinds);
	}

	/** Remove every registered kind (test isolation only). */
	public static synchronized void clearForTests() {
		REGISTRY.clear();
	}

}

package com.homework.productkinds;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Round-trip tests for the {@link ProductTypeRegistry} registry: a dummy kind registers,
 * resolves by id, and duplicate ids are rejected.
 */
class ProductTypeRegistryTest {

	record DummySpec(String label) {
	}

	/** A self-contained dummy kind: exercises every shared building block. */
	static final class Dummy implements Kind<DummySpec> {

		private static final String ID = "product-kinds-test-dummy";

		@Override
		public String id() {
			return ID;
		}

		@Override
		public DummySpec specs() {
			return new DummySpec("dummy");
		}

		@Override
		public MemberSpec members() {
			return MemberSpec.none();
		}

		@Override
		public Refs references() {
			return Refs.mediaOnly();
		}

		@Override
		public Workflow workflow() {
			return Workflows.publish();
		}

		@Override
		public Permissions perms() {
			return Perms.editorWritesReaderResponds();
		}

	}

	@BeforeEach
	void cleanRegistry() {
		ProductTypeRegistry.clearForTests();
	}

	@Test
	void registersAndResolvesDummyKind() {
		ProductTypeRegistry.register(Dummy::new);

		assertTrue(ProductTypeRegistry.isRegistered(Dummy.ID));
		assertEquals(1, ProductTypeRegistry.all().size());

		Kind<DummySpec> kind = ProductTypeRegistry.byId(Dummy.ID);
		assertEquals(Dummy.ID, kind.id());
		assertEquals("dummy", kind.specs().label());
	}

	@Test
	void rejectsDuplicateKindId() {
		ProductTypeRegistry.register(Dummy::new);

		assertThrows(IllegalArgumentException.class, () -> ProductTypeRegistry.register(Dummy::new));
	}

	@Test
	void unknownKindIdThrows() {
		assertThrows(IllegalArgumentException.class, () -> ProductTypeRegistry.byId("no-such-kind"));
	}

	@Test
	void sharedBuildingBlocksBehave() {
		Workflow workflow = Workflows.publish();
		assertEquals("draft", workflow.initial());
		assertTrue(workflow.canTransition("draft", "published"));
		assertFalse(workflow.canTransition("retired", "draft"));
		assertFalse(workflow.canTransition("draft", "retired"));

		MemberSpec quizMembers = MemberSpec.required(List.of("question"));
		assertTrue(quizMembers.required());
		assertEquals(List.of("question"), quizMembers.kinds());
		assertFalse(MemberSpec.none().required());

		Refs refs = Refs.mediaAndLinks();
		assertTrue(refs.media());
		assertTrue(refs.links());

		Permissions perms = Perms.editorWritesReaderResponds();
		assertTrue(perms.allows("admin", "create"));
		assertTrue(perms.allows("editor", "respond"));
		assertFalse(perms.allows("reader", "create"));
	}

}

package com.homework.util;

import com.homework.dto.paging.PagedResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the in-memory paging utility: the client's infinite-scroll contract
 * (page, size, total, hasMore) and the defensive clamping of bad client values.
 */
class PagingTest {

	@Test
	void pageWindowsAnOrderedList() {
		List<Integer> all = List.of(1, 2, 3, 4, 5, 6, 7);

		PagedResponse<Integer> first = Paging.page(all, 0, 3);
		assertEquals(List.of(1, 2, 3), first.items());
		assertEquals(0, first.page());
		assertEquals(3, first.size());
		assertEquals(7, first.total());
		assertTrue(first.hasMore());

		PagedResponse<Integer> last = Paging.page(all, 2, 3);
		assertEquals(List.of(7), last.items());
		assertFalse(last.hasMore());
	}

	@Test
	void emptyResultSetYieldsAnEmptyPage() {
		PagedResponse<Integer> page = Paging.page(List.of(), 0, 10);

		assertTrue(page.items().isEmpty());
		assertEquals(0, page.total());
		assertFalse(page.hasMore());
	}

	@Test
	void pageBeyondTheEndYieldsNoItemsButKeepsTheTotal() {
		PagedResponse<Integer> page = Paging.page(List.of(1, 2), 5, 10);

		assertTrue(page.items().isEmpty());
		assertEquals(2, page.total());
		assertFalse(page.hasMore());
	}

	@Test
	void invalidClientValuesAreClampedToValidPages() {
		assertEquals(0, Paging.clampPage(-3));
		assertEquals(2, Paging.clampPage(2));
		assertEquals(1, Paging.clampSize(0));
		assertEquals(100, Paging.clampSize(5000));
		assertEquals(25, Paging.clampSize(25));

		List<Integer> all = List.of(1, 2, 3);
		// A negative page clamps to 0 and a zero size clamps to 1 — a valid single item
		// page, not an error.
		PagedResponse<Integer> page = Paging.page(all, -1, 0);
		assertEquals(List.of(1), page.items());
		assertTrue(page.hasMore());
	}

}

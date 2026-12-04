// @vitest-environment happy-dom
/**
 * Tests for the presentational `QuestionSort` (a SORT question: the card stack plus the
 * target areas).
 *
 * Plain props (no hooks, no API): asserts the stack and areas render, and the
 * click-to-place flow — click a card then an area to place it (several cards may share
 * an area), click a placed card to return it to the stack, and moving a placed card to
 * another area re-places it. The drag-and-drop handlers ride on the same
 * `onPlace` / `onUnplace` contract (custom `application/x-sort-card` DataTransfer key).
 */
import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, cleanup, fireEvent } from '@testing-library/react';
import QuestionSort from './QuestionSort';

const cards = ['cat', 'dog', 'koi'];
const areas = ['mammals', 'fish'];

afterEach(cleanup);

/** Renders with fresh spies; `initial` seeds the placements map (card -> area). */
function renderSort(initial: Record<string, string> = {}) {
  const onPlace = vi.fn();
  const onUnplace = vi.fn();
  const view = render(
    <QuestionSort
      cards={cards}
      areas={areas}
      placements={initial}
      onPlace={onPlace}
      onUnplace={onUnplace}
    />,
  );
  return { view, onPlace, onUnplace };
}

describe('QuestionSort', () => {
  it('renders every card in the stack and every area as a drop zone', () => {
    renderSort();
    for (const card of cards) {
      expect(screen.getByRole('button', { name: card })).toBeTruthy();
    }
    expect(screen.getByText('mammals')).toBeTruthy();
    expect(screen.getByText('fish')).toBeTruthy();
  });

  it('click-to-place: click a card, then an area, places it there', () => {
    const { onPlace, onUnplace } = renderSort();
    fireEvent.click(screen.getByRole('button', { name: 'cat' }));
    fireEvent.click(screen.getByText('mammals'));
    expect(onPlace).toHaveBeenCalledWith('cat', 'mammals');
    expect(onUnplace).not.toHaveBeenCalled();
  });

  it('selecting one card then another re-selects (no accidental placement)', () => {
    const { onPlace } = renderSort();
    fireEvent.click(screen.getByRole('button', { name: 'cat' }));
    fireEvent.click(screen.getByRole('button', { name: 'dog' }));
    fireEvent.click(screen.getByText('mammals'));
    expect(onPlace).toHaveBeenCalledTimes(1);
    expect(onPlace).toHaveBeenCalledWith('dog', 'mammals');
  });

  it('clicking an area with no card selected does nothing', () => {
    const { onPlace } = renderSort();
    fireEvent.click(screen.getByText('mammals'));
    expect(onPlace).not.toHaveBeenCalled();
  });

  it('shows the cards placed inside their area', () => {
    renderSort({ cat: 'mammals', dog: 'mammals', koi: 'fish' });
    // All three cards render — two inside "mammals", one inside "fish" — and the
    // placed ones carry a "move back" affordance.
    expect(screen.getAllByRole('button', { name: /cat/i }).length).toBeGreaterThan(0);
    expect(screen.getByRole('button', { name: /Move cat back to the stack/i })).toBeTruthy();
    expect(screen.getByRole('button', { name: /Move koi back to the stack/i })).toBeTruthy();
    // Nothing left in the stack.
    expect(screen.getByText('All cards placed — drop a card here to take it back')).toBeTruthy();
  });

  it('clicking a placed card returns it to the stack (and not re-placed by the area)', () => {
    const { onPlace, onUnplace } = renderSort({ cat: 'mammals' });
    fireEvent.click(screen.getByRole('button', { name: /Move cat back to the stack/i }));
    expect(onUnplace).toHaveBeenCalledWith('cat');
    expect(onPlace).not.toHaveBeenCalled();
  });

  it('moving a placed card: click it back to the stack, then place it elsewhere', () => {
    const { view, onPlace, onUnplace } = renderSort({ cat: 'mammals', dog: 'mammals' });
    // Clicking the placed card sends it back to the stack (like breaking a MATCH pair)...
    fireEvent.click(screen.getByRole('button', { name: /Move cat back to the stack/i }));
    expect(onUnplace).toHaveBeenCalledWith('cat');
    // ...the host then removes the placement, so the card is back in the stack...
    view.rerender(
      <QuestionSort
        cards={cards}
        areas={areas}
        placements={{ dog: 'mammals' }}
        onPlace={onPlace}
        onUnplace={onUnplace}
      />,
    );
    // ...and is selected and placed in another area.
    fireEvent.click(screen.getByRole('button', { name: 'cat' }));
    fireEvent.click(screen.getByText('fish'));
    expect(onPlace).toHaveBeenCalledWith('cat', 'fish');
  });
});

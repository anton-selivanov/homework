// @vitest-environment happy-dom
/**
 * MoreMenu: the quiet "⋯" trigger + popover of actions. Locks in the contract —
 * the trigger is a real button (aria-haspopup="menu", collapsed by default),
 * the menu opens on click, choosing an item fires it and closes, Escape and an
 * outside press close it, and a destructive item is present. No CSS/markup
 * assertions.
 */
import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, cleanup, fireEvent } from '@testing-library/react';
import MoreMenu, { type MoreMenuItem } from './MoreMenu';

afterEach(cleanup);

const items: MoreMenuItem[] = [
  { icon: '✏️', label: 'Edit', onClick: () => {} },
  { icon: '🗑️', label: 'Delete', onClick: () => {}, destructive: true },
];

describe('MoreMenu', () => {
  it('renders a trigger with aria-haspopup="menu", collapsed by default', () => {
    const { getByRole, queryByRole } = render(<MoreMenu items={items} />);
    const trigger = getByRole('button', { name: 'More options' });
    expect(trigger.getAttribute('aria-haspopup')).toBe('menu');
    expect(trigger.getAttribute('aria-expanded')).toBe('false');
    expect(queryByRole('menuitem')).toBeNull();
  });

  it('opens the menu (with all items) when the trigger is clicked', () => {
    const { getByRole } = render(<MoreMenu items={items} />);
    fireEvent.click(getByRole('button', { name: 'More options' }));
    expect(getByRole('button', { name: 'More options' }).getAttribute('aria-expanded')).toBe(
      'true',
    );
    expect(getByRole('menuitem', { name: 'Edit' })).toBeTruthy();
    expect(getByRole('menuitem', { name: 'Delete' })).toBeTruthy();
  });

  it('fires the chosen item and closes the menu', () => {
    const edit = vi.fn();
    const { getByRole, queryByRole } = render(
      <MoreMenu items={[{ icon: '✏️', label: 'Edit', onClick: edit }, items[1]]} />,
    );
    fireEvent.click(getByRole('button', { name: 'More options' }));
    fireEvent.click(getByRole('menuitem', { name: 'Edit' }));
    expect(edit).toHaveBeenCalledTimes(1);
    expect(queryByRole('menuitem')).toBeNull();
  });

  it('closes on Escape', () => {
    const { getByRole, queryByRole } = render(<MoreMenu items={items} />);
    fireEvent.click(getByRole('button', { name: 'More options' }));
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(queryByRole('menuitem')).toBeNull();
  });

  it('closes on an outside press', () => {
    const { getByRole, queryByRole } = render(<MoreMenu items={items} />);
    fireEvent.click(getByRole('button', { name: 'More options' }));
    fireEvent.mouseDown(document.body);
    expect(queryByRole('menuitem')).toBeNull();
  });
});

// @vitest-environment happy-dom
/**
 * IconButton: the shared icon action button (✏️ / 🗑️ / 💾). Locks in its
 * contract — `label` drives both `aria-label` and `title`, it defaults to
 * type="button" (never submits a form), fires onClick, and honours disabled.
 */
import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, cleanup, fireEvent } from '@testing-library/react';
import IconButton from './IconButton';

afterEach(cleanup);

describe('IconButton', () => {
  it('renders the icon, with the label as both aria-label and title', () => {
    const { container } = render(<IconButton icon="✏️" label="Edit" onClick={() => {}} />);
    const btn = container.querySelector('button')!;
    expect(btn.textContent).toBe('✏️');
    expect(btn.getAttribute('aria-label')).toBe('Edit');
    expect(btn.getAttribute('title')).toBe('Edit');
  });

  it('defaults to type="button" so it does not submit a form', () => {
    const { container } = render(<IconButton icon="✏️" label="Edit" onClick={() => {}} />);
    expect(container.querySelector('button')!.getAttribute('type')).toBe('button');
  });

  it('can opt in to type="submit"', () => {
    const { container } = render(
      <IconButton icon="💾" label="Save" onClick={() => {}} type="submit" />,
    );
    expect(container.querySelector('button')!.getAttribute('type')).toBe('submit');
  });

  it('calls onClick when clicked', () => {
    const onClick = vi.fn();
    const { container } = render(<IconButton icon="🗑️" label="Delete" onClick={onClick} />);
    fireEvent.click(container.querySelector('button')!);
    expect(onClick).toHaveBeenCalledTimes(1);
  });

  it('is disabled and does not fire onClick when disabled', () => {
    const onClick = vi.fn();
    const { container } = render(<IconButton icon="💾" label="Save" onClick={onClick} disabled />);
    const btn = container.querySelector('button') as HTMLButtonElement;
    expect(btn.disabled).toBe(true);
    fireEvent.click(btn);
    expect(onClick).not.toHaveBeenCalled();
  });
});

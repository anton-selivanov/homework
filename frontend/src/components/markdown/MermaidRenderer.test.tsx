// @vitest-environment happy-dom
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, waitFor } from '@testing-library/react';
import MermaidRenderer from './MermaidRenderer';

vi.mock('mermaid', () => ({
  default: { initialize: vi.fn(), render: vi.fn() },
}));
import mermaid from 'mermaid';

const renderFn = mermaid.render as unknown as ReturnType<typeof vi.fn>;

beforeEach(() => {
  vi.clearAllMocks();
});

describe('MermaidRenderer', () => {
  it('renders nothing for a blank source', () => {
    const { container } = render(<MermaidRenderer source={'   '} />);
    expect(container.innerHTML).toBe('');
  });

  it('renders the svg mermaid returns', async () => {
    renderFn.mockResolvedValue({ svg: '<svg id="d">hi</svg>' });
    const { container } = render(<MermaidRenderer source={'flowchart\n A --> B'} />);
    await waitFor(() => expect(container.querySelector('svg')).not.toBeNull());
    expect(mermaid.initialize).toHaveBeenCalled();
  });

  it('falls back to the source when rendering fails', async () => {
    renderFn.mockRejectedValue(new Error('syntax error'));
    const { container } = render(<MermaidRenderer source={'flowchart\n A --> B'} />);
    await waitFor(() => expect(container.textContent).toContain('flowchart'));
    expect(container.querySelector('svg')).toBeNull();
  });
});

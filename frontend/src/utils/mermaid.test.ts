import { describe, it, expect } from 'vitest';
import { isMermaidClass } from './mermaid';

describe('isMermaidClass', () => {
  it('detects the mermaid language class', () => {
    expect(isMermaidClass('language-mermaid')).toBe(true);
    expect(isMermaidClass('lang language-mermaid extra')).toBe(true);
    expect(isMermaidClass('language-js')).toBe(false);
    expect(isMermaidClass('language-plantuml')).toBe(false);
    expect(isMermaidClass(undefined)).toBe(false);
  });
});

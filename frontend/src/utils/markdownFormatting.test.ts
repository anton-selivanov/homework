import { describe, it, expect } from 'vitest';
import {
  toggleWrap,
  toggleLinePrefix,
  toggleNumberedList,
  wrapCodeBlock,
  insertRule,
  insertLink,
  insertTable,
} from './markdownFormatting';

describe('toggleWrap', () => {
  it('wraps a selection and re-selects the inner text', () => {
    const r = toggleWrap('hello world', 0, 5, '**', 'bold');
    expect(r.value).toBe('**hello** world');
    expect(r.selectionStart).toBe(2);
    expect(r.selectionEnd).toBe(7);
  });

  it('inserts a placeholder when the selection is empty', () => {
    const r = toggleWrap('', 0, 0, '**', 'bold');
    expect(r.value).toBe('**bold**');
    expect(r.selectionStart).toBe(2);
    expect(r.selectionEnd).toBe(6);
  });

  it('unwraps a selection that is already wrapped (toggle off)', () => {
    const r = toggleWrap('**hello**', 0, 9, '**', 'bold');
    expect(r.value).toBe('hello');
  });
});

describe('toggleLinePrefix', () => {
  it('prefixes each selected line', () => {
    const r = toggleLinePrefix('one\ntwo', 0, 7, '- ');
    expect(r.value).toBe('- one\n- two');
  });

  it('removes the prefix when every line already has it (toggle off)', () => {
    const r = toggleLinePrefix('- one\n- two', 0, 11, '- ');
    expect(r.value).toBe('one\ntwo');
  });

  it('leaves blank lines untouched', () => {
    const r = toggleLinePrefix('a\n\nb', 0, 3, '- ');
    expect(r.value).toBe('- a\n\n- b');
  });
});

describe('toggleNumberedList', () => {
  it('numbers each selected line sequentially', () => {
    const r = toggleNumberedList('one\ntwo\nthree', 0, 12);
    expect(r.value).toBe('1. one\n2. two\n3. three');
  });

  it('removes numbering when every line is already numbered (toggle off)', () => {
    const r = toggleNumberedList('1. one\n2. two', 0, 13);
    expect(r.value).toBe('one\ntwo');
  });
});

describe('wrapCodeBlock', () => {
  it('fences a selection', () => {
    const r = wrapCodeBlock('code', 0, 4);
    expect(r.value).toBe('```\ncode\n```');
  });

  it('inserts a placeholder body when the selection is empty', () => {
    const r = wrapCodeBlock('', 0, 0);
    expect(r.value).toBe('```\ncode\n```');
  });

  it('unfences an already-fenced selection (toggle off)', () => {
    const r = wrapCodeBlock('```\ncode\n```', 0, 12);
    expect(r.value).toBe('code');
  });
});

describe('insertRule', () => {
  it('inserts a rule on its own line with blank lines around', () => {
    const r = insertRule('abc', 1);
    expect(r.value).toBe('a\n\n---\n\nbc');
  });
});

describe('insertLink', () => {
  it('wraps a selection as the link text and selects the url', () => {
    const r = insertLink('click here', 0, 5);
    expect(r.value).toBe('[click](url) here');
    expect(r.selectionStart).toBe(8);
    expect(r.selectionEnd).toBe(11);
  });

  it('inserts a placeholder link when empty and selects the url', () => {
    const r = insertLink('', 0, 0);
    expect(r.value).toBe('[text](url)');
    expect(r.selectionStart).toBe(7);
    expect(r.selectionEnd).toBe(10);
  });
});

describe('insertTable', () => {
  it('inserts a GFM table and selects the first header cell', () => {
    const r = insertTable('', 0, 3);
    expect(r.value).toBe(
      '| Column 1 | Column 2 | Column 3 |\n| --- | --- | --- |\n| Cell 1 | Cell 2 | Cell 3 |',
    );
    expect(r.selectionStart).toBe(2);
    expect(r.selectionEnd).toBe(10);
  });

  it('honours the requested column count', () => {
    const r = insertTable('', 0, 2);
    expect(r.value).toContain('Column 1 | Column 2');
    expect(r.value).not.toContain('Column 3');
  });
});

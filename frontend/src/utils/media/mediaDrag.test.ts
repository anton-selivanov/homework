import { describe, it, expect } from 'vitest';
import {
  setMediaDragData,
  readMediaDragData,
  DRAG_DATA_MEDIA_URL,
  DRAG_DATA_MEDIA_URL_FALLBACK,
  DRAG_DATA_ALT_TEXT,
} from './mediaDrag';

/** Minimal in-memory DataTransfer for asserting the drag/drop contract. */
function makeDataTransfer(): DataTransfer {
  const store = new Map<string, string>();
  return {
    setData: (type: string, data: string) => void store.set(type, data),
    getData: (type: string) => store.get(type) ?? '',
    effectAllowed: 'none',
  } as unknown as DataTransfer;
}

describe('setMediaDragData', () => {
  it('writes the URL to both primary and fallback MIME keys', () => {
    const dt = makeDataTransfer();
    setMediaDragData(dt, 'https://cdn.example.com/a.png', 'alt');
    expect(dt.getData(DRAG_DATA_MEDIA_URL)).toBe('https://cdn.example.com/a.png');
    expect(dt.getData(DRAG_DATA_MEDIA_URL_FALLBACK)).toBe('https://cdn.example.com/a.png');
  });

  it('writes alt text and allows copy', () => {
    const dt = makeDataTransfer();
    setMediaDragData(dt, 'url', 'an alt');
    expect(dt.getData(DRAG_DATA_ALT_TEXT)).toBe('an alt');
    expect(dt.effectAllowed).toBe('copy');
  });

  it('coerces a missing alt text to an empty string', () => {
    const dt = makeDataTransfer();
    setMediaDragData(dt, 'url', '');
    expect(dt.getData(DRAG_DATA_ALT_TEXT)).toBe('');
  });
});

describe('readMediaDragData', () => {
  it('reads back a payload written by setMediaDragData', () => {
    const dt = makeDataTransfer();
    setMediaDragData(dt, 'https://cdn.example.com/a.png', 'alt text');
    expect(readMediaDragData(dt)).toEqual({
      mediaUrl: 'https://cdn.example.com/a.png',
      altText: 'alt text',
    });
  });

  it('falls back to text/plain when the primary key is missing', () => {
    const dt = makeDataTransfer();
    dt.setData(DRAG_DATA_MEDIA_URL_FALLBACK, 'fallback.png');
    expect(readMediaDragData(dt).mediaUrl).toBe('fallback.png');
  });

  it('returns empty strings when nothing was written', () => {
    expect(readMediaDragData(makeDataTransfer())).toEqual({
      mediaUrl: '',
      altText: '',
    });
  });
});

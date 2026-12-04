/**
 * Pick a readable text color for an arbitrary subject color: white on dark
 * swatches, near-black ink on light ones (sRGB luma test). Returns
 * `undefined` when the value isn't a parseable hex color so callers can fall
 * back to their default palette.
 */
export function readableTextOn(hex: string | undefined | null): string | undefined {
  const match = hex?.trim().match(/^#([0-9a-f]{3}|[0-9a-f]{6})$/i);
  if (!match) return undefined;
  let h = match[1];
  if (h.length === 3)
    h = h
      .split('')
      .map((c) => c + c)
      .join('');
  const r = parseInt(h.slice(0, 2), 16);
  const g = parseInt(h.slice(2, 4), 16);
  const b = parseInt(h.slice(4, 6), 16);
  // ITU-R BT.601 luma; ~150/255 is the conventional white-on-dark threshold.
  const luma = 0.2126 * r + 0.7152 * g + 0.0722 * b;
  return luma > 150 ? '#1f2937' : '#ffffff';
}

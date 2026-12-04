import styles from './ColorPicker.module.css';

const COLORS = [
  { name: 'Blue', value: '#3b82f6' },
  { name: 'Red', value: '#ef4444' },
  { name: 'Green', value: '#22c55e' },
  { name: 'Orange', value: '#f97316' },
  { name: 'Purple', value: '#a855f7' },
  { name: 'Teal', value: '#14b8a6' },
];

interface ColorPickerProps {
  color: string;
  onColorChange: (color: string) => void;
}

/** Parse a hex color (`#rgb` / `#rrggbb`) into [r, g, b]; null if unparseable. */
function hexToRgb(hex: string): [number, number, number] | null {
  const match = /^#?([0-9a-f]{6})$/i.exec(hex.trim());
  if (!match) return null;
  const n = parseInt(match[1], 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
}

/**
 * Index of the swatch closest to `hex` (by squared RGB distance), or -1 when
 * the value is not a parseable hex color. Used to keep the selection tick
 * visible for colors that are close to — but not exactly — a swatch (e.g.
 * seeded subject colors), so the picker never looks "unselected".
 */
function nearestSwatchIndex(hex: string): number {
  const rgb = hexToRgb(hex);
  if (!rgb) return -1;
  let best = -1;
  let bestDistance = Infinity;
  COLORS.forEach((swatch, index) => {
    const swatchRgb = hexToRgb(swatch.value);
    if (!swatchRgb) return;
    const distance =
      (swatchRgb[0] - rgb[0]) ** 2 + (swatchRgb[1] - rgb[1]) ** 2 + (swatchRgb[2] - rgb[2]) ** 2;
    if (distance < bestDistance) {
      bestDistance = distance;
      best = index;
    }
  });
  return best;
}

const ColorPicker = ({ color, onColorChange }: ColorPickerProps) => {
  // Exact match first (case-insensitive), otherwise tick the nearest swatch.
  const exactIndex = COLORS.findIndex(
    (swatch) => swatch.value.toLowerCase() === color.toLowerCase(),
  );
  const selectedIndex = exactIndex >= 0 ? exactIndex : nearestSwatchIndex(color);

  return (
    <div className={styles.colorPicker}>
      {COLORS.map((c, index) => (
        <div
          key={c.value}
          className={`${styles.colorOption} ${index === selectedIndex ? styles.selected : ''}`}
          style={{ background: c.value }}
          onClick={() => onColorChange(c.value)}
          title={c.name}
        >
          {index === selectedIndex && (
            <svg
              className={styles.checkmarkSvg}
              viewBox="0 0 24 24"
              fill="none"
              xmlns="http://www.w3.org/2000/svg"
            >
              <path
                d="M5 13l4 4L19 7"
                stroke="#1e293b"
                strokeWidth="4"
                strokeLinecap="round"
                strokeLinejoin="round"
                opacity="0.3"
              />
              <path
                d="M5 13l4 4L19 7"
                stroke="white"
                strokeWidth="2.5"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
          )}
        </div>
      ))}
    </div>
  );
};

export default ColorPicker;

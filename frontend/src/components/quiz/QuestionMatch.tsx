/**
 * QuestionMatch - the interactive UI for a MATCH question: two sets of items
 * (Set A on the left, Set B on the right) that the student connects by clicking
 * an item from one set and then its partner from the other. Matched pairs are
 * highlighted and joined by a connecting line. Pure UI: the pairs live in the
 * host matches map (owned by useTakeQuiz), so this component only renders and
 * reports clicks.
 */
import { useLayoutEffect, useRef, useState } from 'react';
import styles from './QuestionMatch.module.css';

interface QuestionMatchProps {
  lefts: string[];
  rights: string[];
  /** left text -> the right text it is paired with. */
  matches: Record<string, string>;
  onMatch: (left: string, right: string) => void;
  onUnmatch: (left: string) => void;
}

interface Line {
  key: string;
  x1: number;
  y1: number;
  x2: number;
  y2: number;
}

export default function QuestionMatch({
  lefts,
  rights,
  matches,
  onMatch,
  onUnmatch,
}: QuestionMatchProps) {
  // The currently-selected item, tagged with which set it's in — so the first click
  // can be on Set A *or* Set B. Whichever two items you connect, the pair is recorded
  // in canonical (left, right) order below.
  const [selected, setSelected] = useState<{ side: 'left' | 'right'; value: string } | null>(null);
  const boxRef = useRef<HTMLDivElement>(null);
  const leftRefs = useRef<Record<string, HTMLButtonElement | null>>({});
  const rightRefs = useRef<Record<string, HTMLButtonElement | null>>({});
  const [lines, setLines] = useState<Line[]>([]);
  const [size, setSize] = useState({ w: 0, h: 0 });

  // Re-measure the connecting lines whenever the pairs or the layout change.
  useLayoutEffect(() => {
    const measure = () => {
      const box = boxRef.current;
      if (box === null) return;
      const base = box.getBoundingClientRect();
      const next: Line[] = [];
      for (const [left, right] of Object.entries(matches)) {
        const l = leftRefs.current[left];
        const r = rightRefs.current[right];
        if (l === null || r === null) continue;
        const lr = l.getBoundingClientRect();
        const rr = r.getBoundingClientRect();
        next.push({
          key: left,
          x1: lr.right - base.left,
          y1: lr.top + lr.height / 2 - base.top,
          x2: rr.left - base.left,
          y2: rr.top + rr.height / 2 - base.top,
        });
      }
      setLines(next);
      setSize({ w: base.width, h: base.height });
    };
    measure();
    if (typeof ResizeObserver === 'function' && boxRef.current !== null) {
      const ro = new ResizeObserver(measure);
      ro.observe(boxRef.current);
      return () => ro.disconnect();
    }
  }, [matches]);

  // The Set A (left) item currently paired with a given right item, if any.
  const leftPartnerOf = (right: string): string | undefined =>
    Object.keys(matches).find((left) => matches[left] === right);

  const handleLeftClick = (left: string) => {
    if (matches[left] !== undefined) {
      // Already paired: clicking it again unlinks it so it can be re-paired.
      onUnmatch(left);
      setSelected(null);
      return;
    }
    if (selected === null || selected.side === 'left') {
      // No selection, or picking another Set A item: (re)select — or toggle off the same one.
      setSelected(selected && selected.value === left ? null : { side: 'left', value: left });
      return;
    }
    // A Set B item is selected: pair them — this is the left, the selection is the right.
    onMatch(left, selected.value);
    setSelected(null);
  };

  const handleRightClick = (right: string) => {
    const partner = leftPartnerOf(right);
    if (partner !== undefined) {
      // Already paired: clicking it again unlinks it — you can break a pair from either side.
      onUnmatch(partner);
      setSelected(null);
      return;
    }
    if (selected === null || selected.side === 'right') {
      // No selection, or picking another Set B item: (re)select — or toggle off the same one.
      setSelected(selected && selected.value === right ? null : { side: 'right', value: right });
      return;
    }
    // A Set A item is selected: pair them — the selection is the left, this is the right.
    onMatch(selected.value, right);
    setSelected(null);
  };

  const leftClass = (left: string) => {
    if (matches[left] !== undefined) return styles.chip + ' ' + styles.matched;
    if (selected?.side === 'left' && selected.value === left)
      return styles.chip + ' ' + styles.selected;
    return styles.chip;
  };

  const rightClass = (right: string) => {
    if (leftPartnerOf(right) !== undefined) return styles.chip + ' ' + styles.matched;
    if (selected?.side === 'right' && selected.value === right)
      return styles.chip + ' ' + styles.selected;
    return styles.chip;
  };

  return (
    <div ref={boxRef} className={styles.wrap}>
      <svg className={styles.svg} width={size.w} height={size.h} aria-hidden="true">
        {lines.map((l) => (
          <line key={l.key} x1={l.x1} y1={l.y1} x2={l.x2} y2={l.y2} className={styles.line} />
        ))}
      </svg>
      <div className={styles.cols}>
        <div className={styles.col}>
          <p className={styles.colHead}>Set A</p>
          {lefts.map((left) => (
            <button
              key={left}
              type="button"
              ref={(el) => {
                leftRefs.current[left] = el;
              }}
              className={leftClass(left)}
              onClick={() => handleLeftClick(left)}
            >
              {left}
            </button>
          ))}
        </div>
        <div className={styles.col}>
          <p className={styles.colHead}>Set B</p>
          {rights.map((right) => (
            <button
              key={right}
              type="button"
              ref={(el) => {
                rightRefs.current[right] = el;
              }}
              className={rightClass(right)}
              onClick={() => handleRightClick(right)}
            >
              {right}
            </button>
          ))}
        </div>
      </div>
      <p className={styles.hint}>Click an item from one set, then its partner from the other.</p>
    </div>
  );
}

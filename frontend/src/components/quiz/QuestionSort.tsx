/**
 * QuestionSort - the interactive UI for a SORT question: a stack of cards plus a set of
 * target areas; the student places each card into its correct area (one area can hold
 * several cards). Pure UI: the placements live in the host map (owned by `useTakeQuiz`),
 * so this component only renders and reports moves.
 *
 * Two ways to move a card, so it works with a mouse or a touch device:
 *   - drag and drop: drag a card from the stack onto an area, between areas, or back to
 *     the stack;
 *   - click to place: click a card, then the area it goes into; click a placed card to
 *     send it back to the stack (like breaking a MATCH pair).
 */
import { useState } from 'react';
import type { DragEvent } from 'react';
import styles from './QuestionSort.module.css';

/** The DataTransfer MIME key a dragged card exposes (payload: the card text). */
const DRAG_MIME = 'application/x-sort-card';

interface QuestionSortProps {
  cards: string[];
  areas: string[];
  /** card text -> the area it is currently placed in. */
  placements: Record<string, string>;
  onPlace: (card: string, area: string) => void;
  onUnplace: (card: string) => void;
}

export default function QuestionSort({
  cards,
  areas,
  placements,
  onPlace,
  onUnplace,
}: QuestionSortProps) {
  // The currently-selected tray card (click-to-place). Selection is always a tray card —
  // clicking a placed card acts immediately (returns it to the stack).
  const [selected, setSelected] = useState<string | null>(null);

  const trayCards = cards.filter((card) => placements[card] === undefined);
  const cardsIn = (area: string) => cards.filter((card) => placements[card] === area);

  // Drag sources: the card's text rides on a custom MIME key, so a media drag from the
  // rest of the app can never be mistaken for a card (and vice versa).
  const startDrag = (card: string) => (e: DragEvent<HTMLButtonElement>) => {
    e.dataTransfer.setData(DRAG_MIME, card);
    e.dataTransfer.effectAllowed = 'move';
  };

  // A drop zone only accepts drags that carry a card.
  const acceptsCard = (e: DragEvent<HTMLDivElement>) => e.dataTransfer.types.includes(DRAG_MIME);

  const dropCard = (apply: (card: string) => void) => (e: DragEvent<HTMLDivElement>) => {
    if (!acceptsCard(e)) return;
    e.preventDefault();
    const card = e.dataTransfer.getData(DRAG_MIME);
    if (card !== '') apply(card);
    setSelected(null);
  };

  const handleCardClick = (card: string) => {
    if (placements[card] !== undefined) {
      // A placed card: clicking it returns it to the stack, no matter what was selected.
      onUnplace(card);
      setSelected(null);
      return;
    }
    // A tray card: (re)select it — or toggle off the same one.
    setSelected(selected === card ? null : card);
  };

  const handleAreaClick = (area: string) => {
    if (selected === null) return;
    onPlace(selected, area);
    setSelected(null);
  };

  const cardClass = (card: string) => {
    if (placements[card] !== undefined) return styles.card + ' ' + styles.placed;
    if (selected === card) return styles.card + ' ' + styles.selected;
    return styles.card;
  };

  return (
    <div className={styles.wrap}>
      <div
        className={styles.tray}
        onDragOver={(e) => {
          if (acceptsCard(e)) e.preventDefault();
        }}
        onDrop={dropCard((card) => {
          if (placements[card] !== undefined) onUnplace(card);
        })}
      >
        {trayCards.length === 0 && (
          <p className={styles.trayHint}>All cards placed — drop a card here to take it back</p>
        )}
        {trayCards.map((card) => (
          <button
            key={card}
            type="button"
            draggable
            className={cardClass(card)}
            onClick={() => handleCardClick(card)}
            onDragStart={startDrag(card)}
            aria-label={selected === card ? 'Card selected' : card}
          >
            {card}
          </button>
        ))}
      </div>
      <div className={styles.areas}>
        {areas.map((area) => (
          <div
            key={area}
            className={selected !== null ? styles.area + ' ' + styles.areaReady : styles.area}
            onDragOver={(e) => {
              if (acceptsCard(e)) e.preventDefault();
            }}
            onDrop={dropCard((card) => onPlace(card, area))}
            onClick={() => handleAreaClick(area)}
          >
            <p className={styles.areaHead}>{area}</p>
            {cardsIn(area).map((card) => (
              <button
                key={card}
                type="button"
                draggable
                className={styles.card + ' ' + styles.placed}
                onClick={(e) => {
                  // Don't let the click fall through to the area (it would re-place the card).
                  e.stopPropagation();
                  handleCardClick(card);
                }}
                onDragStart={startDrag(card)}
                aria-label={`Move ${card} back to the stack`}
              >
                {card}
              </button>
            ))}
          </div>
        ))}
      </div>
      <p className={styles.hint}>
        Drag a card into its area — or click a card, then the area it goes into. Several cards can
        share an area; click a placed card (or drop it on the stack) to take it back.
      </p>
    </div>
  );
}

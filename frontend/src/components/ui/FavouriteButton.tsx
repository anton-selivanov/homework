/**
 * The shared favourite toggle: a star (☆ → ★) button on the Post, Occasion,
 * Errand and EditOccasion detail pages. Wraps `IconButton` so it inherits the
 * shared 36px touch target, focus ring and hover — the only thing it
 * centralises is the star glyph + the "Add / Remove from favourites" label
 * logic, which was copy-pasted identically in all four places.
 *
 * (The Favourites *page* uses its own borderless card star — a "remove" action,
 * a different interaction — so it does not use this.)
 */
import IconButton from './IconButton';

interface FavouriteButtonProps {
  /** Whether this entity is currently in the viewer's favourites. */
  isFavourite: boolean;
  /** Toggle this entity's favourite state. */
  onToggle: () => void;
}

export default function FavouriteButton({ isFavourite, onToggle }: FavouriteButtonProps) {
  return (
    <IconButton
      icon={isFavourite ? '\u{2B50}' : '\u{2B50}\uFE0E'}
      label={isFavourite ? 'Remove from favourites' : 'Add to favourites'}
      onClick={onToggle}
    />
  );
}

/**
 * The errand detail top-bar favourite cluster: the personal ★ toggle (editors
 * who enabled favourites) and the admin 🌱 seeder toggle (an ADMIN with an
 * active-editable seeder) — both the shared `ui/` buttons. The feature-flag
 * wiring (`useFavourite` / `useSeederToggle`) stays here so the page stays
 * presentational; each button renders only when its flag is on.
 */
import FavouriteButton from '../ui/FavouriteButton';
import SeederToggleButton from '../ui/SeederToggleButton';
import { useFavourite } from '../../hooks/favourites/useFavourite';
import { useSeederToggle } from '../../hooks/seeders/useSeederToggle';

interface ErrandFavouriteControlsProps {
  errandId: string;
  errandTitle: string;
}

export default function ErrandFavouriteControls({
  errandId,
  errandTitle,
}: ErrandFavouriteControlsProps) {
  const { canFavourite, isFavourite, toggleFavourite } = useFavourite();
  const seederToggle = useSeederToggle('errand');
  return (
    <>
      {canFavourite ? (
        <FavouriteButton
          isFavourite={isFavourite(errandId)}
          onToggle={() => toggleFavourite(errandId)}
        />
      ) : null}
      {seederToggle.canToggle && (
        <SeederToggleButton
          isMember={seederToggle.isMember(errandTitle)}
          onToggle={() => void seederToggle.toggle(String(errandId), errandTitle)}
          seederName={seederToggle.seederName}
          disabled={seederToggle.busy}
        />
      )}
    </>
  );
}

/**
 * Floating action button (mobile). A compact circular "+" button, the primary
 * "create" affordance on small viewports. The label is kept for aria-label
 * only — visually it's just the icon in a circle.
 */
import styles from './Fab.module.css';

interface FabProps {
  onClick: () => void;
  label: string;
  icon?: string;
}

export default function Fab({ onClick, label, icon = '+' }: FabProps) {
  return (
    <button type="button" className={styles.fab} onClick={onClick} aria-label={label}>
      <span className={styles.icon} aria-hidden="true">
        {icon}
      </span>
    </button>
  );
}

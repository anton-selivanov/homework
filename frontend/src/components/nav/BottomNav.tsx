/**
 * Mobile bottom tab bar.
 *
 * Renders the same role-aware items as the desktop `Sidebar` (via the shared
 * `getNavItems`) and derives the active item from the current route. Also
 * carries the logout action. Rendered only on small viewports (see `AppShell`).
 */
import { Link, useLocation } from 'react-router-dom';
import styles from './BottomNav.module.css';
import { useUser } from '../../context/UserContext';
import { useSettings } from '../../context/SettingsContext';
import {
  LOGOUT_NAV_ITEM,
  resolveNavItems,
  SETTINGS_NAV_ITEM,
  isActiveItem,
} from '../../domain/navigation';

export default function BottomNav() {
  const location = useLocation();
  const { role, onLogout } = useUser();
  const { settings } = useSettings();
  // Base (role) items + the personal "Favourites" item when the editor enabled
  // it — resolved in one place (domain/navigation) so it can't drift from the
  // Sidebar.
  const items = resolveNavItems(role, Boolean(settings.favouritePostsEnabled));

  return (
    <nav className={styles.bottomNav} aria-label="Primary">
      {items.map((item) => {
        const active = isActiveItem(item, location.pathname);

        return (
          <Link
            key={item.path}
            to={item.path}
            className={`${styles.item} ${active ? styles.active : ''}`}
            aria-current={active ? 'page' : undefined}
          >
            <span className={styles.icon} aria-hidden="true">
              {item.icon}
            </span>
            <span className={styles.label}>{item.label}</span>
          </Link>
        );
      })}

      <Link
        to={SETTINGS_NAV_ITEM.path}
        className={`${styles.item} ${isActiveItem(SETTINGS_NAV_ITEM, location.pathname) ? styles.active : ''}`}
        aria-label={SETTINGS_NAV_ITEM.label}
      >
        <span className={styles.icon} aria-hidden="true">
          {SETTINGS_NAV_ITEM.icon}
        </span>
        <span className={styles.label}>{SETTINGS_NAV_ITEM.label}</span>
      </Link>

      <button
        type="button"
        className={`${styles.item} ${styles.logoutBtn}`}
        onClick={onLogout}
        aria-label={LOGOUT_NAV_ITEM.label}
      >
        <span className={styles.icon} aria-hidden="true">
          {LOGOUT_NAV_ITEM.icon}
        </span>
        <span className={styles.label}>{LOGOUT_NAV_ITEM.label}</span>
      </button>
    </nav>
  );
}

/**
 * App navigation sidebar.
 *
 * Reads the current user + role from `UserContext` (the single source of
 * truth) rather than receiving them as props — this keeps the prop surface to
 * just the layout concerns (`narrow`, `onToggle`).
 */
import { Link, useLocation } from 'react-router-dom';
import styles from './Sidebar.module.css';
import { useUser } from '../../context/UserContext';
import { useSettings } from '../../context/SettingsContext';
import {
  LOGOUT_NAV_ITEM,
  resolveNavItems,
  SETTINGS_NAV_ITEM,
  isActiveItem,
} from '../../domain/navigation';

interface SidebarProps {
  narrow: boolean;
  onToggle: () => void;
}

export default function Sidebar({ narrow, onToggle }: SidebarProps) {
  const location = useLocation();
  const { user, role, onLogout } = useUser();
  const { settings } = useSettings();
  if (!user) return null;

  // Base (role) items, with the personal "Favourites" item inserted right after
  // Completed when the editor has enabled it in their settings — resolved in
  // one place (domain/navigation) so it can't drift from the BottomNav.
  const navItems = resolveNavItems(role, Boolean(settings.favouritePostsEnabled));

  return (
    <>
      <aside className={`${styles.sidebar} ${narrow ? styles.narrow : ''}`}>
        <div className={styles.header}>
          <Link
            to="/"
            className={`${styles.brand} ${narrow ? styles.brandNarrow : ''}`}
            title="Home"
          >
            <img src="/favicon.svg" alt="Homework" className={styles.logo} />
            {!narrow && <span className={styles.brandName}>Homework</span>}
          </Link>
        </div>

        <nav className={styles.nav}>
          {navItems.map((item) => (
            <Link
              key={item.path}
              to={item.path}
              className={`${styles.navItem} ${isActiveItem(item, location.pathname) ? styles.active : ''}`}
              title={item.label}
            >
              <span className={styles.icon}>{item.icon}</span>
              <span className={`${styles.label} ${narrow ? styles.hidden : ''}`}>{item.label}</span>
            </Link>
          ))}
        </nav>

        <div className={`${styles.footer} ${narrow ? styles.footerNarrow : ''}`}>
          <div className={styles.user}>
            {!narrow && (
              <div className={styles.userInfo}>
                <span className={styles.username}>{user.username}</span>
                <span className={styles.userRole}>{user.role}</span>
                <span className={styles.email}>{user.email}</span>
              </div>
            )}
            {narrow && (
              <span className={`${styles.userRole} ${styles.roleNarrow}`}>
                {user.role.charAt(0)}
              </span>
            )}
          </div>
          <Link
            to={SETTINGS_NAV_ITEM.path}
            className={`${styles.navItem} ${isActiveItem(SETTINGS_NAV_ITEM, location.pathname) ? styles.active : ''}`}
            title={SETTINGS_NAV_ITEM.label}
          >
            <span className={styles.icon}>{SETTINGS_NAV_ITEM.icon}</span>
            <span className={`${styles.label} ${narrow ? styles.hidden : ''}`}>
              {SETTINGS_NAV_ITEM.label}
            </span>
          </Link>
          <button className={styles.navItem} onClick={onLogout} title={LOGOUT_NAV_ITEM.label}>
            <span className={styles.icon}>{LOGOUT_NAV_ITEM.icon}</span>
            <span className={`${styles.label} ${narrow ? styles.hidden : ''}`}>
              {LOGOUT_NAV_ITEM.label}
            </span>
          </button>
          <button
            className={styles.toggleBtn}
            onClick={onToggle}
            title={narrow ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            {narrow ? '\u2192' : '\u2190'}
          </button>
        </div>
      </aside>
    </>
  );
}

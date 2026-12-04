import type { NameDisplay, UserRef } from '../types';

/**
 * The label to show for a staff-user reference, per the viewer's name-display
 * setting: `NICKNAMES` → the nickname (falling back to the username); `USERNAMES`,
 * `DEFAULT`, or unset → the username. (Readers never see pickers — the names they
 * read are already resolved server-side; this is the staff-only picker surface.)
 */
export function staffLabel(
  user: Pick<UserRef, 'username' | 'nickname'>,
  nameDisplay: NameDisplay | null | undefined,
): string {
  if (nameDisplay === 'NICKNAMES' && user.nickname && user.nickname.trim()) {
    return user.nickname.trim();
  }
  return user.username;
}

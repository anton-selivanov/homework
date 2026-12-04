import type { ReactNode } from 'react';
import type { Role } from '../types';
import PostsList from '../pages/PostsList';
import PostDetail from '../pages/PostDetail';
import PostNew from '../pages/PostNew';
import SchedulePage from '../pages/Schedule';
import OccasionDetail from '../pages/OccasionDetail';
import EditOccasion from '../pages/EditOccasion';
import ErrandList from '../pages/ErrandList';
import ErrandDetail from '../pages/ErrandDetail';
import QuizList from '../pages/QuizList';
import QuizDetail from '../pages/QuizDetail';
import QuizNew from '../pages/QuizNew';
import QuizQuestionEdit from '../pages/QuizQuestionEdit';
import QuizTake from '../pages/QuizTake';
import AdminSubjectsPage from '../pages/AdminSubjects';
import EditSubjectPage from '../pages/EditSubject';
import AdminUsersPage from '../pages/AdminUsers';
import EditUserPage from '../pages/EditUser';
import SearchPage from '../pages/Search';
import SettingsPage from '../pages/Settings';
import FavoritesPage from '../pages/Favorites';
import AdminPage from '../pages/Admin';
import AdminLogsPage from '../pages/AdminLogs';
import AdminSeedsPage from '../pages/AdminSeeds';

export interface RouteDef {
  /** Route path (react-router `path`; may contain params like `:id`). */
  path: string;
  /** The page element rendered for the route. */
  element: ReactNode;
  /** Minimum role required (ADMIN ⊃ EDITOR ⊃ READER); absent = any authenticated user. */
  minRole?: Role;
}

/**
 * The app's route table — single source of truth shared by the shell
 * (`components/AppShell`) and the navigation model (`domain/navigation`).
 * Register a page here (and, if it should appear in the menu, in
 * `getNavItems`); `components/routes.test.ts` keeps the two in sync.
 *
 * Listed in logical order (home → content → calendar → settings → errands →
 * quiz → admin); react-router ranks by path specificity, not by array order.
 */
export const routes: RouteDef[] = [
  { path: '/', element: <PostsList /> },
  { path: '/favorites', element: <FavoritesPage /> },
  { path: '/posts/new', element: <PostNew /> },
  { path: '/posts/:id', element: <PostDetail /> },
  { path: '/schedule', element: <SchedulePage /> },
  { path: '/schedule/occasion', element: <OccasionDetail /> },
  { path: '/schedule/edit', element: <EditOccasion /> },
  { path: '/search', element: <SearchPage /> },
  { path: '/settings', element: <SettingsPage /> },
  { path: '/errands', element: <ErrandList />, minRole: 'EDITOR' },
  { path: '/errands/:id', element: <ErrandDetail />, minRole: 'EDITOR' },
  { path: '/quiz', element: <QuizList />, minRole: 'EDITOR' },
  { path: '/quiz/new', element: <QuizNew />, minRole: 'EDITOR' },
  { path: '/quiz/take/:errandId', element: <QuizTake />, minRole: 'EDITOR' },
  { path: '/quiz/:id', element: <QuizDetail />, minRole: 'EDITOR' },
  {
    path: '/quiz/:quizId/question/new',
    element: <QuizQuestionEdit />,
    minRole: 'EDITOR',
  },
  {
    path: '/quiz/:quizId/question/:qid/edit',
    element: <QuizQuestionEdit />,
    minRole: 'EDITOR',
  },
  { path: '/admin', element: <AdminPage />, minRole: 'ADMIN' },
  { path: '/admin/logs', element: <AdminLogsPage />, minRole: 'ADMIN' },
  { path: '/admin/seeds', element: <AdminSeedsPage />, minRole: 'ADMIN' },
  { path: '/admin/subjects', element: <AdminSubjectsPage />, minRole: 'ADMIN' },
  { path: '/admin/subjects/new', element: <EditSubjectPage />, minRole: 'ADMIN' },
  { path: '/admin/subjects/:id', element: <EditSubjectPage />, minRole: 'ADMIN' },
  { path: '/admin/users', element: <AdminUsersPage />, minRole: 'ADMIN' },
  { path: '/admin/users/new', element: <EditUserPage />, minRole: 'ADMIN' },
  { path: '/admin/users/:id', element: <EditUserPage />, minRole: 'ADMIN' },
];

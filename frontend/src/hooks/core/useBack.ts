/**
 * "Back" navigation for detail / create pages: go back through the browser
 * history when there is any (e.g. the user arrived from a list), otherwise fall
 * back to a route (default home `/`).
 *
 * Shared by `PostNew` and `PostDetail` so the two back buttons never
 * drift.
 */
import { useCallback } from 'react';
import { useNavigate } from 'react-router-dom';

export function useBack(fallbackPath = '/'): () => void {
  const navigate = useNavigate();
  return useCallback(() => {
    if (window.history.length > 1) navigate(-1);
    else navigate(fallbackPath);
  }, [navigate, fallbackPath]);
}

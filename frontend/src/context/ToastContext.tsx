/**
 * Lightweight, global toast notifications — the context + hook (no component
 * here; the provider lives in `ToastProvider.tsx` so each file satisfies the
 * `react-refresh/only-export-components` rule, mirroring the
 * `SettingsContext` / `SettingsProvider` split used elsewhere in this app).
 *
 * A toast is a transient, non-blocking, app-wide notice ("Saved", "Favourites
 * limit reached", …). Fire one from anywhere with `useToast().toast(message, kind?)`;
 * it appears in the top-center viewport and auto-dismisses after a few seconds.
 */
import { createContext, useContext } from 'react';

/** The semantic tone of a toast; drives the item's colors (see `Toast.module.css`). */
export type ToastKind = 'info' | 'success' | 'warning' | 'error';

/** One live toast: a stable id (for dismissal), the message, and its tone. */
export interface ToastItem {
  id: number;
  message: string;
  kind: ToastKind;
}

export interface ToastContextValue {
  /** Push a toast. Defaults to the 'info' tone; auto-dismisses shortly after. */
  toast: (message: string, kind?: ToastKind) => void;
}

export const ToastContext = createContext<ToastContextValue | null>(null);

export const useToast = () => {
  const ctx = useContext(ToastContext);
  if (!ctx) throw new Error('useToast must be used within a <ToastProvider>');
  return ctx;
};

/**
 * Owns the toast state (the live list) and renders the fixed top-center
 * viewport of toasts (`ToastViewport` in `components/ui/Toast`).
 *
 * Component-only file — the context + hook live in `ToastContext.tsx` — so it
 * satisfies `react-refresh/only-export-components`.
 */
import { useCallback, useEffect, useRef, useState } from 'react';
import { ToastContext, type ToastItem, type ToastKind } from './ToastContext';
import { ToastViewport } from '../components/ui/Toast';

/** How long a toast stays on screen before it auto-dismisses. */
const TOAST_DURATION_MS = 4000;

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [toasts, setToasts] = useState<ToastItem[]>([]);
  const idRef = useRef(0);
  // Per-toast auto-dismiss timers, keyed by id so dismissal (auto or manual)
  // can cancel the pending timeout.
  const timers = useRef(new Map<number, ReturnType<typeof setTimeout>>());

  const dismiss = useCallback((id: number) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
    const handle = timers.current.get(id);
    if (handle) {
      clearTimeout(handle);
      timers.current.delete(id);
    }
  }, []);

  const toast = useCallback(
    (message: string, kind: ToastKind = 'info') => {
      const id = ++idRef.current;
      setToasts((prev) => [...prev, { id, message, kind }]);
      timers.current.set(
        id,
        setTimeout(() => dismiss(id), TOAST_DURATION_MS),
      );
    },
    [dismiss],
  );

  // Clear any pending auto-dismiss timers if the provider unmounts (e.g. logout).
  useEffect(() => {
    const current = timers.current;
    return () => {
      current.forEach(clearTimeout);
      current.clear();
    };
  }, []);

  return (
    <ToastContext.Provider value={{ toast }}>
      {children}
      <ToastViewport toasts={toasts} onDismiss={dismiss} />
    </ToastContext.Provider>
  );
}

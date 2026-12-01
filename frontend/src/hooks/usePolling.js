import { useEffect, useRef } from 'react';

/**
 * Lightweight polling hook that avoids overlapping requests, pauses when the browser
 * tab is hidden, and cleans up reliably on unmount.
 */
export function usePolling(callback, intervalMs = 4000, enabled = true) {
  const savedCallback = useRef(callback);
  const inFlight = useRef(false);

  useEffect(() => {
    savedCallback.current = callback;
  }, [callback]);

  useEffect(() => {
    if (!enabled || !intervalMs) return undefined;

    let cancelled = false;
    const run = async () => {
      if (cancelled || inFlight.current) return;
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return;
      inFlight.current = true;
      try {
        await savedCallback.current();
      } finally {
        inFlight.current = false;
      }
    };

    const timerId = window.setInterval(run, intervalMs);
    return () => {
      cancelled = true;
      window.clearInterval(timerId);
    };
  }, [intervalMs, enabled]);
}

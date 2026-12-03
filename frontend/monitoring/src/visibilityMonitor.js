/**
 * Monitors browser tab visibility using the first-party Page Visibility API.
 * Emits VISIBILITY_HIDDEN and VISIBILITY_VISIBLE signals with UTC timestamps.
 */
export function createVisibilityMonitor({
  documentRef = typeof document !== "undefined" ? document : null,
  onSignal,
  now = () => new Date().toISOString()
} = {}) {
  if (typeof onSignal !== "function") {
    throw new TypeError("onSignal callback is required");
  }

  let active = false;
  let wasHidden = false;

  const handleVisibilityChange = () => {
    if (!active || !documentRef) {
      return;
    }
    const state = documentRef.visibilityState;
    if (state === "hidden") {
      wasHidden = true;
      onSignal({
        signalType: "VISIBILITY_HIDDEN",
        timestamp: now(),
        metadata: {
          visibilityState: "hidden"
        }
      });
    } else if (state === "visible" && wasHidden) {
      wasHidden = false;
      onSignal({
        signalType: "VISIBILITY_VISIBLE",
        timestamp: now(),
        metadata: {
          visibilityState: "visible"
        }
      });
    }
  };

  return {
    start() {
      if (active || !documentRef) {
        return;
      }
      active = true;
      wasHidden = documentRef.visibilityState === "hidden";
      documentRef.addEventListener("visibilitychange", handleVisibilityChange);
    },

    stop() {
      if (!active || !documentRef) {
        return;
      }
      active = false;
      documentRef.removeEventListener("visibilitychange", handleVisibilityChange);
    },

    isActive() {
      return active;
    }
  };
}

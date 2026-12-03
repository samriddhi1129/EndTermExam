import { createVisibilityMonitor } from "./visibilityMonitor.js";
import { createOverlayMonitor } from "./overlayMonitor.js";
import { createSignalBatcher } from "./signalBatcher.js";
import { MONITORING_NOTICE_CONTENT, createMonitoringNoticeElement } from "./monitoringNotice.js";

export {
  createVisibilityMonitor,
  createOverlayMonitor,
  createSignalBatcher,
  MONITORING_NOTICE_CONTENT,
  createMonitoringNoticeElement
};

/**
 * High-level coordinator combining visibility monitoring, scoped MutationObserver detection,
 * monitoring notice display, and buffered signal batching for an active examination session.
 */
export function createExamIntegrityMonitor({
  sessionId,
  examContainer,
  getAuthToken,
  apiBaseUrl = "",
  documentRef = typeof document !== "undefined" ? document : null,
  windowRef = typeof window !== "undefined" ? window : null,
  MutationObserverClass = typeof MutationObserver !== "undefined" ? MutationObserver : null,
  fetchImpl = typeof fetch !== "undefined" ? fetch.bind(globalThis) : null,
  noticeMountTarget = null,
  onSignalCaptured,
  onFlushSuccess,
  onFlushError,
  options = {}
} = {}) {
  const normalizedBase = apiBaseUrl.replace(/\/+$/, "");
  const endpoint = `${normalizedBase}/api/sessions/${sessionId}/signals`;

  const batcher = createSignalBatcher({
    sessionId,
    endpoint,
    getAuthToken,
    fetchImpl,
    windowRef,
    onFlushSuccess,
    onFlushError,
    options: options.batcher
  });

  const handleSignal = (signal) => {
    const accepted = batcher.enqueue(signal);
    if (accepted && typeof onSignalCaptured === "function") {
      onSignalCaptured(signal);
    }
  };

  const visibilityMonitor = createVisibilityMonitor({
    documentRef,
    onSignal: handleSignal
  });

  const overlayMonitor = createOverlayMonitor({
    examContainer,
    windowRef,
    MutationObserverClass,
    onSignal: handleSignal,
    options: options.overlay
  });

  let mountedNotice = null;

  return {
    noticeContent: MONITORING_NOTICE_CONTENT,

    start() {
      if (noticeMountTarget && documentRef && !mountedNotice) {
        mountedNotice = createMonitoringNoticeElement(documentRef, options.notice);
        noticeMountTarget.appendChild(mountedNotice);
      }
      batcher.start();
      visibilityMonitor.start();
      overlayMonitor.start();
    },

    async stop({ flushRemaining = true } = {}) {
      visibilityMonitor.stop();
      overlayMonitor.stop();
      await batcher.stop({ flushRemaining });
      if (mountedNotice && mountedNotice.parentNode) {
        mountedNotice.parentNode.removeChild(mountedNotice);
        mountedNotice = null;
      }
    },

    flush(opts) {
      return batcher.flush(opts);
    },

    getStats() {
      return {
        ...batcher.getStats(),
        visibilityActive: visibilityMonitor.isActive(),
        overlayActive: overlayMonitor.isActive()
      };
    }
  };
}

const DEFAULT_BENIGN_ROLES = new Set(["timer", "progress", "question", "navigation", "notice"]);
const DEFAULT_BENIGN_CLASSES = [
  "exam-timer",
  "exam-progress",
  "progress-bar",
  "question-text",
  "exam-question",
  "exam-status"
];

/**
 * Monitors only the designated examContainer element using MutationObserver to detect
 * unexpected overlay elements or suspicious DOM injections while filtering benign updates.
 */
export function createOverlayMonitor({
  examContainer,
  windowRef = typeof window !== "undefined" ? window : null,
  MutationObserverClass = typeof MutationObserver !== "undefined" ? MutationObserver : null,
  onSignal,
  nowMs = () => Date.now(),
  nowIso = () => new Date().toISOString(),
  options = {}
} = {}) {
  if (!examContainer) {
    throw new TypeError("examContainer element is required");
  }
  if (typeof onSignal !== "function") {
    throw new TypeError("onSignal callback is required");
  }

  const highZIndexThreshold = options.highZIndexThreshold ?? 1000;
  const fullscreenCoverageThreshold = options.fullscreenCoverageThreshold ?? 0.5;
  const minOverlaySizePx = options.minOverlaySizePx ?? 24;
  const dedupWindowMs = options.dedupWindowMs ?? 5000;
  const monitorUiAttr = options.monitorUiAttribute ?? "data-overlay-monitor-ui";
  const benignClasses = new Set([...DEFAULT_BENIGN_CLASSES, ...(options.benignClasses ?? [])]);

  let observer = null;
  let active = false;
  const reportedElements = new WeakMap();

  function isMonitoringUiNode(node) {
    let curr = node;
    while (curr && curr !== examContainer.parentNode) {
      if (typeof curr.getAttribute === "function" && curr.getAttribute(monitorUiAttr) === "true") {
        return true;
      }
      curr = curr.parentNode;
    }
    return false;
  }

  function hasBenignClassOrRole(el) {
    if (typeof el.getAttribute === "function") {
      if (el.getAttribute("data-exam-benign") === "true") {
        return true;
      }
      const role = el.getAttribute("data-exam-role");
      if (role && DEFAULT_BENIGN_ROLES.has(role)) {
        return true;
      }
    }
    if (el.classList && typeof el.classList.contains === "function") {
      for (const cls of benignClasses) {
        if (el.classList.contains(cls)) {
          return true;
        }
      }
    }
    return false;
  }

  function getComputedStyleSafe(el) {
    if (windowRef && typeof windowRef.getComputedStyle === "function") {
      return windowRef.getComputedStyle(el);
    }
    return el.style ?? {};
  }

  function getRectSafe(el) {
    if (typeof el.getBoundingClientRect === "function") {
      return el.getBoundingClientRect();
    }
    return { width: 0, height: 0 };
  }

  function parseZIndex(rawZ) {
    if (rawZ === undefined || rawZ === null || rawZ === "" || rawZ === "auto") {
      return 0;
    }
    const parsed = Number.parseInt(String(rawZ), 10);
    return Number.isFinite(parsed) ? parsed : 0;
  }

  function computeViewportCoverage(rect, containerRect) {
    const refWidth = Math.max(
      containerRect?.width || 0,
      windowRef?.innerWidth || 0,
      1
    );
    const refHeight = Math.max(
      containerRect?.height || 0,
      windowRef?.innerHeight || 0,
      1
    );
    const elArea = Math.max(0, rect.width || 0) * Math.max(0, rect.height || 0);
    const refArea = refWidth * refHeight;
    return Number(Math.min(1, elArea / refArea).toFixed(3));
  }

  function evaluateElement(el, containerRect) {
    if (!el || el.nodeType !== 1) {
      return null;
    }
    if (el === examContainer || isMonitoringUiNode(el)) {
      return null;
    }

    const tagName = String(el.tagName || "").toUpperCase();
    if (tagName === "IFRAME") {
      return {
        signalType: "SUSPICIOUS_DOM_MUTATION",
        metadata: {
          elementCategory: "unexpected-iframe",
          tagName: "IFRAME"
        }
      };
    }

    const style = getComputedStyleSafe(el);
    if (style.display === "none" || style.visibility === "hidden" || style.opacity === "0") {
      return null;
    }

    const position = String(style.position || "static").toLowerCase();
    const zIndex = parseZIndex(style.zIndex);
    const rect = getRectSafe(el);
    const width = rect.width || 0;
    const height = rect.height || 0;
    const isPositionedOverlay = position === "fixed" || position === "absolute" || position === "sticky";

    // Filter normal text, timer, and progress updates unless styled as an invasive overlay
    if (hasBenignClassOrRole(el) && position !== "fixed" && zIndex < highZIndexThreshold) {
      return null;
    }
    if (!isPositionedOverlay) {
      return null;
    }
    if (width < minOverlaySizePx && height < minOverlaySizePx && zIndex < highZIndexThreshold) {
      return null;
    }

    const coverage = computeViewportCoverage(rect, containerRect);
    const isFullScreen =
      (position === "fixed" || position === "absolute") && coverage >= fullscreenCoverageThreshold;

    if (isFullScreen) {
      return {
        signalType: "UNEXPECTED_OVERLAY",
        metadata: {
          elementCategory: "fullscreen-overlay",
          tagName,
          position,
          zIndex,
          viewportCoverage: coverage
        }
      };
    }

    if (position === "fixed") {
      return {
        signalType: "UNEXPECTED_OVERLAY",
        metadata: {
          elementCategory: "fixed-overlay",
          tagName,
          position,
          zIndex,
          viewportCoverage: coverage
        }
      };
    }

    if (zIndex >= highZIndexThreshold) {
      return {
        signalType: "UNEXPECTED_OVERLAY",
        metadata: {
          elementCategory: "high-z-index-overlay",
          tagName,
          position,
          zIndex,
          viewportCoverage: coverage
        }
      };
    }

    return null;
  }

  function shouldEmitForElement(el, category) {
    const ts = nowMs();
    let seenCategories = reportedElements.get(el);
    if (!seenCategories) {
      seenCategories = new Map();
      reportedElements.set(el, seenCategories);
    }
    const lastEmitted = seenCategories.get(category);
    if (lastEmitted !== undefined && ts - lastEmitted < dedupWindowMs) {
      return false;
    }
    seenCategories.set(category, ts);
    return true;
  }

  function inspectElementAndDescendants(el, containerRect) {
    const finding = evaluateElement(el, containerRect);
    if (finding && shouldEmitForElement(el, finding.metadata.elementCategory)) {
      onSignal({
        signalType: finding.signalType,
        timestamp: nowIso(),
        metadata: finding.metadata
      });
    }
    if (el.children && el.children.length > 0 && !isMonitoringUiNode(el)) {
      for (const child of el.children) {
        inspectElementAndDescendants(child, containerRect);
      }
    }
  }

  function processMutations(mutations) {
    if (!active || !Array.isArray(mutations) || mutations.length === 0) {
      return;
    }
    const containerRect = getRectSafe(examContainer);

    for (const mutation of mutations) {
      if (mutation.type === "characterData") {
        // Benign text updates (timers, question text) are ignored
        continue;
      }

      if (mutation.type === "childList" && mutation.addedNodes) {
        for (const node of mutation.addedNodes) {
          if (node && node.nodeType === 1) {
            inspectElementAndDescendants(node, containerRect);
          }
        }
      } else if (mutation.type === "attributes" && mutation.target && mutation.target.nodeType === 1) {
        const finding = evaluateElement(mutation.target, containerRect);
        if (finding && shouldEmitForElement(mutation.target, finding.metadata.elementCategory)) {
          onSignal({
            signalType: finding.signalType,
            timestamp: nowIso(),
            metadata: finding.metadata
          });
        }
      }
    }
  }

  return {
    start() {
      if (active) {
        return;
      }
      if (!MutationObserverClass) {
        throw new Error("MutationObserver is not available in this environment");
      }
      active = true;
      observer = new MutationObserverClass(processMutations);
      observer.observe(examContainer, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ["style", "class", "hidden"]
      });
    },

    stop() {
      if (!active) {
        return;
      }
      active = false;
      if (observer) {
        observer.disconnect();
        observer = null;
      }
    },

    isActive() {
      return active;
    },

    // Exposed for deterministic testing in non-browser environments
    _processMutations: processMutations
  };
}

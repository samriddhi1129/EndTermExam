import test from "node:test";
import assert from "node:assert/strict";
import {
  createVisibilityMonitor,
  createOverlayMonitor,
  createSignalBatcher,
  createMonitoringNoticeElement,
  MONITORING_NOTICE_CONTENT
} from "../src/index.js";

function createMockDocument(initialVisibility = "visible") {
  const listeners = new Map();
  return {
    visibilityState: initialVisibility,
    addEventListener(type, fn) {
      if (!listeners.has(type)) listeners.set(type, new Set());
      listeners.get(type).add(fn);
    },
    removeEventListener(type, fn) {
      listeners.get(type)?.delete(fn);
    },
    dispatchVisibility(state) {
      this.visibilityState = state;
      for (const fn of listeners.get("visibilitychange") ?? []) {
        fn({ type: "visibilitychange" });
      }
    },
    createElement(tag) {
      const attrs = new Map();
      const children = [];
      return {
        nodeType: 1,
        tagName: tag.toUpperCase(),
        children,
        className: "",
        textContent: "",
        parentNode: null,
        setAttribute(k, v) {
          attrs.set(k, String(v));
        },
        getAttribute(k) {
          return attrs.get(k) ?? null;
        },
        appendChild(child) {
          child.parentNode = this;
          children.push(child);
          return child;
        }
      };
    }
  };
}

function createMockElement({
  tagName = "DIV",
  classes = [],
  attrs = {},
  style = {},
  rect = { width: 100, height: 100 },
  children = [],
  parentNode = null
} = {}) {
  const attrMap = new Map(Object.entries(attrs));
  const classSet = new Set(classes);
  const el = {
    nodeType: 1,
    tagName,
    style,
    children,
    parentNode,
    classList: {
      contains: (c) => classSet.has(c)
    },
    getAttribute: (k) => attrMap.get(k) ?? null,
    setAttribute: (k, v) => attrMap.set(k, String(v)),
    getBoundingClientRect: () => rect
  };
  for (const child of children) {
    child.parentNode = el;
  }
  return el;
}

class FakeMutationObserver {
  constructor(callback) {
    this.callback = callback;
    this.observedTarget = null;
    this.observedOptions = null;
    this.disconnected = false;
  }
  observe(target, options) {
    this.observedTarget = target;
    this.observedOptions = options;
  }
  disconnect() {
    this.disconnected = true;
  }
}

test("visibilityMonitor emits VISIBILITY_HIDDEN and VISIBILITY_VISIBLE transitions", () => {
  const doc = createMockDocument("visible");
  const signals = [];
  const monitor = createVisibilityMonitor({
    documentRef: doc,
    onSignal: (s) => signals.push(s),
    now: () => "2026-12-03T10:00:00.000Z"
  });

  monitor.start();
  doc.dispatchVisibility("hidden");
  doc.dispatchVisibility("visible");
  monitor.stop();
  doc.dispatchVisibility("hidden");

  assert.equal(signals.length, 2);
  assert.equal(signals[0].signalType, "VISIBILITY_HIDDEN");
  assert.equal(signals[0].metadata.visibilityState, "hidden");
  assert.equal(signals[1].signalType, "VISIBILITY_VISIBLE");
  assert.equal(signals[1].metadata.visibilityState, "visible");
});

test("overlayMonitor detects fixed, fullscreen, high z-index overlays and ignores benign DOM updates and self UI", () => {
  const examContainer = createMockElement({
    tagName: "DIV",
    rect: { width: 1000, height: 800 }
  });
  const signals = [];
  let fakeNow = 1000;

  const monitor = createOverlayMonitor({
    examContainer,
    windowRef: {
      innerWidth: 1000,
      innerHeight: 800,
      getComputedStyle: (el) => el.style
    },
    MutationObserverClass: FakeMutationObserver,
    onSignal: (s) => signals.push(s),
    nowMs: () => fakeNow,
    nowIso: () => "2026-12-03T10:00:05.000Z"
  });

  monitor.start();

  // 1. Benign characterData & timer / progress DOM updates must be ignored
  const timerEl = createMockElement({
    tagName: "SPAN",
    classes: ["exam-timer"],
    attrs: { "data-exam-role": "timer" },
    style: { position: "static", zIndex: "1" },
    rect: { width: 80, height: 24 },
    parentNode: examContainer
  });
  const progressBar = createMockElement({
    tagName: "DIV",
    classes: ["exam-progress"],
    attrs: { "data-exam-role": "progress" },
    style: { position: "relative", zIndex: "2" },
    rect: { width: 400, height: 12 },
    parentNode: examContainer
  });
  // 2. Monitoring UI notice must be ignored
  const noticeEl = createMockElement({
    tagName: "ASIDE",
    attrs: { "data-overlay-monitor-ui": "true" },
    style: { position: "fixed", zIndex: "9999" },
    rect: { width: 300, height: 100 },
    parentNode: examContainer
  });

  monitor._processMutations([
    { type: "characterData", target: timerEl },
    { type: "childList", addedNodes: [timerEl, progressBar, noticeEl] },
    { type: "attributes", target: progressBar }
  ]);
  assert.equal(signals.length, 0);

  // 3. Unexpected fixed-position overlay -> UNEXPECTED_OVERLAY
  const fixedOverlay = createMockElement({
    tagName: "DIV",
    style: { position: "fixed", zIndex: "50" },
    rect: { width: 250, height: 120 },
    parentNode: examContainer
  });
  monitor._processMutations([{ type: "childList", addedNodes: [fixedOverlay] }]);
  assert.equal(signals.length, 1);
  assert.equal(signals[0].signalType, "UNEXPECTED_OVERLAY");
  assert.equal(signals[0].metadata.elementCategory, "fixed-overlay");

  // Duplicate mutation for same element within dedup window is suppressed
  monitor._processMutations([{ type: "attributes", target: fixedOverlay }]);
  assert.equal(signals.length, 1);

  // 4. Fullscreen absolute overlay -> UNEXPECTED_OVERLAY (fullscreen-overlay)
  fakeNow += 100;
  const fullscreenOverlay = createMockElement({
    tagName: "DIV",
    style: { position: "absolute", zIndex: "200" },
    rect: { width: 950, height: 750 },
    parentNode: examContainer
  });
  monitor._processMutations([{ type: "childList", addedNodes: [fullscreenOverlay] }]);
  assert.equal(signals.length, 2);
  assert.equal(signals[1].metadata.elementCategory, "fullscreen-overlay");

  // 5. High z-index overlay & unexpected iframe
  const highZOverlay = createMockElement({
    tagName: "DIV",
    style: { position: "absolute", zIndex: "9999" },
    rect: { width: 200, height: 100 },
    parentNode: examContainer
  });
  const injectedIframe = createMockElement({
    tagName: "IFRAME",
    style: { position: "relative" },
    rect: { width: 300, height: 200 },
    parentNode: examContainer
  });
  monitor._processMutations([{ type: "childList", addedNodes: [highZOverlay, injectedIframe] }]);
  assert.equal(signals.length, 4);
  assert.equal(signals[2].metadata.elementCategory, "high-z-index-overlay");
  assert.equal(signals[3].signalType, "SUSPICIOUS_DOM_MUTATION");
  assert.equal(signals[3].metadata.elementCategory, "unexpected-iframe");

  monitor.stop();
});

test("signalBatcher buffers, auto-flushes at maxBatchSize, bounds buffer, retries transient failures, and flushes on stop", async () => {
  let fetchAttempts = 0;
  const postedBatches = [];
  const fetchMock = async (url, init) => {
    fetchAttempts += 1;
    if (fetchAttempts === 1) {
      return { ok: false, status: 503 };
    }
    postedBatches.push({ url, body: JSON.parse(init.body), keepalive: init.keepalive });
    return {
      ok: true,
      status: 201,
      json: async () => ({ success: true })
    };
  };

  let fakeTime = 1000;
  const batcher = createSignalBatcher({
    sessionId: "sess-123",
    endpoint: "/api/sessions/sess-123/signals",
    getAuthToken: () => "jwt-token-123",
    fetchImpl: fetchMock,
    options: {
      maxBatchSize: 2,
      flushIntervalMs: 0,
      maxBufferSize: 3,
      dedupWindowMs: 50,
      maxRetries: 2,
      retryBaseDelayMs: 10,
      nowMs: () => {
        fakeTime += 100;
        return fakeTime;
      }
    }
  });

  batcher.start();
  assert.equal(batcher.enqueue({ signalType: "VISIBILITY_HIDDEN" }), true);
  assert.equal(batcher.getStats().bufferedCount, 1);

  // Second enqueue reaches maxBatchSize=2 and triggers auto-flush with retry
  assert.equal(batcher.enqueue({ signalType: "UNEXPECTED_OVERLAY", metadata: { elementCategory: "fixed-overlay" } }), true);
  await new Promise((r) => setTimeout(r, 80));

  assert.equal(fetchAttempts, 2);
  assert.equal(postedBatches.length, 1);
  assert.equal(postedBatches[0].body.signals.length, 2);
  assert.ok(postedBatches[0].body.batchId);

  // Enqueue 1 more signal and stop() safely flushes remaining signal with keepalive
  batcher.enqueue({ signalType: "VISIBILITY_VISIBLE" });
  await batcher.stop({ flushRemaining: true });
  assert.equal(postedBatches.length, 2);
  assert.equal(postedBatches[1].keepalive, true);
  assert.equal(postedBatches[1].body.signals[0].signalType, "VISIBILITY_VISIBLE");
});

test("signalBatcher deduplicates rapid identical signals and caps buffer growth", async () => {
  let clock = 5000;
  let resolveFetch;
  const pendingFetch = new Promise((resolve) => {
    resolveFetch = resolve;
  });
  const batcher = createSignalBatcher({
    sessionId: "sess-cap",
    endpoint: "/api/sessions/sess-cap/signals",
    getAuthToken: () => "token",
    fetchImpl: () => pendingFetch,
    options: {
      maxBatchSize: 2,
      flushIntervalMs: 0,
      maxBufferSize: 10,
      dedupWindowMs: 1000,
      nowMs: () => clock
    }
  });

  assert.equal(batcher.enqueue({ signalType: "VISIBILITY_HIDDEN" }), true);
  // Same signal within 1000ms window is deduplicated
  assert.equal(batcher.enqueue({ signalType: "VISIBILITY_HIDDEN" }), false);

  // Trigger an in-flight flush on the 2nd item, then enqueue 12 more while flush is pending
  clock += 1500;
  assert.equal(batcher.enqueue({ signalType: "UNEXPECTED_OVERLAY", metadata: { elementCategory: "trigger" } }), true);
  for (let i = 0; i < 12; i += 1) {
    clock += 1500;
    batcher.enqueue({ signalType: "UNEXPECTED_OVERLAY", metadata: { elementCategory: `cat-${i}` } });
  }
  const stats = batcher.getStats();
  assert.equal(stats.bufferedCount, 10);
  assert.equal(stats.droppedCount, 2);

  resolveFetch({ ok: true, status: 201, json: async () => ({ success: true }) });
  await batcher.stop({ flushRemaining: false });
});

test("monitoringNotice renders required disclosure and marks element for observer exclusion", () => {
  const doc = createMockDocument();
  const el = createMonitoringNoticeElement(doc, { className: "notice-box" });

  assert.equal(el.getAttribute("data-overlay-monitor-ui"), "true");
  assert.equal(el.className, "notice-box");
  assert.match(MONITORING_NOTICE_CONTENT.disclaimer, /never constitute/i);
  assert.match(MONITORING_NOTICE_CONTENT.excludedData, /screenshots/i);
});

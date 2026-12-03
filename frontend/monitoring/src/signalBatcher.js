/**
 * In-memory signal batching, duplicate protection, retry handling, and safe termination flush.
 */
export function createSignalBatcher({
  sessionId,
  endpoint,
  getAuthToken,
  fetchImpl = typeof fetch !== "undefined" ? fetch.bind(globalThis) : null,
  windowRef = typeof window !== "undefined" ? window : null,
  onFlushSuccess,
  onFlushError,
  options = {}
} = {}) {
  if (!sessionId) {
    throw new TypeError("sessionId is required");
  }
  if (!endpoint) {
    throw new TypeError("endpoint URL is required");
  }
  if (typeof getAuthToken !== "function") {
    throw new TypeError("getAuthToken callback is required");
  }
  if (typeof fetchImpl !== "function") {
    throw new TypeError("fetch implementation is required");
  }

  const maxBatchSize = Math.min(Math.max(options.maxBatchSize ?? 10, 1), 50);
  const flushIntervalMs = options.flushIntervalMs ?? 5000;
  const maxBufferSize = Math.max(options.maxBufferSize ?? 100, maxBatchSize);
  const dedupWindowMs = options.dedupWindowMs ?? 2000;
  const maxRetries = Math.max(options.maxRetries ?? 3, 0);
  const retryBaseDelayMs = Math.max(options.retryBaseDelayMs ?? 1000, 10);
  const nowMs = options.nowMs ?? (() => Date.now());
  const setTimeoutFn = options.setTimeoutFn ?? ((fn, ms) => setTimeout(fn, ms));
  const setIntervalFn = options.setIntervalFn ?? ((fn, ms) => setInterval(fn, ms));
  const clearIntervalFn = options.clearIntervalFn ?? ((id) => clearInterval(id));

  let buffer = [];
  let timerId = null;
  let started = false;
  let flushing = false;
  let seqCounter = 0;
  let droppedCount = 0;
  const recentSignalTimestamps = new Map();

  function generateId(prefix) {
    seqCounter += 1;
    if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
      return `${prefix}-${crypto.randomUUID()}`;
    }
    return `${prefix}-${nowMs()}-${seqCounter}`;
  }

  function sanitizeMetadata(metadata) {
    if (!metadata || typeof metadata !== "object") {
      return {};
    }
    const clean = {};
    for (const [k, v] of Object.entries(metadata)) {
      if (v !== undefined) {
        clean[k] = v;
      }
    }
    return clean;
  }

  function isDuplicateInWindow(signal) {
    const category = signal.metadata?.elementCategory ?? "";
    const dedupKey = `${signal.signalType}|${category}`;
    const currentMs = nowMs();
    const lastMs = recentSignalTimestamps.get(dedupKey);
    if (lastMs !== undefined && currentMs - lastMs < dedupWindowMs) {
      return true;
    }
    recentSignalTimestamps.set(dedupKey, currentMs);
    return false;
  }

  function enqueue(rawSignal) {
    if (!rawSignal || !rawSignal.signalType) {
      return false;
    }

    if (isDuplicateInWindow(rawSignal)) {
      return false;
    }

    const entry = {
      clientEventId: rawSignal.clientEventId || generateId("evt"),
      signalType: rawSignal.signalType,
      timestamp: rawSignal.timestamp || new Date(nowMs()).toISOString(),
      metadata: sanitizeMetadata(rawSignal.metadata)
    };

    if (buffer.length >= maxBufferSize) {
      // Prevent unbounded memory growth by dropping the oldest queued signal
      buffer.shift();
      droppedCount += 1;
    }

    buffer.push(entry);

    if (buffer.length >= maxBatchSize) {
      void flush();
    }
    return true;
  }

  async function sendWithRetry(batchId, signals, { keepalive = false } = {}) {
    const token = await getAuthToken();
    const headers = {
      "Content-Type": "application/json"
    };
    if (token) {
      headers.Authorization = token.startsWith("Bearer ") ? token : `Bearer ${token}`;
    }

    const payload = JSON.stringify({
      batchId,
      signals
    });

    let lastError = null;
    for (let attempt = 0; attempt <= maxRetries; attempt += 1) {
      try {
        const response = await fetchImpl(endpoint, {
          method: "POST",
          headers,
          body: payload,
          keepalive
        });

        if (response.ok) {
          const data = typeof response.json === "function" ? await response.json() : null;
          if (typeof onFlushSuccess === "function") {
            onFlushSuccess(data, { batchId, count: signals.length });
          }
          return data;
        }

        const retryableStatus = response.status >= 500 || response.status === 429;
        lastError = new Error(`Signal batch submission failed with status ${response.status}`);
        lastError.status = response.status;
        if (!retryableStatus) {
          throw lastError;
        }
      } catch (err) {
        lastError = err;
        if (err && typeof err.status === "number" && err.status >= 400 && err.status < 500 && err.status !== 429) {
          throw err;
        }
      }

      if (attempt < maxRetries) {
        const delayMs = retryBaseDelayMs * (2 ** attempt);
        await new Promise((resolve) => setTimeoutFn(resolve, delayMs));
      }
    }

    throw lastError || new Error("Signal batch submission failed");
  }

  async function flush({ keepalive = false } = {}) {
    if (flushing || buffer.length === 0) {
      return null;
    }
    flushing = true;
    const batch = buffer.splice(0, maxBatchSize);
    const batchId = generateId("batch");

    try {
      return await sendWithRetry(batchId, batch, { keepalive });
    } catch (err) {
      // Re-queue transient failures up to maxBufferSize without unbounded growth
      const retryable = !err?.status || err.status >= 500 || err.status === 429;
      if (retryable) {
        const availableCapacity = Math.max(0, maxBufferSize - buffer.length);
        if (availableCapacity > 0) {
          const toRequeue = batch.slice(0, availableCapacity);
          buffer = [...toRequeue, ...buffer];
        }
      }
      if (typeof onFlushError === "function") {
        onFlushError(err, { batchId, count: batch.length });
      }
      return null;
    } finally {
      flushing = false;
      if (buffer.length >= maxBatchSize && started) {
        void flush();
      }
    }
  }

  const handlePageHide = () => {
    void flush({ keepalive: true });
  };

  function start() {
    if (started) {
      return;
    }
    started = true;
    if (flushIntervalMs > 0) {
      timerId = setIntervalFn(() => {
        void flush();
      }, flushIntervalMs);
    }
    if (windowRef && typeof windowRef.addEventListener === "function") {
      windowRef.addEventListener("pagehide", handlePageHide);
    }
  }

  async function stop({ flushRemaining = true } = {}) {
    if (timerId !== null) {
      clearIntervalFn(timerId);
      timerId = null;
    }
    started = false;
    if (windowRef && typeof windowRef.removeEventListener === "function") {
      windowRef.removeEventListener("pagehide", handlePageHide);
    }
    if (flushRemaining && buffer.length > 0) {
      await flush({ keepalive: true });
    }
  }

  function getStats() {
    return {
      sessionId,
      bufferedCount: buffer.length,
      droppedCount,
      flushing,
      started
    };
  }

  return {
    enqueue,
    flush,
    start,
    stop,
    getStats
  };
}

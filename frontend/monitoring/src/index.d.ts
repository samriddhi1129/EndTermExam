export type FirstPartySignalType =
  | "VISIBILITY_HIDDEN"
  | "VISIBILITY_VISIBLE"
  | "UNEXPECTED_OVERLAY"
  | "SUSPICIOUS_DOM_MUTATION"
  | "BENIGN_DOM_UPDATE";

export interface CapturedSignal {
  clientEventId?: string;
  signalType: FirstPartySignalType;
  timestamp: string;
  metadata: Record<string, string | number | boolean>;
}

export interface MonitoringNoticeContent {
  readonly title: string;
  readonly collectedSignals: readonly string[];
  readonly excludedData: string;
  readonly purpose: string;
  readonly proctorReviewNotice: string;
  readonly disclaimer: string;
}

export const MONITORING_NOTICE_CONTENT: MonitoringNoticeContent;

export function createMonitoringNoticeElement(
  documentRef?: Document | null,
  options?: { className?: string }
): HTMLElement;

export interface VisibilityMonitor {
  start(): void;
  stop(): void;
  isActive(): boolean;
}

export function createVisibilityMonitor(params: {
  documentRef?: Document | null;
  onSignal: (signal: CapturedSignal) => void;
  now?: () => string;
}): VisibilityMonitor;

export interface OverlayMonitor {
  start(): void;
  stop(): void;
  isActive(): boolean;
}

export function createOverlayMonitor(params: {
  examContainer: Element;
  windowRef?: Window | null;
  MutationObserverClass?: typeof MutationObserver | null;
  onSignal: (signal: CapturedSignal) => void;
  options?: {
    highZIndexThreshold?: number;
    fullscreenCoverageThreshold?: number;
    minOverlaySizePx?: number;
    dedupWindowMs?: number;
    monitorUiAttribute?: string;
    benignClasses?: string[];
  };
}): OverlayMonitor;

export interface SignalBatcher {
  enqueue(signal: CapturedSignal): boolean;
  flush(options?: { keepalive?: boolean }): Promise<unknown>;
  start(): void;
  stop(options?: { flushRemaining?: boolean }): Promise<void>;
  getStats(): {
    sessionId: string;
    bufferedCount: number;
    droppedCount: number;
    flushing: boolean;
    started: boolean;
  };
}

export function createSignalBatcher(params: {
  sessionId: string;
  endpoint: string;
  getAuthToken: () => string | null | Promise<string | null>;
  fetchImpl?: typeof fetch;
  windowRef?: Window | null;
  onFlushSuccess?: (response: unknown, meta: { batchId: string; count: number }) => void;
  onFlushError?: (error: unknown, meta: { batchId: string; count: number }) => void;
  options?: {
    maxBatchSize?: number;
    flushIntervalMs?: number;
    maxBufferSize?: number;
    dedupWindowMs?: number;
    maxRetries?: number;
    retryBaseDelayMs?: number;
  };
}): SignalBatcher;

export interface ExamIntegrityMonitor {
  readonly noticeContent: MonitoringNoticeContent;
  start(): void;
  stop(options?: { flushRemaining?: boolean }): Promise<void>;
  flush(options?: { keepalive?: boolean }): Promise<unknown>;
  getStats(): {
    sessionId: string;
    bufferedCount: number;
    droppedCount: number;
    flushing: boolean;
    started: boolean;
    visibilityActive: boolean;
    overlayActive: boolean;
  };
}

export function createExamIntegrityMonitor(params: {
  sessionId: string;
  examContainer: Element;
  getAuthToken: () => string | null | Promise<string | null>;
  apiBaseUrl?: string;
  documentRef?: Document | null;
  windowRef?: Window | null;
  MutationObserverClass?: typeof MutationObserver | null;
  fetchImpl?: typeof fetch;
  noticeMountTarget?: Element | null;
  onSignalCaptured?: (signal: CapturedSignal) => void;
  onFlushSuccess?: (response: unknown, meta: { batchId: string; count: number }) => void;
  onFlushError?: (error: unknown, meta: { batchId: string; count: number }) => void;
  options?: {
    batcher?: Parameters<typeof createSignalBatcher>[0]["options"];
    overlay?: Parameters<typeof createOverlayMonitor>[0]["options"];
    notice?: { className?: string };
  };
}): ExamIntegrityMonitor;

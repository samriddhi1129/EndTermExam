/**
 * Transparent monitoring notice describing first-party signals collected during the demo exam.
 */
export const MONITORING_NOTICE_CONTENT = Object.freeze({
  title: "Controlled Examination Integrity Notice",
  collectedSignals: Object.freeze([
    "Tab visibility transitions (when the exam tab becomes hidden or visible again).",
    "Unexpected overlay elements or structural DOM anomalies injected inside the examination container."
  ]),
  excludedData:
    "This platform does NOT collect screenshots, keystrokes, clipboard contents, browsing history, operating-system details, or browser extension lists.",
  purpose:
    "These first-party page-integrity signals help preserve a fair demonstration examination environment.",
  proctorReviewNotice:
    "Authorized proctors assigned to this examination may review generated signal timelines and review cues.",
  disclaimer:
    "Automated detection signals and severity scores are human-review cues only and never constitute a determination of misconduct."
});

/**
 * Builds a DOM element displaying the required monitoring notice.
 * Marked with data-overlay-monitor-ui="true" so the MutationObserver ignores it.
 */
export function createMonitoringNoticeElement(
  documentRef = typeof document !== "undefined" ? document : null,
  options = {}
) {
  if (!documentRef || typeof documentRef.createElement !== "function") {
    throw new TypeError("A valid document object is required to render the monitoring notice");
  }

  const container = documentRef.createElement("aside");
  container.setAttribute("data-overlay-monitor-ui", "true");
  container.setAttribute("role", "note");
  container.setAttribute("aria-label", MONITORING_NOTICE_CONTENT.title);
  if (options.className) {
    container.className = options.className;
  }

  const heading = documentRef.createElement("strong");
  heading.textContent = MONITORING_NOTICE_CONTENT.title;

  const list = documentRef.createElement("ul");
  for (const item of MONITORING_NOTICE_CONTENT.collectedSignals) {
    const li = documentRef.createElement("li");
    li.textContent = item;
    list.appendChild(li);
  }

  const purposeP = documentRef.createElement("p");
  purposeP.textContent = `${MONITORING_NOTICE_CONTENT.purpose} ${MONITORING_NOTICE_CONTENT.proctorReviewNotice}`;

  const privacyP = documentRef.createElement("p");
  privacyP.textContent = MONITORING_NOTICE_CONTENT.excludedData;

  const disclaimerP = documentRef.createElement("p");
  disclaimerP.textContent = MONITORING_NOTICE_CONTENT.disclaimer;

  container.appendChild(heading);
  container.appendChild(list);
  container.appendChild(purposeP);
  container.appendChild(privacyP);
  container.appendChild(disclaimerP);

  return container;
}

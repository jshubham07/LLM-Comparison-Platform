import { appendChunk, setCardTimings, showComparison, updateStatus } from "./ui.js";

export function applyComparisonEvent(event) {
  switch (event.eventType) {
    case "RUN_STARTED":
      break;
    case "MODEL_STARTED":
      updateStatus(event.modelId, "RUNNING");
      break;
    case "MODEL_CHUNK":
      updateStatus(event.modelId, "STREAMING");
      appendChunk(event.modelId, event.chunk);
      setCardTimings(event);
      break;
    case "MODEL_COMPLETED":
      updateStatus(event.modelId, "COMPLETED");
      setCardTimings(event);
      break;
    case "MODEL_FAILED":
      updateStatus(event.modelId, event.status || "FAILED", event.error);
      setCardTimings(event);
      break;
    case "RUN_COMPLETED":
      if (event.summary) showComparison(event.summary);
      break;
    default:
      break;
  }
}

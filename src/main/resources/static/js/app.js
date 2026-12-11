import { applyComparisonEvent } from "./comparison.js";
import { consumeComparisonStream } from "./streaming.js";
import {
  beginRun, getModelName, getResponseText, renderModels,
  resetResults, setRuntimeForAll, toast
} from "./ui.js";

const promptInput = document.querySelector("#prompt-input");
const runButton = document.querySelector("#run-button");
const runLabel = document.querySelector(".run-button-label");
const cancelButton = document.querySelector("#cancel-button");
const clearPromptButton = document.querySelector("#clear-prompt-button");
const clearResultsButton = document.querySelector("#clear-results-button");
const newPromptButton = document.querySelector("#new-prompt-button");
const compareAgainButton = document.querySelector("#compare-again-button");
const copyAllButton = document.querySelector("#copy-all-button");
let currentController = null;
let lastPrompt = "";

function updateComposer() {
  const length = promptInput.value.length;
  document.querySelector("#character-count").textContent = `${length.toLocaleString()} / 12,000`;
  runButton.disabled = !promptInput.value.trim() || Boolean(currentController);
}

function setBusy(busy) {
  promptInput.disabled = busy;
  runButton.hidden = busy;
  cancelButton.hidden = !busy;
  runLabel.textContent = busy ? "Running models…" : "Run all models";
  updateComposer();
}

async function loadModels() {
  try {
    const response = await fetch("/api/v1/models", { headers: { Accept: "application/json" } });
    if (!response.ok) throw new Error("Model configuration could not be loaded.");
    const models = await response.json();
    renderModels(models);
    resetResults();
  } catch (error) {
    toast(error.message || "Could not reach MODEL ARENA.");
    document.querySelector("#connection-label").textContent = "API unavailable";
  }
}

async function runComparison(prompt = promptInput.value) {
  if (currentController || !prompt.trim()) return;
  lastPrompt = prompt;
  promptInput.value = prompt;
  updateComposer();
  beginRun(prompt);
  const controller = new AbortController();
  currentController = controller;
  setBusy(true);
  document.querySelector("#live-count").hidden = false;

  try {
    await consumeComparisonStream(prompt, {
      signal: controller.signal,
      onEvent: event => applyComparisonEvent(event)
    });
  } catch (error) {
    if (error.name === "AbortError") {
      setRuntimeForAll("CANCELLED", "Cancelled by you. Partial response text is preserved.");
      document.querySelector("#live-count").hidden = true;
      document.querySelector("#run-caption").textContent = "Run cancelled · partial responses remain available";
      toast("Comparison cancelled. Partial responses are still available.");
    } else {
      setRuntimeForAll("FAILED", "The event stream was interrupted. Partial response text is preserved.");
      toast(error.message || "The comparison connection was interrupted.");
      document.querySelector("#live-count").hidden = true;
      document.querySelector("#run-caption").textContent = "Connection interrupted · partial responses remain available";
    }
  } finally {
    currentController = null;
    setBusy(false);
  }
}

function cancelRun() {
  currentController?.abort();
}

function clearPrompt() {
  if (currentController) return;
  promptInput.value = "";
  updateComposer();
  promptInput.focus();
}

function newPrompt() {
  if (currentController) cancelRun();
  lastPrompt = "";
  promptInput.value = "";
  resetResults();
  updateComposer();
  promptInput.focus();
  document.querySelector("#new-comparison").scrollIntoView({ behavior: "smooth", block: "start" });
}

async function copyText(value, successMessage) {
  if (!value.trim()) { toast("There is no response text to copy yet."); return; }
  try {
    await navigator.clipboard.writeText(value);
    toast(successMessage);
  } catch {
    const temporary = document.createElement("textarea");
    temporary.value = value;
    temporary.setAttribute("readonly", "");
    temporary.style.position = "fixed";
    temporary.style.opacity = "0";
    document.body.append(temporary);
    temporary.select();
    const copied = document.execCommand("copy");
    temporary.remove();
    toast(copied ? successMessage : "Clipboard access is unavailable in this browser.");
  }
}

document.addEventListener("DOMContentLoaded", () => {
  loadModels();
  updateComposer();
});

promptInput.addEventListener("input", updateComposer);
promptInput.addEventListener("keydown", event => {
  if (event.key === "Enter" && (event.ctrlKey || event.metaKey)) {
    event.preventDefault();
    runComparison();
  }
});
runButton.addEventListener("click", () => runComparison());
cancelButton.addEventListener("click", cancelRun);
clearPromptButton.addEventListener("click", clearPrompt);
clearResultsButton.addEventListener("click", () => { if (!currentController) resetResults(); });
newPromptButton.addEventListener("click", newPrompt);
compareAgainButton.addEventListener("click", () => runComparison(lastPrompt || promptInput.value));
document.querySelector("#new-comparison-link").addEventListener("click", newPrompt);
document.querySelectorAll(".example-chip").forEach(button => button.addEventListener("click", () => {
  promptInput.value = button.textContent;
  updateComposer();
  promptInput.focus();
}));
copyAllButton.addEventListener("click", () => {
  const models = [...document.querySelectorAll("#response-grid .response-card")];
  const content = models.map(card => {
    const name = card.querySelector(".response-model-title strong").textContent;
    const answer = card.querySelector(".response-body").innerText.trim();
    return answer ? `## ${name}\n\n${answer}` : null;
  }).filter(Boolean).join("\n\n──────────\n\n");
  copyText(content, "Responses copied.");
});
document.addEventListener("arena:copy-response", event => {
  const text = getResponseText(event.detail.modelId);
  copyText(text, `${getModelName(event.detail.modelId)} response copied.`);
});
const settingsButton = document.querySelector("#settings-button");
const settingsPopover = document.querySelector("#settings-popover");
settingsButton.addEventListener("click", () => {
  const open = settingsPopover.hidden;
  settingsPopover.hidden = !open;
  settingsButton.setAttribute("aria-expanded", String(open));
});
document.addEventListener("click", event => {
  if (!settingsPopover.hidden && !settingsPopover.contains(event.target) && !settingsButton.contains(event.target)) {
    settingsPopover.hidden = true;
    settingsButton.setAttribute("aria-expanded", "false");
  }
});


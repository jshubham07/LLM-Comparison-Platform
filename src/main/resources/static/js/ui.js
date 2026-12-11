const symbols = {
  gemini: { letter: "G", tone: "orange" },
  "gpt-oss": { letter: "GQ", tone: "teal" },
  qwen: { letter: "Q", tone: "outline" },
  deepseek: { letter: "D", tone: "teal" }
};

const statusLabels = {
  WAITING: "Waiting", RUNNING: "Running", STREAMING: "Streaming", COMPLETED: "Completed",
  FAILED: "Failed", NOT_CONFIGURED: "Not configured", DISABLED: "Disabled", CANCELLED: "Cancelled"
};

const statusNodes = new Map();
const responseNodes = new Map();
let modelDefinitions = [];

function symbolFor(id) {
  const info = symbols[id] || { letter: "AI", tone: "teal" };
  const node = document.createElement("span");
  node.className = `model-symbol ${info.tone}`;
  node.setAttribute("aria-hidden", "true");
  node.textContent = info.letter;
  return node;
}

function statusText(availability) {
  return availability === "CONFIGURED" ? "Configured"
    : availability === "DISABLED" ? "Disabled" : "Not configured";
}

function availabilityClass(availability) {
  return availability === "CONFIGURED" ? "configured"
    : availability === "DISABLED" ? "disabled" : "not-configured";
}

function buildStatusCard(model) {
  const card = document.createElement("article");
  card.className = "status-card";
  card.innerHTML = '<div class="status-card-top"><div class="symbol-slot"></div><div class="status-name"><strong></strong><span></span></div><span class="status-pill"></span></div><div class="model-id"></div><div class="status-runtime">Provider reachability is checked when you run a prompt.</div>';
  card.querySelector(".symbol-slot").replaceWith(symbolFor(model.id));
  card.querySelector(".status-name strong").textContent = model.name;
  card.querySelector(".status-name span").textContent = model.provider;
  card.querySelector(".status-pill").textContent = statusText(model.availability);
  card.querySelector(".status-pill").classList.add(availabilityClass(model.availability));
  card.querySelector(".model-id").textContent = model.modelIdentifier;
  card.dataset.modelId = model.id;
  return card;
}

function buildResponseCard(model) {
  const card = document.createElement("article");
  card.className = "response-card status-waiting";
  card.dataset.modelId = model.id;
  card.innerHTML = '<div class="response-card-header"><div class="symbol-slot"></div><div class="response-model-title"><strong></strong><span></span></div><div class="response-status"><i class="response-status-dot"></i><span class="response-status-label">Waiting</span></div></div><div class="card-metrics"><div class="card-metric"><span>First text</span><strong data-metric="first">—</strong></div><div class="card-metric"><span>Total</span><strong data-metric="total">—</strong></div><div class="card-metric"><span>Text order</span><strong data-metric="first-order">—</strong></div><div class="card-metric"><span>Finish order</span><strong data-metric="finish-order">—</strong></div></div><div class="response-body"><span class="response-placeholder">Waiting for this comparison to start.</span></div><div class="response-card-footer"><span class="response-footer-note">No response yet</span><div class="card-footer-actions"><button class="mini-button expand-response" type="button" aria-expanded="false"><svg viewBox="0 0 16 16" aria-hidden="true"><path d="M5 2H2v3M11 2h3v3M2 11v3h3m9-3v3h-3"/></svg><span>Expand</span></button><button class="mini-button copy-response" type="button"><svg viewBox="0 0 16 16" aria-hidden="true"><rect x="5" y="5" width="8" height="9" rx="1.5"/><path d="M10 3V2.5A1.5 1.5 0 0 0 8.5 1h-5A1.5 1.5 0 0 0 2 2.5v8A1.5 1.5 0 0 0 3.5 12H4"/></svg><span>Copy</span></button></div></div>';
  card.querySelector(".symbol-slot").replaceWith(symbolFor(model.id));
  card.querySelector(".response-model-title strong").textContent = model.name;
  card.querySelector(".response-model-title span").textContent = `${model.provider} · ${model.modelIdentifier}`;
  card.querySelector(".copy-response").addEventListener("click", () => {
    document.dispatchEvent(new CustomEvent("arena:copy-response", { detail: { modelId: model.id } }));
  });
  const expand = card.querySelector(".expand-response");
  expand.addEventListener("click", () => {
    const body = card.querySelector(".response-body");
    const expanded = body.classList.toggle("expanded");
    expand.setAttribute("aria-expanded", String(expanded));
    expand.querySelector("span").textContent = expanded ? "Collapse" : "Expand";
  });
  return card;
}

export function renderModels(models) {
  modelDefinitions = models;
  const statusGrid = document.querySelector("#status-grid");
  const responseGrid = document.querySelector("#response-grid");
  statusGrid.replaceChildren();
  responseGrid.replaceChildren();
  statusNodes.clear();
  responseNodes.clear();
  for (const model of models) {
    const statusCard = buildStatusCard(model);
    const responseCard = buildResponseCard(model);
    statusGrid.append(statusCard);
    responseGrid.append(responseCard);
    statusNodes.set(model.id, statusCard);
    responseNodes.set(model.id, responseCard);
  }
  const configured = models.filter(model => model.availability === "CONFIGURED").length;
  const disabled = models.filter(model => model.availability === "DISABLED").length;
  document.querySelector("#connection-label").textContent = `${configured} configured · ${disabled} disabled`;
  document.querySelector(".connection-pill").classList.toggle("ready", configured > 0);
  document.querySelector("#status-aside").textContent = `${configured} configured · ${models.length - configured - disabled} need setup · ${disabled} disabled`;
}

export function resetResults() {
  for (const model of modelDefinitions) {
    const card = responseNodes.get(model.id);
    if (!card) continue;
    card.className = "response-card status-waiting";
    card.querySelector(".response-status-label").textContent = "Waiting";
    card.querySelector(".response-body").replaceChildren(Object.assign(document.createElement("span"), {
      className: "response-placeholder", textContent: "Waiting for this comparison to start."
    }));
    card.querySelector("[data-metric='first']").textContent = "—";
    card.querySelector("[data-metric='total']").textContent = "—";
    card.querySelector("[data-metric='first-order']").textContent = "—";
    card.querySelector("[data-metric='finish-order']").textContent = "—";
    card.querySelector(".response-footer-note").textContent = "No response yet";
    card.querySelector(".response-body").classList.remove("expanded");
    const expand = card.querySelector(".expand-response");
    expand.setAttribute("aria-expanded", "false");
    expand.querySelector("span").textContent = "Expand";
    const statusCard = statusNodes.get(model.id);
    statusCard.querySelector(".status-runtime").textContent = "Provider reachability is checked when you run a prompt.";
  }
  document.querySelector("#response-empty").hidden = false;
  document.querySelector("#comparison").hidden = true;
  document.querySelector("#live-count").hidden = true;
  document.querySelector("#run-caption").textContent = "Your results will appear here";
  document.querySelector("#clear-results-button").disabled = true;
}

export function beginRun(prompt) {
  document.querySelector("#response-empty").hidden = true;
  document.querySelector("#comparison").hidden = true;
  document.querySelector("#live-count").hidden = false;
  document.querySelector("#run-caption").textContent = `Comparing: “${prompt.slice(0, 78)}${prompt.length > 78 ? "…" : ""}”`;
  document.querySelector("#clear-results-button").disabled = false;
  resetCardsToRunState();
}

function resetCardsToRunState() {
  for (const model of modelDefinitions) {
    const card = responseNodes.get(model.id);
    const configured = model.availability === "CONFIGURED";
    const status = model.availability === "DISABLED" ? "DISABLED"
      : configured ? "WAITING" : "NOT_CONFIGURED";
    updateStatus(model.id, status, model.availabilityMessage);
  }
}

export function updateStatus(modelId, status, message = null) {
  const card = responseNodes.get(modelId);
  const statusCard = statusNodes.get(modelId);
  if (!card) return;
  card.className = `response-card status-${String(status || "WAITING").toLowerCase().replaceAll("_", "-")}`;
  card.querySelector(".response-status-label").textContent = statusLabels[status] || status;
  if (message && status !== "RUNNING" && status !== "STREAMING") {
    const body = card.querySelector(".response-body");
    const hasResponse = Boolean(body.textContent.trim()) && !body.querySelector(".response-placeholder");
    if (status === "FAILED" && hasResponse) {
      if (!body.querySelector(".response-error")) {
        const error = document.createElement("div"); error.className = "response-error"; error.textContent = message;
        body.append(document.createElement("br"), error);
      }
    } else if (!hasResponse || status === "NOT_CONFIGURED" || status === "DISABLED") {
      body.replaceChildren(Object.assign(document.createElement("div"), {
        className: status === "FAILED" ? "response-error" : "response-placeholder",
        textContent: message
      }));
    }
  }
  if (statusCard) {
    const health = status === "COMPLETED" ? "Last run: response completed"
      : status === "FAILED" ? "Last run: request failed"
      : status === "NOT_CONFIGURED" ? "Not invoked · configuration required"
      : status === "DISABLED" ? "Not invoked · provider disabled"
      : status === "CANCELLED" ? "Last run: cancelled by user" : null;
    if (health) statusCard.querySelector(".status-runtime").textContent = health;
  }
}

export function appendChunk(modelId, text) {
  const card = responseNodes.get(modelId);
  if (!card || !text) return;
  const body = card.querySelector(".response-body");
  const shouldFollow = body.scrollHeight - body.scrollTop - body.clientHeight < 42;
  if (body.querySelector(".response-placeholder")) body.replaceChildren();
  body.append(document.createTextNode(text));
  if (shouldFollow) body.scrollTop = body.scrollHeight;
  card.querySelector(".response-footer-note").textContent = "Receiving live text";
}

export function setTiming(modelId, field, value) {
  const card = responseNodes.get(modelId);
  if (!card) return;
  const node = card.querySelector(`[data-metric="${field}"]`);
  if (node) node.textContent = value;
}

export function showComparison(summary) {
  const byId = new Map((summary.results || []).map(result => [result.modelId, result]));
  const first = summary.results.find(result => result.modelId === summary.fastestFirstResponseModelId);
  const fastest = summary.results.find(result => result.modelId === summary.fastestCompletionModelId);
  const slowest = summary.results.find(result => result.modelId === summary.slowestCompletionModelId);
  const metricGrid = document.querySelector("#metric-grid");
  metricGrid.replaceChildren();
  const metrics = [
    ["First model to respond", first?.modelName || "No successful text", first?.timeToFirstTextMs == null ? "" : `First text in ${formatDuration(first.timeToFirstTextMs)}`, true],
    ["Last model to finish", slowest?.modelName || "No completed response", slowest?.totalResponseTimeMs == null ? "" : `Finished in ${formatDuration(slowest.totalResponseTimeMs)}`, false],
    ["Fastest first-text time", first ? formatDuration(first.timeToFirstTextMs) : "—", first?.modelName || "No successful response", true],
    ["Fastest total completion", fastest ? formatDuration(fastest.totalResponseTimeMs) : "—", fastest?.modelName || "No successful response", false]
  ];
  for (const [label, value, sub, accent] of metrics) {
    const card = document.createElement("article");
    card.className = "metric-card";
    const labelNode = document.createElement("div"); labelNode.className = "metric-label"; labelNode.textContent = label;
    const valueNode = document.createElement("div"); valueNode.className = `metric-value${accent ? " accent" : ""}`; valueNode.textContent = value;
    const subNode = document.createElement("div"); subNode.className = "metric-sub"; subNode.textContent = sub;
    card.append(labelNode, valueNode, subNode); metricGrid.append(card);
  }
  renderRanking("#first-ranking", summary.firstTextRanking, byId, "timeToFirstTextMs");
  renderRanking("#completion-ranking", summary.completionRanking, byId, "totalResponseTimeMs");
  document.querySelector("#comparison").hidden = false;
  document.querySelector("#live-count").hidden = true;
  document.querySelector("#run-caption").textContent = "The live comparison has finished";
  document.querySelector("#clear-results-button").disabled = false;
}

function renderRanking(selector, ids, byId, timeField) {
  const list = document.querySelector(selector);
  list.replaceChildren();
  if (!ids?.length) {
    const empty = document.createElement("li"); empty.className = "ranking-empty";
    empty.textContent = "No successful responses to rank in this run.";
    list.append(empty); return;
  }
  ids.forEach((id, index) => {
    const result = byId.get(id);
    if (!result) return;
    const row = document.createElement("li"); row.className = "ranking-row";
    const position = document.createElement("span"); position.className = "ranking-position"; position.textContent = `${String(index + 1).padStart(2, "0")}`;
    const name = document.createElement("span"); name.className = "ranking-name"; name.textContent = result.modelName;
    const time = document.createElement("span"); time.className = "ranking-time"; time.textContent = result[timeField] == null ? "—" : formatDuration(result[timeField]);
    row.append(position, name, time); list.append(row);
  });
}

export function formatDuration(ms) {
  if (ms == null || !Number.isFinite(Number(ms))) return "—";
  const value = Number(ms);
  return value < 1000 ? `${value} ms` : `${(value / 1000).toFixed(2)} s`;
}

export function getResponseText(modelId) {
  const card = responseNodes.get(modelId);
  if (!card) return "";
  return card.querySelector(".response-body").innerText.trim();
}

export function getModelName(modelId) {
  return modelDefinitions.find(model => model.id === modelId)?.name || modelId;
}

export function setCardTimings(event) {
  if (event.elapsedMs != null && event.eventType === "MODEL_CHUNK" && event.firstTextOrder != null) {
    const card = responseNodes.get(event.modelId);
    const first = card?.querySelector("[data-metric='first']");
    const order = card?.querySelector("[data-metric='first-order']");
    if (first?.textContent === "—") first.textContent = formatDuration(event.elapsedMs);
    if (order?.textContent === "—") order.textContent = `#${event.firstTextOrder}`;
  }
  if (event.eventType === "MODEL_COMPLETED") {
    setTiming(event.modelId, "total", formatDuration(event.elapsedMs));
    setTiming(event.modelId, "first", event.elapsedMs != null && responseNodes.get(event.modelId)?.querySelector("[data-metric='first']").textContent === "—"
      ? "No text" : responseNodes.get(event.modelId)?.querySelector("[data-metric='first']").textContent);
    if (event.firstTextOrder != null) setTiming(event.modelId, "first-order", `#${event.firstTextOrder}`);
    if (event.completionOrder != null) setTiming(event.modelId, "finish-order", `#${event.completionOrder}`);
    const note = responseNodes.get(event.modelId)?.querySelector(".response-footer-note");
    if (note) note.textContent = `Completed in ${formatDuration(event.elapsedMs)}`;
  }
  if (event.eventType === "MODEL_FAILED" && event.elapsedMs != null && event.status === "FAILED") {
    setTiming(event.modelId, "total", formatDuration(event.elapsedMs));
    const note = responseNodes.get(event.modelId)?.querySelector(".response-footer-note");
    if (note) note.textContent = `Failed after ${formatDuration(event.elapsedMs)}`;
  }
}

export function toast(message) {
  const node = document.querySelector("#toast");
  node.textContent = message;
  node.classList.add("visible");
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => node.classList.remove("visible"), 2300);
}

export function setRuntimeForAll(status, message = null) {
  for (const model of modelDefinitions) {
    const card = responseNodes.get(model.id);
    const current = card?.className.match(/status-([a-z-]+)/)?.[1]?.toUpperCase().replaceAll("-", "_");
    if (["WAITING", "RUNNING", "STREAMING"].includes(current)) updateStatus(model.id, status, message);
  }
}

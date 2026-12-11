export async function consumeComparisonStream(prompt, { signal, onEvent }) {
  const response = await fetch("/api/v1/comparisons/stream", {
    method: "POST",
    headers: { "Content-Type": "application/json", "Accept": "text/event-stream" },
    body: JSON.stringify({ prompt }),
    signal
  });

  if (!response.ok) {
    let message = "The comparison request could not be started.";
    try {
      const error = await response.json();
      if (typeof error.message === "string") message = error.message;
    } catch { /* An empty or non-JSON error body keeps the safe default. */ }
    throw new Error(message);
  }
  if (!response.body) throw new Error("This browser does not support response streaming.");

  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let current = { event: "message", data: [] };

  const dispatch = () => {
    if (!current.data.length) { current = { event: "message", data: [] }; return; }
    const payload = current.data.join("\n");
    try { onEvent(JSON.parse(payload), current.event); }
    finally { current = { event: "message", data: [] }; }
  };

  const parseLine = line => {
    if (line.endsWith("\r")) line = line.slice(0, -1);
    if (line === "") { dispatch(); return; }
    if (line.startsWith(":")) return;
    const colon = line.indexOf(":");
    const field = colon < 0 ? line : line.slice(0, colon);
    let value = colon < 0 ? "" : line.slice(colon + 1);
    if (value.startsWith(" ")) value = value.slice(1);
    if (field === "event") current.event = value;
    if (field === "data") current.data.push(value);
  };

  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    let newline;
    while ((newline = buffer.indexOf("\n")) >= 0) {
      const line = buffer.slice(0, newline);
      buffer = buffer.slice(newline + 1);
      parseLine(line);
    }
  }
  buffer += decoder.decode();
  if (buffer) parseLine(buffer);
  dispatch();
}

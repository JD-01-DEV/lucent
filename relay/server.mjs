import http from "node:http";
import { WebSocketServer } from "ws";

/**
 * Lucent relay — reference implementation.
 *
 * Privacy rules for this service:
 *  - The model API key exists only in server environment variables.
 *  - Request/response bodies and prompts are never logged.
 *  - Responses are marked mock when no upstream key is configured.
 *  - The Live WebSocket path is intentionally mock-only in this scaffold; audio
 *    is accepted and discarded rather than being forwarded to an unverified
 *    preview protocol.
 *  - TLS termination, authentication and rate limiting belong at the edge or
 *    must be added before public deployment. See README.md.
 */

const PORT = Number(process.env.PORT || 8787);
const API_KEY = (process.env.GEMINI_API_KEY || "").trim();
const MODEL = (process.env.GEMINI_MODEL || "gemini-3.5-flash-lite").trim();
const MAX_BODY_BYTES = 512 * 1024;
const UPSTREAM_TIMEOUT_MS = 75_000;

const SYSTEM_PROMPT = [
  "You are Lucent, a privacy-first assistant.",
  "The user opted in to this cloud request. Do not claim access to data you were not given.",
  "Never invent actions you cannot perform. Screen context, images and attachments are not included.",
  "Be concise, practical and transparent when uncertain.",
  "Do not ask for or expose secrets, credentials, or personal identifiers."
].join(" ");

const server = http.createServer(async (req, res) => {
  setCommonHeaders(res);
  if (req.method === "OPTIONS") {
    res.writeHead(204);
    res.end();
    return;
  }

  const url = new URL(req.url || "/", "http://localhost");

  if (req.method === "GET" && url.pathname === "/health") {
    sendJson(res, 200, {
      ok: true,
      service: "lucent-relay",
      model: API_KEY ? MODEL : "relay-mock",
      mock: !API_KEY,
      liveUpstream: false
    });
    return;
  }

  if (req.method === "POST" && url.pathname === "/v1/chat") {
    await handleChat(req, res);
    return;
  }

  sendJson(res, 404, { error: "Not found" });
});

async function handleChat(req, res) {
  let body;
  try {
    body = await readJsonBody(req);
  } catch (err) {
    const status = err?.statusCode === 413 ? 413 : 400;
    sendJson(res, status, { error: status === 413 ? "Request too large" : "Invalid JSON body" });
    return;
  }

  if (!body || !Array.isArray(body.messages) || body.messages.length === 0) {
    sendJson(res, 400, { error: "messages[] is required" });
    return;
  }
  if (body.messages.length > 24) {
    sendJson(res, 400, { error: "Too many messages" });
    return;
  }

  const messages = [];
  for (const message of body.messages) {
    if (!message || typeof message.text !== "string") continue;
    const role = message.role === "model" ? "model" : "user";
    const text = message.text.trim();
    if (!text) continue;
    messages.push({ role, text: text.slice(0, 8000) });
  }
  if (messages.length === 0) {
    sendJson(res, 400, { error: "No non-empty messages" });
    return;
  }

  if (!API_KEY) {
    sendJson(res, 200, {
      text:
        "This is the Lucent relay mock. No GEMINI_API_KEY is configured on the server, so no model was called " +
        "and nothing left your relay. Set the key server-side to enable real cloud answers.",
      model: "relay-mock",
      mock: true
    });
    return;
  }

  const contents = messages.map((message) => ({
    role: message.role,
    parts: [{ text: message.text }]
  }));

  try {
    const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(MODEL)}:generateContent`;
    const upstream = await fetch(endpoint, {
      method: "POST",
      headers: {
        "content-type": "application/json",
        "x-goog-api-key": API_KEY
      },
      body: JSON.stringify({
        contents,
        systemInstruction: { parts: [{ text: SYSTEM_PROMPT }] },
        generationConfig: {
          temperature: 0.6,
          maxOutputTokens: 1400
        }
      }),
      signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS)
    });

    if (!upstream.ok) {
      // Never log the request body or the upstream error body, which can echo prompts.
      console.error(`[relay] upstream returned HTTP ${upstream.status}`);
      sendJson(res, 502, { error: `Upstream model error (HTTP ${upstream.status}). Nothing was retried.` });
      return;
    }

    const data = await upstream.json();
    const text = (data?.candidates?.[0]?.content?.parts || [])
      .map((part) => (typeof part?.text === "string" ? part.text : ""))
      .join("")
      .trim();

    if (!text) {
      sendJson(res, 502, { error: "The upstream model returned no text (possibly blocked by a safety filter)." });
      return;
    }

    sendJson(res, 200, { text, model: MODEL, mock: false });
  } catch (err) {
    console.error(`[relay] upstream failure: ${err?.name || "Error"}`);
    sendJson(res, 504, { error: "The upstream model timed out or was unreachable. Nothing was retried." });
  }
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        const error = new Error("Request too large");
        error.statusCode = 413;
        reject(error);
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString("utf8")));
      } catch {
        reject(new Error("Invalid JSON"));
      }
    });
    req.on("error", reject);
  });
}

function setCommonHeaders(res) {
  res.setHeader("Cache-Control", "no-store, max-age=0");
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("Referrer-Policy", "no-referrer");
  res.setHeader("Permissions-Policy", "camera=(), microphone=()");
}

function sendJson(res, status, payload) {
  const data = JSON.stringify(payload);
  res.writeHead(status, {
    "content-type": "application/json; charset=utf-8",
    "content-length": Buffer.byteLength(data)
  });
  res.end(data);
}

const wss = new WebSocketServer({ noServer: true, maxPayload: 256 * 1024 });

server.on("upgrade", (req, socket, head) => {
  const url = new URL(req.url || "/", "http://localhost");
  if (url.pathname !== "/v1/live") {
    socket.destroy();
    return;
  }
  wss.handleUpgrade(req, socket, head, (ws) => wss.emit("connection", ws, req));
});

wss.on("connection", (ws) => {
  ws.send(
    JSON.stringify({
      type: "status",
      message:
        "Relay connected. Live upstream is not enabled in this scaffold; microphone audio is discarded, not forwarded."
    })
  );

  ws.on("message", (data, isBinary) => {
    if (isBinary) {
      // Ephemeral audio: deliberately discarded in the reference implementation.
      return;
    }
    let event;
    try {
      event = JSON.parse(data.toString("utf8"));
    } catch {
      return;
    }
    if (event?.type === "start") {
      ws.send(
        JSON.stringify({
          type: "status",
          message: "Handshake accepted. Add a reviewed Live upstream bridge before enabling realtime model audio."
        })
      );
    }
    if (event?.type === "stop") {
      ws.close(1000, "Client stopped");
    }
  });

  ws.on("error", () => {
    try {
      ws.close(1011, "Relay transport error");
    } catch {
      // Ignore close failures.
    }
  });
});

server.listen(PORT, () => {
  console.log(`[relay] listening on :${PORT}`);
  console.log(`[relay] upstream: ${API_KEY ? MODEL : "mock (no key configured)"}`);
  console.log("[relay] prompt content is not logged");
});

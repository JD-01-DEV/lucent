import test from "node:test";
import assert from "node:assert/strict";
import http from "node:http";
import { spawn, spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { randomBytes } from "node:crypto";
import { WebSocket } from "ws";
import { createRelay, loadConfig } from "../server.mjs";

const RELAY_DIR = fileURLToPath(new URL("..", import.meta.url));
const SERVER_PATH = fileURLToPath(new URL("../server.mjs", import.meta.url));
const TOKEN = `test-relay-token-${"a".repeat(40)}`;
const UPSTREAM_KEY = "test-upstream-key-000000000000";
const PROMPT_MARKER = "PRIVATE-PROMPT-MARKER-7f3a";
const IMAGE_DATA = Buffer.from("fake-image-bytes-for-tests").toString("base64");

function recordingLogger() {
  const lines = [];
  return {
    lines,
    log: (...parts) => lines.push(parts.join(" ")),
    error: (...parts) => lines.push(parts.join(" "))
  };
}

async function startRelay(overrides = {}) {
  const logger = recordingLogger();
  const relay = createRelay({
    port: 0,
    host: "127.0.0.1",
    authToken: TOKEN,
    apiKey: "",
    logger,
    rateLimitMaxRequests: 1000,
    maxConcurrentRequests: 100,
    maxConcurrentPerClient: 100,
    ...overrides
  });
  await new Promise((resolve, reject) => {
    relay.server.once("error", reject);
    relay.server.listen(0, "127.0.0.1", resolve);
  });
  const { port } = relay.server.address();
  return {
    relay,
    logger,
    baseUrl: `http://127.0.0.1:${port}`,
    async close() {
      await relay.close();
    }
  };
}

async function startFakeGemini(handler) {
  const requests = [];
  const server = http.createServer((req, res) => {
    const chunks = [];
    req.on("data", (chunk) => chunks.push(chunk));
    req.on("end", () => {
      const raw = Buffer.concat(chunks).toString("utf8");
      let parsed = null;
      try {
        parsed = JSON.parse(raw);
      } catch {
        parsed = null;
      }
      const entry = {
        method: req.method,
        url: req.url,
        headers: req.headers,
        raw,
        parsed
      };
      requests.push(entry);
      Promise.resolve(handler(req, res, entry)).catch(() => {
        try {
          res.destroy();
        } catch {
          // Ignore test cleanup failures.
        }
      });
    });
  });
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const { port } = server.address();
  return {
    requests,
    base: `http://127.0.0.1:${port}/v1beta`,
    async close() {
      server.closeAllConnections?.();
      await new Promise((resolve) => server.close(resolve));
    }
  };
}

function authHeaders(extra = {}) {
  return {
    Authorization: `Bearer ${TOKEN}`,
    "Content-Type": "application/json",
    ...extra
  };
}

async function postChat(baseUrl, payload, headers = authHeaders()) {
  return fetch(`${baseUrl}/v1/chat`, {
    method: "POST",
    headers,
    body: JSON.stringify(payload)
  });
}

function validChat(overrides = {}) {
  return {
    messages: [{ role: "user", text: PROMPT_MARKER }],
    categories: [],
    ...overrides
  };
}

function readSsePayloads(text) {
  return text
    .split("\n\n")
    .map((frame) => frame.trim())
    .filter((frame) => frame.startsWith("data:"))
    .map((frame) => JSON.parse(frame.slice(5).trim()));
}

function openLiveSocket(baseUrl, headers = {}) {
  const url = `${baseUrl.replace(/^http/, "ws")}/v1/live`;
  return new WebSocket(url, { headers });
}

function waitForUnexpectedResponse(ws) {
  return new Promise((resolve, reject) => {
    ws.once("unexpected-response", (_req, res) => {
      res.resume();
      resolve(res.statusCode);
    });
    ws.once("open", () => reject(new Error("WebSocket unexpectedly opened")));
    ws.once("error", (err) => {
      if (!String(err?.message || "").includes("Unexpected server response")) reject(err);
    });
  });
}

function nextMessage(ws) {
  return new Promise((resolve, reject) => {
    ws.once("message", (data) => resolve(JSON.parse(data.toString("utf8"))));
    ws.once("error", reject);
  });
}

test("loadConfig fails closed without a usable token and treats a placeholder key as mock", () => {
  assert.equal(loadConfig({}).ok, false);
  assert.match(loadConfig({}).error, /RELAY_AUTH_TOKEN/);

  assert.equal(loadConfig({ RELAY_AUTH_TOKEN: "short" }).ok, false);
  assert.equal(loadConfig({ RELAY_AUTH_TOKEN: "replace-with-32-plus-char-random-token" }).ok, false);
  assert.equal(loadConfig({ RELAY_AUTH_TOKEN: `${"x".repeat(31)} with-space` }).ok, false);

  const mock = loadConfig({
    RELAY_AUTH_TOKEN: TOKEN,
    GEMINI_API_KEY: "replace-with-server-side-secret"
  });
  assert.equal(mock.ok, true);
  assert.equal(mock.config.apiKey, "");
  assert.equal(mock.config.host, "127.0.0.1");
  assert.equal(mock.config.port, 8787);
  assert.equal(mock.config.trustProxy, false);

  const configured = loadConfig({
    RELAY_AUTH_TOKEN: TOKEN,
    RELAY_HOST: "0.0.0.0",
    PORT: "9000",
    RELAY_TRUST_PROXY: "1",
    RELAY_RATE_LIMIT_MAX_REQUESTS: "12",
    RELAY_MAX_CONCURRENT_REQUESTS: "4",
    RELAY_MAX_LIVE_PER_CLIENT: "1",
    GEMINI_API_KEY: UPSTREAM_KEY,
    GEMINI_MODEL: "gemini-4-carbon"
  });
  assert.equal(configured.ok, true);
  assert.equal(configured.config.host, "0.0.0.0");
  assert.equal(configured.config.port, 9000);
  assert.equal(configured.config.trustProxy, true);
  assert.equal(configured.config.rateLimitMaxRequests, 12);
  assert.equal(configured.config.maxConcurrentRequests, 4);
  assert.equal(configured.config.maxLivePerClient, 1);
  assert.equal(configured.config.apiKey, UPSTREAM_KEY);
  assert.equal(configured.config.model, "gemini-4-carbon");

  assert.match(loadConfig({ RELAY_AUTH_TOKEN: TOKEN, PORT: "abc" }).error, /PORT/);
  assert.match(loadConfig({ RELAY_AUTH_TOKEN: TOKEN, RELAY_TRUST_PROXY: "maybe" }).error, /RELAY_TRUST_PROXY/);
  assert.match(
    loadConfig({ RELAY_AUTH_TOKEN: TOKEN, GEMINI_MODEL: "bad model/name" }).error,
    /GEMINI_MODEL/
  );
  assert.throws(() => createRelay({ authToken: "short" }), /auth token/i);
});

test("health is unauthenticated and reports mock readiness without secrets", async () => {
  const ctx = await startRelay();
  try {
    const res = await fetch(`${ctx.baseUrl}/health`);
    assert.equal(res.status, 200);
    assert.equal(res.headers.get("cache-control"), "no-store, max-age=0");
    assert.equal(res.headers.get("x-content-type-options"), "nosniff");
    const body = await res.json();
    assert.deepEqual(body, {
      ok: true,
      service: "lucent-relay",
      model: "relay-mock",
      mock: true,
      liveUpstream: false,
      authRequired: true
    });
    assert.equal(JSON.stringify(body).includes(TOKEN), false);

    const post = await fetch(`${ctx.baseUrl}/health`, { method: "POST" });
    assert.equal(post.status, 405);
    assert.equal(post.headers.get("allow"), "GET");

    const missing = await fetch(`${ctx.baseUrl}/not-a-route`);
    assert.equal(missing.status, 404);
    const getChat = await fetch(`${ctx.baseUrl}/v1/chat`);
    assert.equal(getChat.status, 405);
    const getLive = await fetch(`${ctx.baseUrl}/v1/live`);
    assert.equal(getLive.status, 426);
  } finally {
    await ctx.close();
  }
});

test("chat rejects missing, wrong and URL-carried credentials before doing work", async () => {
  const ctx = await startRelay();
  try {
    const missing = await fetch(`${ctx.baseUrl}/v1/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(validChat())
    });
    assert.equal(missing.status, 401);
    assert.equal(missing.headers.get("www-authenticate"), "Bearer");
    assert.deepEqual(await missing.json(), { error: "Unauthorized" });

    const wrong = await postChat(ctx.baseUrl, validChat(), authHeaders({ Authorization: "Bearer wrong-token" }));
    assert.equal(wrong.status, 401);

    const query = await postChat(
      ctx.baseUrl,
      validChat(),
      { "Content-Type": "application/json" }
    );
    assert.equal(query.status, 401);

    const apiKeyHeader = await postChat(
      ctx.baseUrl,
      validChat(),
      { "Content-Type": "application/json", "X-API-Key": TOKEN }
    );
    assert.equal(apiKeyHeader.status, 401);

    const queryToken = await fetch(`${ctx.baseUrl}/v1/chat?token=${encodeURIComponent(TOKEN)}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(validChat())
    });
    assert.equal(queryToken.status, 401);

    const ok = await postChat(ctx.baseUrl, validChat());
    assert.equal(ok.status, 200);
    const body = await ok.json();
    assert.equal(body.mock, true);
    assert.equal(body.model, "relay-mock");
    assert.match(body.text, /No GEMINI_API_KEY/);

    const lowerScheme = await postChat(
      ctx.baseUrl,
      validChat(),
      authHeaders({ Authorization: `bearer ${TOKEN}` })
    );
    assert.equal(lowerScheme.status, 200);
  } finally {
    await ctx.close();
  }
});

test("chat validates content type, body size, JSON shape and images", async () => {
  const ctx = await startRelay({ maxBodyBytes: 1024 });
  try {
    const wrongType = await fetch(`${ctx.baseUrl}/v1/chat`, {
      method: "POST",
      headers: { Authorization: `Bearer ${TOKEN}`, "Content-Type": "text/plain" },
      body: "{}"
    });
    assert.equal(wrongType.status, 415);

    const invalidJson = await fetch(`${ctx.baseUrl}/v1/chat`, {
      method: "POST",
      headers: authHeaders(),
      body: "{"
    });
    assert.equal(invalidJson.status, 400);
    assert.deepEqual(await invalidJson.json(), { error: "Invalid JSON body" });

    const tooLarge = await postChat(ctx.baseUrl, { messages: [{ role: "user", text: "x".repeat(2000) }] });
    assert.equal(tooLarge.status, 413);
    assert.equal(tooLarge.headers.get("connection"), "close");

    // Chunked body without Content-Length must also hit the cap.
    const chunkedStatus = await new Promise((resolve, reject) => {
      const url = new URL(`${ctx.baseUrl}/v1/chat`);
      const req = http.request(
        {
          hostname: url.hostname,
          port: url.port,
          path: url.pathname,
          method: "POST",
          headers: {
            Authorization: `Bearer ${TOKEN}`,
            "Content-Type": "application/json",
            "Transfer-Encoding": "chunked"
          }
        },
        (res) => {
          res.resume();
          res.on("end", () => resolve(res.statusCode));
        }
      );
      req.on("error", reject);
      req.write("x".repeat(600));
      req.write("x".repeat(600));
      req.end();
    });
    assert.equal(chunkedStatus, 413);

    const cases = [
      [{ messages: [] }, /messages\[\]/],
      [{ messages: "no" }, /messages\[\]/],
      [{ messages: Array.from({ length: 25 }, () => ({ role: "user", text: "hi" })) }, /Too many messages/],
      [{ messages: [{ role: "user", text: "hi", images: "no" }] }, /images must be an array/],
      [{ messages: [{ role: "user", text: "hi", images: [{ mimeType: "image/svg+xml", data: IMAGE_DATA }] }] }, /Unsupported image type/],
      [{ messages: [{ role: "user", text: "hi", images: [{ mimeType: "image/png", data: "not base64!" }] }] }, /Invalid or oversized image/],
      [{ messages: [{ role: "model", text: "hi", images: [{ mimeType: "image/png", data: IMAGE_DATA }] }] }, /only accepted on user messages/],
      [{
        messages: [{
          role: "user",
          text: "hi",
          images: Array.from({ length: 5 }, () => ({ mimeType: "image/png", data: IMAGE_DATA }))
        }]
      }, /Too many images/],
      [{ messages: [{ role: "user", text: "   " }] }, /No non-empty messages/]
    ];

    const normal = await startRelay();
    try {
      for (const [payload, expected] of cases) {
        const res = await postChat(normal.baseUrl, payload);
        assert.equal(res.status, 400, JSON.stringify(payload));
        const error = (await res.json()).error;
        assert.match(error, expected);
      }
      const withImage = await postChat(normal.baseUrl, {
        messages: [{ role: "user", text: "Describe this", images: [{ mimeType: "image/png", data: IMAGE_DATA }] }]
      });
      assert.equal(withImage.status, 200);
      assert.equal((await withImage.json()).mock, true);
    } finally {
      await normal.close();
    }
  } finally {
    await ctx.close();
  }
});

test("mock streaming returns SSE text deltas and a done frame", async () => {
  const ctx = await startRelay();
  try {
    const res = await postChat(ctx.baseUrl, validChat({ stream: true }), authHeaders({ Accept: "text/event-stream" }));
    assert.equal(res.status, 200);
    assert.match(res.headers.get("content-type"), /^text\/event-stream/);
    assert.equal(res.headers.get("x-accel-buffering"), "no");
    assert.equal(res.headers.get("cache-control"), "no-store, max-age=0");
    const payloads = readSsePayloads(await res.text());
    assert.ok(payloads.some((item) => typeof item.text === "string" && item.text.length > 0));
    const done = payloads.at(-1);
    assert.equal(done.done, true);
    assert.equal(done.mock, true);
    assert.equal(done.model, "relay-mock");
  } finally {
    await ctx.close();
  }
});

test("rate limiting returns 429 with Retry-After, is bounded per client and counts bad auth", async () => {
  const ctx = await startRelay({
    rateLimitMaxRequests: 2,
    rateLimitWindowMs: 60_000,
    trustProxy: true
  });
  try {
    const first = await postChat(ctx.baseUrl, validChat(), authHeaders({ "X-Forwarded-For": "203.0.113.10" }));
    assert.equal(first.status, 200);
    const second = await postChat(
      ctx.baseUrl,
      validChat(),
      authHeaders({ "X-Forwarded-For": "203.0.113.10", Authorization: "Bearer wrong" })
    );
    assert.equal(second.status, 401);
    const third = await postChat(ctx.baseUrl, validChat(), authHeaders({ "X-Forwarded-For": "203.0.113.10" }));
    assert.equal(third.status, 429);
    const retryAfter = Number(third.headers.get("retry-after"));
    assert.ok(Number.isInteger(retryAfter) && retryAfter >= 1 && retryAfter <= 60);
    assert.match((await third.json()).error, /Rate limit/);

    const otherClient = await postChat(ctx.baseUrl, validChat(), authHeaders({ "X-Forwarded-For": "203.0.113.11" }));
    assert.equal(otherClient.status, 200);
  } finally {
    await ctx.close();
  }
});

test("forwarded headers are ignored unless proxy trust is explicitly enabled", async () => {
  const ctx = await startRelay({ rateLimitMaxRequests: 1, trustProxy: false });
  try {
    const first = await postChat(ctx.baseUrl, validChat(), authHeaders({ "X-Forwarded-For": "203.0.113.10" }));
    assert.equal(first.status, 200);
    const second = await postChat(ctx.baseUrl, validChat(), authHeaders({ "X-Forwarded-For": "203.0.113.11" }));
    assert.equal(second.status, 429);
  } finally {
    await ctx.close();
  }
});

test("global and per-client concurrency slots reject with bounded status and recover", async () => {
  let releaseFirst;
  const gate = new Promise((resolve) => {
    releaseFirst = resolve;
  });
  let startedFirst;
  const firstStarted = new Promise((resolve) => {
    startedFirst = resolve;
  });
  const fake = await startFakeGemini(async (req, res) => {
    startedFirst();
    await gate;
    res.writeHead(200, { "content-type": "application/json" });
    res.end(JSON.stringify({ candidates: [{ content: { parts: [{ text: "done" }] } }] }));
  });
  const ctx = await startRelay({
    apiKey: UPSTREAM_KEY,
    geminiApiBase: fake.base,
    maxConcurrentRequests: 1,
    maxConcurrentPerClient: 2
  });
  try {
    const firstPromise = postChat(ctx.baseUrl, validChat());
    await firstStarted;
    const busy = await postChat(ctx.baseUrl, validChat());
    assert.equal(busy.status, 503);
    assert.equal(busy.headers.get("retry-after"), "5");
    assert.match((await busy.json()).error, /Relay is busy/);

    releaseFirst();
    const first = await firstPromise;
    assert.equal(first.status, 200);
    assert.equal((await first.json()).text, "done");

    const after = await postChat(ctx.baseUrl, validChat());
    assert.equal(after.status, 200);
  } finally {
    releaseFirst();
    await ctx.close();
    await fake.close();
  }
});

test("per-client concurrency rejects a second in-flight request for the same client", async () => {
  let inFlight = 0;
  let release;
  const gate = new Promise((resolve) => {
    release = resolve;
  });
  let notifyStarted;
  const firstStarted = new Promise((resolve) => {
    notifyStarted = resolve;
  });
  const fake = await startFakeGemini(async (req, res) => {
    inFlight += 1;
    if (inFlight === 1) notifyStarted();
    await gate;
    res.writeHead(200, { "content-type": "application/json" });
    res.end(JSON.stringify({ candidates: [{ content: { parts: [{ text: "ok" }] } }] }));
  });
  const ctx = await startRelay({
    apiKey: UPSTREAM_KEY,
    geminiApiBase: fake.base,
    maxConcurrentRequests: 10,
    maxConcurrentPerClient: 1
  });
  try {
    const firstPromise = postChat(ctx.baseUrl, validChat());
    await firstStarted;
    const second = await postChat(ctx.baseUrl, validChat());
    assert.equal(second.status, 429);
    assert.equal(second.headers.get("retry-after"), "1");
    release();
    assert.equal((await firstPromise).status, 200);
    const third = await postChat(ctx.baseUrl, validChat());
    assert.equal(third.status, 200);
  } finally {
    release();
    await ctx.close();
    await fake.close();
  }
});

test("mock upstream forwards text and inline images with the server key and no token", async () => {
  const fake = await startFakeGemini(async (req, res, entry) => {
    const isStream = entry.url.includes(":streamGenerateContent");
    if (isStream) {
      res.writeHead(200, { "content-type": "text/event-stream" });
      res.write(
        `data: ${JSON.stringify({ candidates: [{ content: { parts: [{ text: "think ", thought: true }] } }] })}\n\n`
      );
      res.write(
        `data: ${JSON.stringify({ candidates: [{ content: { parts: [{ text: "Hello " }, { text: "world" }] } }] })}\n\n`
      );
      res.end();
      return;
    }
    res.writeHead(200, { "content-type": "application/json" });
    res.end(
      JSON.stringify({
        candidates: [
          {
            content: {
              parts: [{ text: "thought", thought: true }, { text: "Final answer" }]
            }
          }
        ]
      })
    );
  });
  const ctx = await startRelay({ apiKey: UPSTREAM_KEY, geminiApiBase: fake.base });
  try {
    const payload = {
      messages: [
        { role: "user", text: `First ${PROMPT_MARKER}` },
        { role: "model", text: "Previous answer" },
        {
          role: "user",
          text: "Describe the attached image",
          images: [{ mimeType: "image/png", data: IMAGE_DATA }]
        }
      ],
      categories: ["IMAGE"]
    };
    const res = await postChat(ctx.baseUrl, payload);
    assert.equal(res.status, 200);
    assert.deepEqual(await res.json(), {
      text: "Final answer",
      reasoning: "thought",
      model: "gemini-3.5-flash-lite",
      mock: false
    });

    assert.equal(fake.requests.length, 1);
    const upstream = fake.requests[0];
    assert.equal(upstream.url, "/v1beta/models/gemini-3.5-flash-lite:generateContent");
    assert.equal(upstream.headers["x-goog-api-key"], UPSTREAM_KEY);
    assert.equal(upstream.headers.authorization, undefined);
    assert.equal(upstream.parsed.contents.length, 3);
    assert.equal(upstream.parsed.contents[2].role, "user");
    assert.deepEqual(upstream.parsed.contents[2].parts[0], {
      inline_data: { mime_type: "image/png", data: IMAGE_DATA }
    });
    assert.deepEqual(upstream.parsed.contents[2].parts[1], { text: "Describe the attached image" });
    assert.equal(upstream.parsed.generationConfig.thinkingConfig.thinkingLevel, "low");
    assert.match(upstream.parsed.systemInstruction.parts[0].text, /privacy-first assistant/);

    const streamRes = await postChat(ctx.baseUrl, validChat({ stream: true }), authHeaders({ Accept: "text/event-stream" }));
    assert.equal(streamRes.status, 200);
    const frames = readSsePayloads(await streamRes.text());
    assert.equal(frames.length, 3);
    assert.equal(frames[0].text, "");
    assert.equal(frames[0].reasoning, "think ");
    assert.equal(frames[1].text, "Hello world");
    assert.equal(frames[1].reasoning, "");
    assert.deepEqual(frames[2], { done: true, model: "gemini-3.5-flash-lite", mock: false });
    assert.match(fake.requests[1].url, /:streamGenerateContent\?alt=sse$/);
    assert.equal(fake.requests[1].headers.authorization, undefined);

    const logs = ctx.logger.lines.join("\n");
    for (const forbidden of [TOKEN, UPSTREAM_KEY, PROMPT_MARKER, IMAGE_DATA, "Describe the attached image", "Authorization", "127.0.0.1"]) {
      assert.equal(logs.includes(forbidden), false, `log leaked ${forbidden}`);
    }
    assert.ok(ctx.logger.lines.some((line) => /^\[relay\] route=chat status=200 durationMs=\d+$/.test(line)));
  } finally {
    await ctx.close();
    await fake.close();
  }
});

test("upstream errors, empty answers and timeouts return generic errors without echoing content", async () => {
  const fake = await startFakeGemini(async (req, res, entry) => {
    if (entry.raw.includes("EMPTY")) {
      res.writeHead(200, { "content-type": "application/json" });
      res.end(JSON.stringify({ candidates: [{ content: { parts: [] } }] }));
      return;
    }
    res.writeHead(500, { "content-type": "application/json" });
    res.end(JSON.stringify({ error: { message: `Echo ${PROMPT_MARKER} ${UPSTREAM_KEY}` } }));
  });
  const ctx = await startRelay({ apiKey: UPSTREAM_KEY, geminiApiBase: fake.base });
  try {
    const failed = await postChat(ctx.baseUrl, validChat());
    assert.equal(failed.status, 502);
    const failedBody = await failed.json();
    assert.match(failedBody.error, /Upstream model error \(HTTP 500\)/);
    assert.equal(JSON.stringify(failedBody).includes(PROMPT_MARKER), false);
    assert.equal(JSON.stringify(failedBody).includes(UPSTREAM_KEY), false);

    const empty = await postChat(ctx.baseUrl, {
      messages: [{ role: "user", text: "EMPTY" }]
    });
    assert.equal(empty.status, 502);
    assert.match((await empty.json()).error, /no text/);

    const streamFail = await postChat(ctx.baseUrl, validChat({ stream: true }));
    assert.equal(streamFail.status, 502);
    assert.equal((await streamFail.json()).error.includes(PROMPT_MARKER), false);
  } finally {
    await ctx.close();
    await fake.close();
  }
});

test("non-streaming upstream timeout aborts and returns 504", async () => {
  const fake = await startFakeGemini(async () => {
    // Never respond; relay must abort and answer 504.
  });
  const ctx = await startRelay({
    apiKey: UPSTREAM_KEY,
    geminiApiBase: fake.base,
    upstreamTimeoutMs: 100
  });
  try {
    const res = await postChat(ctx.baseUrl, validChat());
    assert.equal(res.status, 504);
    assert.match((await res.json()).error, /timed out or was unreachable/);
    assert.ok(ctx.logger.lines.some((line) => line.includes("upstream failure: Timeout")));
    assert.equal(ctx.logger.lines.join("\n").includes(PROMPT_MARKER), false);
  } finally {
    await ctx.close();
    await fake.close();
  }
});

test("streaming upstream error events and client aborts are handled cleanly", async () => {
  let aborted = false;
  const fake = await startFakeGemini(async (req, res) => {
    if (req.url.includes(":streamGenerateContent")) {
      res.writeHead(200, { "content-type": "text/event-stream" });
      res.write(
        `data: ${JSON.stringify({ error: { message: `Echo ${PROMPT_MARKER}` } })}\n\n`
      );
      res.end();
      return;
    }
    res.writeHead(200, { "content-type": "application/json" });
    res.end(JSON.stringify({ candidates: [{ content: { parts: [{ text: "ok" }] } }] }));
  });
  const ctx = await startRelay({ apiKey: UPSTREAM_KEY, geminiApiBase: fake.base });
  try {
    const res = await postChat(ctx.baseUrl, validChat({ stream: true }));
    assert.equal(res.status, 200);
    const frames = readSsePayloads(await res.text());
    assert.equal(frames.length, 1);
    assert.match(frames[0].error, /upstream model reported an error/);
    assert.equal(frames[0].error.includes(PROMPT_MARKER), false);
  } finally {
    await ctx.close();
    await fake.close();
  }

  let releaseSlow;
  const slowGate = new Promise((resolve) => {
    releaseSlow = resolve;
  });
  const slowFake = await startFakeGemini(async (req, res) => {
    res.writeHead(200, { "content-type": "text/event-stream" });
    res.write(
      `data: ${JSON.stringify({ candidates: [{ content: { parts: [{ text: "first" }] } }] })}\n\n`
    );
    res.on("close", () => {
      if (!res.writableEnded) aborted = true;
      releaseSlow();
    });
    await slowGate;
  });
  const slowCtx = await startRelay({ apiKey: UPSTREAM_KEY, geminiApiBase: slowFake.base });
  try {
    const controller = new AbortController();
    const response = await fetch(`${slowCtx.baseUrl}/v1/chat`, {
      method: "POST",
      headers: authHeaders({ Accept: "text/event-stream" }),
      body: JSON.stringify(validChat({ stream: true })),
      signal: controller.signal
    });
    assert.equal(response.status, 200);
    const reader = response.body.getReader();
    const first = await reader.read();
    assert.ok(first.value && new TextDecoder().decode(first.value).includes("first"));
    controller.abort();
    await new Promise((resolve) => setTimeout(resolve, 50));
    assert.equal(aborted, true);
    await reader.cancel().catch(() => {});
    const logs = slowCtx.logger.lines.join("\n");
    assert.equal(logs.includes(PROMPT_MARKER), false);
    assert.equal(logs.includes(TOKEN), false);
  } finally {
    releaseSlow();
    await slowCtx.close();
    await slowFake.close();
  }
});

test("streaming upstream timeout sends an error frame after headers", async () => {
  const fake = await startFakeGemini(async (req, res) => {
    res.writeHead(200, { "content-type": "text/event-stream" });
    res.write(
      `data: ${JSON.stringify({ candidates: [{ content: { parts: [{ text: "partial" }] } }] })}\n\n`
    );
    // Keep the stream open without ending it.
  });
  const ctx = await startRelay({
    apiKey: UPSTREAM_KEY,
    geminiApiBase: fake.base,
    streamTimeoutMs: 120
  });
  try {
    const res = await fetch(`${ctx.baseUrl}/v1/chat`, {
      method: "POST",
      headers: authHeaders({ Accept: "text/event-stream" }),
      body: JSON.stringify(validChat({ stream: true }))
    });
    assert.equal(res.status, 200);
    const frames = readSsePayloads(await res.text());
    assert.equal(frames[0].text, "partial");
    assert.match(frames.at(-1).error, /stream stopped unexpectedly/);
    assert.equal(ctx.logger.lines.join("\n").includes(PROMPT_MARKER), false);
  } finally {
    await ctx.close();
    await fake.close();
  }
});

test("Live WebSocket requires bearer auth, stays mock-only and respects live caps", async () => {
  const ctx = await startRelay({ maxLivePerClient: 1, rateLimitMaxRequests: 100 });
  try {
    const noAuth = openLiveSocket(ctx.baseUrl);
    assert.equal(await waitForUnexpectedResponse(noAuth), 401);

    const wrong = openLiveSocket(ctx.baseUrl, { Authorization: "Bearer wrong" });
    assert.equal(await waitForUnexpectedResponse(wrong), 401);

    const first = openLiveSocket(ctx.baseUrl, { Authorization: `Bearer ${TOKEN}` });
    const status = await nextMessage(first);
    assert.equal(status.type, "status");
    assert.match(status.message, /discarded, not forwarded/);

    const second = openLiveSocket(ctx.baseUrl, { Authorization: `Bearer ${TOKEN}` });
    assert.equal(await waitForUnexpectedResponse(second), 429);

    const handshakePromise = nextMessage(first);
    first.send(JSON.stringify({ type: "start" }));
    const handshake = await handshakePromise;
    assert.equal(handshake.type, "status");
    assert.match(handshake.message, /Handshake accepted/);

    // Binary audio must be discarded silently.
    first.send(Buffer.from("ephemeral-audio"));
    first.send(JSON.stringify({ type: "stop" }));
    const closeCode = await new Promise((resolve, reject) => {
      first.once("close", (code) => resolve(code));
      first.once("error", reject);
    });
    assert.equal(closeCode, 1000);
    await new Promise((resolve) => setTimeout(resolve, 50));

    const third = openLiveSocket(ctx.baseUrl, { Authorization: `Bearer ${TOKEN}` });
    const statusAgain = await nextMessage(third);
    assert.equal(statusAgain.type, "status");
    third.close();
    await new Promise((resolve) => third.once("close", resolve));

    const logs = ctx.logger.lines.join("\n");
    assert.equal(logs.includes(TOKEN), false);
    assert.equal(logs.includes("ephemeral-audio"), false);
    assert.equal(logs.includes("127.0.0.1"), false);
  } finally {
    await ctx.close();
  }
});

test("request logs contain only route, status and duration", async () => {
  const fake = await startFakeGemini(async (req, res) => {
    res.writeHead(200, { "content-type": "application/json" });
    res.end(JSON.stringify({ candidates: [{ content: { parts: [{ text: "ok" }] } }] }));
  });
  const ctx = await startRelay({ apiKey: UPSTREAM_KEY, geminiApiBase: fake.base });
  try {
    await fetch(`${ctx.baseUrl}/health`);
    await postChat(ctx.baseUrl, validChat());
    await postChat(ctx.baseUrl, validChat(), authHeaders({ Authorization: "Bearer wrong-token-marker" }));
    const logs = ctx.logger.lines.join("\n");
    for (const line of ctx.logger.lines) {
      assert.match(
        line,
        /^\[relay\] (route=(health|chat|live|other) status=\d+ durationMs=\d+|request rejected reason=(rate_limit|auth|concurrency)|upgrade rejected reason=(rate_limit|auth|concurrency))$/
      );
    }
    for (const forbidden of [TOKEN, UPSTREAM_KEY, PROMPT_MARKER, "wrong-token-marker", "Authorization", "127.0.0.1"]) {
      assert.equal(logs.includes(forbidden), false, `log leaked ${forbidden}`);
    }
  } finally {
    await ctx.close();
    await fake.close();
  }
});

test("CLI fails closed without a token and starts in mock mode with one", async () => {
  const missing = spawnSync(process.execPath, [SERVER_PATH], {
    cwd: RELAY_DIR,
    env: { PATH: process.env.PATH },
    encoding: "utf8",
    timeout: 5000
  });
  assert.equal(missing.status, 1);
  assert.match(missing.stderr, /RELAY_AUTH_TOKEN/);
  assert.equal(missing.stdout.includes("listening"), false);

  const placeholder = spawnSync(process.execPath, [SERVER_PATH], {
    cwd: RELAY_DIR,
    env: { PATH: process.env.PATH, RELAY_AUTH_TOKEN: "replace-with-32-plus-char-random-token" },
    encoding: "utf8",
    timeout: 5000
  });
  assert.equal(placeholder.status, 1);
  assert.match(placeholder.stderr, /placeholder/);

  const token = randomBytes(32).toString("hex");
  const child = spawn(process.execPath, [SERVER_PATH], {
    cwd: RELAY_DIR,
    env: {
      PATH: process.env.PATH,
      RELAY_AUTH_TOKEN: token,
      PORT: "0",
      RELAY_HOST: "127.0.0.1"
    }
  });
  let stdout = "";
  let stderr = "";
  child.stdout.on("data", (chunk) => {
    stdout += chunk.toString("utf8");
  });
  child.stderr.on("data", (chunk) => {
    stderr += chunk.toString("utf8");
  });
  try {
    const port = await new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error(`relay did not start: ${stderr}`)), 5000);
      const check = () => {
        const match = stdout.match(/listening on 127\.0\.0\.1:(\d+)/);
        if (match) {
          clearTimeout(timer);
          resolve(Number(match[1]));
        }
      };
      child.stdout.on("data", check);
      child.once("exit", (code) => {
        clearTimeout(timer);
        reject(new Error(`relay exited (${code}): ${stderr}`));
      });
    });
    assert.ok(port > 0);
    const health = await fetch(`http://127.0.0.1:${port}/health`);
    assert.equal(health.status, 200);
    const body = await health.json();
    assert.equal(body.mock, true);
    assert.equal(body.authRequired, true);
    assert.equal(stdout.includes(token), false);
    assert.equal(stderr.includes(token), false);
  } finally {
    child.kill("SIGTERM");
    await new Promise((resolve) => {
      if (child.exitCode !== null || child.signalCode !== null) resolve();
      else child.once("exit", resolve);
    });
  }
});

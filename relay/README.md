# Lucent Relay

Minimal, self-hosted server that keeps Gemini API keys off the Android client in
relay mode. It provides `/v1/chat` for opt-in cloud answers and a `/v1/live`
WebSocket mock. The app also has an optional direct-provider mode with an
encrypted on-device key; that path bypasses this relay.

Access is fail-closed: the server refuses to start without a shared access token,
and every chat/Live request must present it as `Authorization: Bearer <token>`.
Rate limits, concurrency caps, request validation and aggregate-only logging are
built in. TLS termination stays at a reverse proxy (examples in `deploy/`).

## What works

- `GET /health` — unauthenticated readiness plus whether the relay is in mock
  mode (`authRequired: true` is always reported). Exposes no secrets or versions
  beyond the service/model names.
- `POST /v1/chat` — requires `Authorization: Bearer <token>`. Forwards a bounded
  conversation to the Gemini API when a real `GEMINI_API_KEY` is set; otherwise
  returns a clearly marked mock response. With `"stream": true` the same endpoint
  returns `text/event-stream` frames with `text`/`reasoning` deltas followed by a
  `done` frame. Mock mode streams its placeholder text so the Android client's
  incremental rendering can be tested without a key. Optionally, a user message
  may include `images` (at most 4; JPEG/PNG/WebP/GIF; each base64 payload up to
  2,000,000 characters, 4,000,000 total) that the app sends only after an
  explicit one-time cloud-vision consent. The relay validates them and forwards
  them to Gemini as `inline_data`; they are never logged or stored by this
  server.
- `WS /v1/live` — requires `Authorization: Bearer <token>`, accepts the app
  handshake and streams status only. The Live upstream bridge is deliberately
  **not** enabled: the preview protocol and retention posture must be reviewed
  before audio is forwarded. Binary frames are discarded.

## Configuration

Copy `.env.example` to `.env` (gitignored) and fill it in locally. The server
loads no `.env` file on its own; use `npm run start:env`.

| Variable | Default | Notes |
|---|---|---|
| `RELAY_AUTH_TOKEN` | *(required)* | 32–512 visible ASCII characters, no spaces. Generate with `openssl rand -hex 32`. The placeholder is rejected and the server exits non-zero without it. |
| `PORT` | `8787` | 0–65535. |
| `RELAY_HOST` | `127.0.0.1` | Bind to loopback by default; put a TLS reverse proxy in front for public use. |
| `RELAY_TRUST_PROXY` | `0` | Set to `1` only when exactly one trusted reverse proxy overwrites `X-Forwarded-For`. The relay then keys limits on the last forwarded entry. |
| `GEMINI_API_KEY` | *(mock)* | Server-side key only. Empty or an untouched `replace-with…` placeholder runs in mock mode. |
| `GEMINI_MODEL` | `gemini-3.5-flash-lite` | 1–100 letters, digits, dots, underscores or dashes. |
| `RELAY_RATE_LIMIT_WINDOW_MS` | `60000` | Sliding window length. |
| `RELAY_RATE_LIMIT_MAX_REQUESTS` | `30` | Requests per client per window on `/v1/chat`. |
| `RELAY_MAX_CONCURRENT_REQUESTS` | `16` | Global in-flight chat requests. |
| `RELAY_MAX_CONCURRENT_PER_CLIENT` | `2` | In-flight chat requests per hashed client key. |
| `RELAY_MAX_LIVE_CONNECTIONS` | `16` | Global open `/v1/live` sockets. |
| `RELAY_MAX_LIVE_PER_CLIENT` | `2` | Open `/v1/live` sockets per hashed client key. |

Invalid settings fail startup with an error naming the variable, never its value.

## Run locally

Requirements: Node.js 20+.

```bash
cd relay
npm install
cp .env.example .env      # set RELAY_AUTH_TOKEN and (optionally) GEMINI_API_KEY
npm run start:env
```

`relay/.env` is gitignored. Keep it mode `0600`; never commit it, paste its
values into chat, or copy them into project docs/memory.

Health check:

```bash
curl http://127.0.0.1:8787/health
TOKEN="$(grep '^RELAY_AUTH_TOKEN=' .env | cut -d= -f2-)"
curl -X POST http://127.0.0.1:8787/v1/chat \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"messages":[{"role":"user","text":"Say hello"}]}'
```

Missing, wrong, query-string or non-Bearer credentials get `401 Unauthorized`
with `WWW-Authenticate: Bearer`. Token comparison is constant-time over SHA-256
digests.

### Local Android device check

Debug builds accept loopback HTTP (`http://127.0.0.1:<port>`). Forward the port
from the device instead of exposing the relay on the LAN:

```bash
adb reverse tcp:8787 tcp:8787
```

In Lucent **Settings → Cloud AI**, choose Self-hosted relay, enable **Allow
insecure HTTP** for this loopback test, set the origin to `http://127.0.0.1:8787`,
paste the token from `relay/.env`, and tap **Save relay**. Disable insecure HTTP
(or point at an HTTPS origin) for normal use. Remember to run `adb reverse
--remove tcp:8787` and turn insecure HTTP back off when finished.

## Android app configuration

In Lucent **Settings → Cloud AI → Self-hosted relay**, enter:

- **Relay origin** — the HTTPS origin only, for example `https://relay.example.com`.
  Do not append paths, query strings, fragments or credentials. The app appends
  `/v1/chat` and `/v1/live` and rejects URLs containing user info, query strings
  or fragments.
- **Relay access token** — the same value as `RELAY_AUTH_TOKEN`. 32–512 visible
  ASCII characters; stored AES-256-GCM encrypted on-device with the rest of the
  settings; sent only as an `Authorization: Bearer` header to your relay, never
  in a URL or log.

Cloud requests are blocked with a Settings pointer when the token is missing or
malformed. Switching providers, clearing the relay, or turning off insecure HTTP
when an `http://` relay was saved clears the saved token. HTTP status `401/403`
asks you to update the token; `429/503` says the relay is rate limited or busy
and does not retry automatically. The model key stays server-side; the client
never sees it.

## Built-in protections

- **Auth:** bearer token required on `/v1/chat` and every `/v1/live` upgrade;
  `/health` stays unauthenticated and returns no secrets.
- **Rate limits:** in-memory bounded map keyed by a truncated SHA-256 hash of the
  client address (never logged, never persisted). Default 30 chat requests per
  60 s per client; excess gets `429` with `Retry-After`. Bad-auth attempts count
  toward the same budget.
- **Concurrency:** 16 global / 2 per-client chat requests (`503`/`429` with
  `Retry-After`), 16 global / 2 per-client Live sockets.
- **Request limits:** 6 MiB JSON body, 30 s body read timeout, JSON content type
  required (`415`), 24 messages max, 8,000 chars per message text, image limits
  above.
- **Upstream timeouts:** 75 s for a normal reply, 180 s total for a stream.
  Client disconnects abort the upstream request. No automatic retries.
- **Errors:** generic client copy only; upstream bodies (which can echo prompts)
  are never forwarded or logged.
- **Logs:** aggregate-only lines such as
  `[relay] route=chat status=200 durationMs=42` and
  `[relay] request rejected reason=auth`. Prompts, replies, image bytes,
  Authorization headers, tokens, API keys and full client IPs are never logged.
  `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`,
  `Referrer-Policy: no-referrer` on responses.

## Privacy and security checklist

- Keep `GEMINI_API_KEY` and `RELAY_AUTH_TOKEN` in a secret manager or a
  root-owned `0600` environment file. Never put them in the app source,
  `gradle.properties`, `.project-memory/`, docs or a commit. Direct-provider keys
  typed into the app are a separate opt-in path: encrypted on-device and never
  written into this relay's config.
- Request and response bodies are not logged. Do not add request-body logging;
  it would duplicate sensitive content.
- Do not enable a CDN cache on `/v1/chat` (`Cache-Control: no-store` is applied).
- Terminate TLS 1.2+ with a reverse proxy (Caddy, nginx, a cloud load balancer),
  enable HSTS and keep the relay bound to `127.0.0.1`; see `deploy/`.
- The shared token is one credential for all clients. Rotate it by changing
  `RELAY_AUTH_TOKEN` and re-entering it on each device. For per-user revocation
  or attestation, put an authenticating proxy in front — the relay does not
  offer per-device identities.
- Confirm the upstream model's data-use terms. Set the strongest available
  no-training / zero-retention controls for your account and plan.
- Keep proxy and server logs free of prompts, outputs, Authorization headers and
  full IPs. If metadata is needed, retain it for the shortest possible period.
- The Live path discards binary audio. Do not enable an upstream bridge until
  the privacy register and user disclosure are updated.

## Deployment notes

- Run Node 20+ and keep the relay on `RELAY_HOST=127.0.0.1` behind the proxy.
- `deploy/Caddyfile`, `deploy/nginx.conf` and `deploy/lucent-relay.service` are
  starting points. Both proxies overwrite `X-Forwarded-For` with the real peer
  and stream SSE without buffering; set `RELAY_TRUST_PROXY=1` only with such a
  single trusted proxy.
- Keep the proxy body limit at least as strict as the relay's 6 MB cap.
- Expose only `/health`, `/v1/chat` and `/v1/live`; return 404 elsewhere.
- Restart on failure and monitor only aggregate status codes and latency.
- Caddy `tls internal` is suitable only for a private/LAN test deployment that
  trusts the local CA; use a real hostname with public DNS for automatic
  publicly trusted certificates. Android debug builds trust user-installed CAs
  for this LAN-CA workflow; release builds trust system CAs only. Keep proxy
  access logging off or strip Authorization headers and client IPs.
- Relay operators are independent data controllers for upstream processing;
  publish a retention policy that matches actual infrastructure logs.

The deployment was verified on 2026-12-27 on a separate Debian 13 LAN test VM
(Node 20.19.2, Caddy 2.6.2 `tls internal`, hardened systemd unit, root-only
0600 env file, key-only SSH, LAN-scoped ufw): HTTPS `/health`, 401s, real Gemini
non-stream/SSE/`inline_data` image requests, TLS 1.2/1.3 (TLS 1.1 rejected),
HSTS, HTTP→HTTPS 308 redirect, blocked external 8787/2019, and aggregate-only
relay/Caddy logs with no token/key/prompt/header/upstream URL/client IP. A
phone Chat over HTTPS to this VM was also live-verified on 2026-12-27 after the
user installed Caddy's local root CA and the debug build's debug-only network
security config trusted user-installed CAs; the reply was “relay-ok” badged
“Cloud via relay”. A publicly trusted hostname certificate remains unverified,
and release builds trust system CAs only.

## Tests

```bash
cd relay
npm test
```

The Node test suite (`test/relay.test.mjs`) runs against a fake local Gemini
upstream and a real WebSocket client. It covers fail-closed config, health
metadata, missing/wrong/query credentials, body/schema/image validation, rate
limits per hashed client, forwarded-header trust, global and per-client
concurrency caps, mock and real non-stream/SSE responses, `inline_data` image
forwarding and reasoning separation, generic upstream errors, timeouts, client
aborts, Live WebSocket auth/caps/discard, CLI fail-closed startup, and checks
that logs never contain prompts, image data, tokens, API keys or IPs.

# Lucent Relay

Minimal, self-hosted server that keeps Gemini API keys off the Android client in
relay mode. It provides `/v1/chat` for opt-in cloud answers and a `/v1/live`
WebSocket mock. The app also has an optional direct-provider mode with an
encrypted on-device key; that path bypasses this relay.

> This is a reference scaffold, not a production gateway. Add authentication,
> rate limiting, abuse controls and TLS termination before exposing it publicly.

## What works

- `GET /health` — readiness and whether the relay is in mock mode.
- `POST /v1/chat` — forwards a bounded conversation to the Gemini API when
  `GEMINI_API_KEY` is set; otherwise returns a clearly marked mock response.
  With `"stream": true` the same endpoint returns `text/event-stream` frames with
  `text`/`reasoning` deltas followed by a `done` frame. Mock mode streams its
  placeholder text so the Android client's incremental rendering can be tested
  without a key. Optionally, a user message may include `images` (at most 4;
  JPEG/PNG/WebP/GIF; each base64 payload up to 2,000,000 characters) that the
  app sends only after an explicit one-time cloud-vision consent. The relay
  validates them and forwards them to Gemini as `inline_data`; they are never
  logged or stored by this reference server.
- `WS /v1/live` — accepts the app handshake and streams status only. The Live
  upstream bridge is deliberately **not** enabled: the preview protocol and
  retention posture must be reviewed before audio is forwarded.

## Run locally

Requirements: Node.js 20+.

```bash
cd relay
npm install
cp .env.example .env      # fill in GEMINI_API_KEY locally; .env is gitignored
npm run start:env
```

Or export the secret in the shell:

```bash
GEMINI_API_KEY=... GEMINI_MODEL=gemini-3.5-flash-lite npm start
```

Health check:

```bash
curl http://localhost:8787/health
```

The Android emulator reaches the host at `http://10.0.2.2:8787`. Cleartext is
accepted by **debug builds only** for this loopback/emulator case. Point the app
at an HTTPS origin for device or production testing.

## Privacy and security checklist

- Keep the relay's `GEMINI_API_KEY` in a secret manager or server environment.
  Never put the relay key in the app, `gradle.properties`, `.project-memory/`, or
  a commit. Direct-provider keys typed into the app are a separate opt-in path:
  they are encrypted on-device and are never written into this relay's config.
- Request and response bodies are not logged. Do not add request-body logging;
  it would duplicate sensitive content.
- Set `Cache-Control: no-store` (already applied). Do not enable a CDN cache on
  `/v1/chat`.
- Add authentication at the edge (for example, per-install attestation or a
  signed session token). The sample has no app authentication.
- Add per-user/IP rate limiting and abuse detection. Prefer privacy-preserving
  counters with a short retention window.
- Terminate TLS 1.2+ with a reverse proxy (Caddy, nginx, a cloud load balancer)
  and enable HSTS. Do not deploy the raw HTTP listener to the internet.
- Confirm the upstream model's data-use terms. Set the strongest available
  no-training / zero-retention controls for your account and plan.
- Keep server logs free of prompts, outputs, Authorization headers and full IPs.
  If request metadata is needed, retain it for the shortest possible period.
- `POST /v1/chat` returns generic errors to clients; upstream bodies may echo
  prompts, so they are never forwarded or logged.
- The Live path discards binary audio. Do not silently enable an upstream bridge
  until the privacy register and user disclosure are updated.

## Deployment notes

- Use Node 20+ and run behind TLS.
- Expose only `/health` and the API paths; restrict the admin surface.
- Set a body-size limit in the proxy as well as the app (the relay accepts 6 MB
  to allow up to four bounded images, and enforces 4 MB of base64 total).
- Restart on failure and monitor only aggregate status codes and latency.
- Relay operators are independent data controllers for any upstream processing;
  publish a retention policy that matches actual infrastructure logs.

## App configuration

In Lucent **Settings → Cloud relay**, enter only the HTTPS origin, for example:

```text
https://relay.example.com
```

Do not append API paths or credentials. The app appends `/v1/chat` and `/v1/live`
and rejects URLs containing user info, query strings, or fragments.

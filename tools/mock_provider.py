#!/usr/bin/env python3
"""Local mock of OpenAI- and Anthropic-compatible endpoints for Lucent tests.

Run on the workstation, then: adb reverse tcp:8099 tcp:8099
Point a custom provider at http://127.0.0.1:8099/v1 (debug builds only).

Model names select scenarios:
  *miderr*    -> partial text, then an in-stream error
  *httperr*   -> HTTP 500 JSON error
  *reasoning* -> reasoning delta before the answer
  *empty*     -> no text
  anything    -> normal two-part answer
Requests are appended (without secrets) to $LUCENT_MOCK_LOG
(default: provider-requests.jsonl in the working directory).
"""
import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

LOG = os.environ.get("LUCENT_MOCK_LOG", "provider-requests.jsonl")


def scenario(model):
    m = (model or "").lower()
    for key in ("miderr", "httperr", "reasoning", "empty"):
        if key in m:
            return key
    return "ok"


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *args):
        pass

    def json_response(self, code, obj):
        body = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        self.json_response(200, {"status": "ok", "service": "lucent-mock-provider"})

    def do_POST(self):
        length = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(length)
        try:
            body = json.loads(raw or b"{}")
        except ValueError:
            body = {}

        header_names = sorted({k.lower() for k in self.headers.keys()})
        auth = self.headers.get("Authorization") or self.headers.get("x-api-key") or ""
        record = {
            "path": self.path,
            "model": body.get("model"),
            "stream": bool(body.get("stream")),
            "auth_present": bool(auth),
            "auth_kind": (
                "bearer" if auth.startswith("Bearer ")
                else ("x-api-key" if "x-api-key" in header_names else "none")
            ),
            "auth_len": len(auth),
            "anthropic_version": self.headers.get("anthropic-version"),
            "has_system": "system" in body or "systemInstruction" in body,
            "thinking": body.get("thinking") is not None
                or (isinstance(body.get("generationConfig"), dict)
                    and "thinkingConfig" in body["generationConfig"]),
            "reasoning_effort": body.get("reasoning_effort"),
            "max_tokens": body.get("max_tokens"),
            "max_completion_tokens": body.get("max_completion_tokens"),
            "temperature": body.get("temperature"),
            "key_in_url": "key=" in self.path.lower(),
            "header_names": header_names,
        }
        with open(LOG, "a", encoding="utf-8") as log:
            log.write(json.dumps(record) + "\n")

        anthropic = self.path.rstrip("/").endswith("/messages")
        scenario_name = scenario(body.get("model"))

        if scenario_name == "httperr":
            self.json_response(500, {"error": {"message": "simulated upstream 500"}})
            return

        if not body.get("stream"):
            if anthropic:
                self.json_response(200, {
                    "model": body.get("model"),
                    "content": [{"type": "text", "text": "Mock non-stream reply."}],
                })
            else:
                self.json_response(200, {
                    "model": body.get("model"),
                    "choices": [{
                        "message": {
                            "content": "Mock non-stream reply.",
                            "reasoning_content": "Mock reasoning.",
                        }
                    }],
                })
            return

        self.send_response(200)
        self.send_header("Content-Type", "text/event-stream")
        self.send_header("Cache-Control", "no-cache")
        self.send_header("Connection", "keep-alive")
        self.end_headers()

        def send(data):
            self.wfile.write(("data: " + data + "\n\n").encode())
            self.wfile.flush()

        if anthropic:
            send(json.dumps({
                "type": "message_start",
                "message": {"model": body.get("model")},
            }))
            if scenario_name == "reasoning":
                send(json.dumps({
                    "type": "content_block_delta",
                    "delta": {"type": "thinking_delta", "thinking": "Mock thinking step. "},
                }))
            send(json.dumps({
                "type": "content_block_delta",
                "delta": {"type": "text_delta", "text": "Partial answer."},
            }))
            if scenario_name == "miderr":
                send(json.dumps({
                    "type": "error",
                    "error": {"type": "api_error", "message": "simulated mid-stream failure"},
                }))
                return
            if scenario_name == "empty":
                send(json.dumps({"type": "message_stop"}))
                return
            send(json.dumps({
                "type": "content_block_delta",
                "delta": {"type": "text_delta", "text": " Second part."},
            }))
            send(json.dumps({"type": "message_stop"}))
            return

        if scenario_name == "reasoning":
            send(json.dumps({
                "model": body.get("model"),
                "choices": [{"delta": {"reasoning_content": "Mock reasoning step. "}}],
            }))
        send(json.dumps({
            "model": body.get("model"),
            "choices": [{"delta": {"content": "Partial answer."}}],
        }))
        if scenario_name == "miderr":
            send(json.dumps({"error": {"message": "simulated mid-stream failure"}}))
            return
        if scenario_name == "empty":
            send("[DONE]")
            return
        send(json.dumps({
            "choices": [{"delta": {"content": " Second part."}}],
        }))
        send("[DONE]")


if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", 8099), Handler).serve_forever()

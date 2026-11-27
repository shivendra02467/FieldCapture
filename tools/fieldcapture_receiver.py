#!/usr/bin/env python3
"""Loopback-only development receiver for FieldCapture multipart uploads."""

from __future__ import annotations

import argparse
import json
import re
import tempfile
import uuid
from email import policy
from email.parser import BytesParser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any

MAX_REQUEST_BYTES = 100 * 1024 * 1024
EVIDENCE_NAME = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.jpg$")


def _atomic_write(path: Path, data: bytes) -> None:
    temporary_path: Path | None = None
    try:
        with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as temporary:
            temporary.write(data)
            temporary.flush()
            temporary_path = Path(temporary.name)
        temporary_path.replace(path)
    finally:
        if temporary_path is not None:
            temporary_path.unlink(missing_ok=True)


def _parse_multipart(content_type: str, body: bytes) -> list[Any]:
    message = BytesParser(policy=policy.default).parsebytes(
        f"Content-Type: {content_type}\r\nMIME-Version: 1.0\r\n\r\n".encode("ascii") + body
    )
    if not message.is_multipart():
        raise ValueError("Request body is not multipart.")
    return list(message.iter_parts())


def make_handler(output_directory: Path) -> type[BaseHTTPRequestHandler]:
    class FieldCaptureHandler(BaseHTTPRequestHandler):
        server_version = "FieldCaptureReceiver/1.0"

        def do_POST(self) -> None:
            if self.path != "/upload":
                self.send_error(404, "Use POST /upload.")
                return
            try:
                content_length = int(self.headers.get("Content-Length", "0"))
                if content_length <= 0 or content_length > MAX_REQUEST_BYTES:
                    raise ValueError("Content-Length must be between 1 byte and 100 MiB.")
                content_type = self.headers.get("Content-Type", "")
                if not content_type.startswith("multipart/form-data;"):
                    raise ValueError("Content-Type must be multipart/form-data.")
                parts = _parse_multipart(content_type, self.rfile.read(content_length))
                job = None
                evidence: list[tuple[str, bytes]] = []
                for part in parts:
                    name = part.get_param("name", header="content-disposition")
                    payload = part.get_payload(decode=True) or b""
                    if name == "job":
                        job = json.loads(payload)
                    elif isinstance(name, str) and name.startswith("evidence"):
                        evidence.append((part.get_filename() or "", payload))
                if not isinstance(job, dict) or not isinstance(job.get("jobId"), str):
                    raise ValueError('Multipart part "job" must contain a jobId.')
                job_id = str(uuid.UUID(job["jobId"]))
                if job_id != job["jobId"].lower():
                    raise ValueError("jobId must be a canonical UUID.")
                for filename, _ in evidence:
                    if not EVIDENCE_NAME.fullmatch(filename):
                        raise ValueError(f"Invalid evidence filename: {filename!r}.")

                job_directory = (output_directory / job_id).resolve()
                if output_directory.resolve() not in job_directory.parents:
                    raise ValueError("Invalid job output path.")
                job_directory.mkdir(parents=True, exist_ok=True)
                for filename, data in evidence:
                    _atomic_write(job_directory / filename, data)
                _atomic_write(
                    job_directory / "job.json",
                    (json.dumps(job, indent=2, ensure_ascii=False) + "\n").encode("utf-8"),
                )
                response = json.dumps({"jobId": job_id, "evidenceCount": len(evidence)}).encode()
                self.send_response(200)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(response)))
                self.end_headers()
                self.wfile.write(response)
            except (ValueError, json.JSONDecodeError, UnicodeDecodeError) as error:
                body = json.dumps({"error": str(error)}).encode()
                self.send_response(400)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)
            except OSError as error:
                body = json.dumps({"error": str(error)}).encode()
                self.send_response(500)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)

        def log_message(self, format: str, *args: Any) -> None:
            print(f"{self.address_string()} - {format % args}")

    return FieldCaptureHandler


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="127.0.0.1", help="Bind address; defaults to loopback only")
    parser.add_argument("--port", type=int, default=8080)
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("fieldcapture-uploads"),
        help="Directory for received job JSON and evidence",
    )
    args = parser.parse_args()
    if args.host not in ("127.0.0.1", "::1", "localhost"):
        parser.error("This development receiver only binds to loopback addresses.")
    args.output.mkdir(parents=True, exist_ok=True)
    server = ThreadingHTTPServer((args.host, args.port), make_handler(args.output))
    print(f"Listening at http://{args.host}:{args.port}/upload; saving under {args.output.resolve()}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopping FieldCapture receiver.")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()

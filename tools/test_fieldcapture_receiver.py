import http.client
import json
import tempfile
import threading
import unittest
import uuid
from http.server import ThreadingHTTPServer
from pathlib import Path

from fieldcapture_receiver import make_handler


class FieldCaptureReceiverTest(unittest.TestCase):
    def test_accepts_job_and_uuid_named_evidence(self):
        with tempfile.TemporaryDirectory() as temporary_directory:
            output = Path(temporary_directory)
            server = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(output))
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            job_id = str(uuid.uuid4())
            capture_id = str(uuid.uuid4())
            boundary = "fieldcapture-test-boundary"
            job = {
                "schemaVersion": 1,
                "revision": 1,
                "jobId": job_id,
                "captures": [],
                "lineItems": [],
            }
            body = (
                f"--{boundary}\r\n"
                'Content-Disposition: form-data; name="job"\r\n'
                "Content-Type: application/json\r\n\r\n"
                f"{json.dumps(job)}\r\n"
                f"--{boundary}\r\n"
                f'Content-Disposition: form-data; name="evidence0"; filename="{capture_id}.jpg"\r\n'
                "Content-Type: image/jpeg\r\n\r\n"
            ).encode() + b"jpeg test fixture" + f"\r\n--{boundary}--\r\n".encode()

            try:
                connection = http.client.HTTPConnection("127.0.0.1", server.server_port)
                connection.request(
                    "POST",
                    "/upload",
                    body=body,
                    headers={"Content-Type": f"multipart/form-data; boundary={boundary}"},
                )
                response = connection.getresponse()

                self.assertEqual(200, response.status)
                self.assertEqual(1, json.loads(response.read())["evidenceCount"])
                self.assertTrue((output / job_id / "job.json").is_file())
                self.assertEqual(
                    b"jpeg test fixture",
                    (output / job_id / f"{capture_id}.jpg").read_bytes(),
                )
            finally:
                server.shutdown()
                server.server_close()
                thread.join(timeout=2)


if __name__ == "__main__":
    unittest.main()

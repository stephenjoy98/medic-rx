#!/usr/bin/env python3
"""Stands in for Health Canada's Drug Product Database in the emulator test, with its real answers about one ordinary product.

    tools/fake_health_canada.py [port]

The first question fails and the later ones take their time, as on a bad connection: the package form has to ask again by
itself, and fill in what comes. It also keeps the test from failing when the real service can't be reached. Debug builds ask
here after `am start … --es drug_api http://10.0.2.2:<port>` (see DebugScan.kt).
"""
import json
import pathlib
import sys
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8092
DRUG = {"drug_code": 75884, "class_name": "Human", "drug_identification_number": "02273357", "brand_name": "MAXIMUM STRENGTH PEPCID AC",
        "descriptor": "FILM-COATED", "number_of_ais": "1", "ai_group_no": "0118722001", "company_name": "KENVUE CANADA INC."}
PART = {"dosage_unit": "", "dosage_value": "", "drug_code": 75884, "ingredient_name": "FAMOTIDINE", "strength": "20", "strength_unit": "MG"}
asked = 0
# In place of Google Images (--es image_search http://10.0.2.2:<port>/images?q=): one picture that fills the page.
IMAGES = b"<meta name=viewport content='width=device-width'><body style='margin:0'><p>Results</p><a href='/shop'><img src='/box.png' style='width:100%'></a>"


# In place of GitHub's releases (--es releases http://10.0.2.2:<port>/releases): notes long enough to scroll, and a download that
# breaks off after a few seconds, so nothing gets installed.
SIZE = 2_000_000
RELEASE = {
    "tag_name": "v0.99.0-beta.1", "draft": False, "html_url": "",
    "body": "### Added\n\n" + "".join(f"- **Made-up feature {n}**: a line about it that is long enough\n  to go over two lines.\n" for n in range(1, 13))
            + "\n### Fixed\n\n- The last line of the notes.\n\n---\n<!-- build: 0000000 -->",
    "assets": [{"name": "medicrx-0.99.0-debug.apk", "size": SIZE, "browser_download_url": f"http://10.0.2.2:{PORT}/apk"}],
}


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        global asked
        url = urlparse(self.path)
        q = parse_qs(url.query)
        if url.path in ("/images", "/box.png"):
            page = url.path == "/images"
            body = IMAGES if page else (pathlib.Path(__file__).parent / "smoke/barcode.png").read_bytes()
            self.send_response(200)
            self.send_header("Content-Type", "text/html" if page else "image/png")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return
        if url.path == "/apk":
            self.send_response(200)
            self.send_header("Content-Length", str(SIZE))
            self.end_headers()
            for _ in range(16):
                self.wfile.write(bytes(SIZE // 20))
                time.sleep(0.5)
            self.close_connection = True
            return
        code, rows = 200, []
        if url.path.startswith("/releases"):
            rows = RELEASE if url.path.endswith("/latest") else [RELEASE]
        elif url.path.startswith("/drugproduct"):
            asked += 1
            if asked == 1:
                code = 503
            else:
                time.sleep(4)
                rows = [DRUG] if q.get("din") == [DRUG["drug_identification_number"]] else []
        elif url.path.startswith("/activeingredient"):
            rows = [PART] if q.get("id") == [str(PART["drug_code"])] else []
        body = json.dumps(rows).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


ThreadingHTTPServer(("", PORT), Handler).serve_forever()

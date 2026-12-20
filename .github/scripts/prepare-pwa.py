from pathlib import Path
import os
import subprocess

public = Path("public")
index = public / "index.html"
html = index.read_text(encoding="utf-8")
if 'src="./pwa.js"' not in html:
    if "</body>" not in html:
        raise ValueError("Missing closing body tag")
    html = html.replace("</body>", '<script src="./pwa.js"></script>\n</body>', 1)
index.write_text(html, encoding="utf-8")
worker = public / "sw.js"
worker.write_text(worker.read_text(encoding="utf-8").replace("__BUILD_ID__", os.environ.get("GITHUB_SHA", "local")), encoding="utf-8")
subprocess.run(["convert", str(public / "icon-192.png"), "-resize", "512x512!", str(public / "icon-512.png")], check=True)

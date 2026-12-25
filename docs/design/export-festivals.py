"""Export local Canvas illustrations. Run with Python Playwright and Chrome."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import base64
import json
import sys

repo = Path(__file__).resolve().parents[2]
design = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(__file__).with_name('festivals.html')
out = repo / 'app/src/main/assets/festivals'
out.mkdir(parents=True, exist_ok=True)
script = Path(__file__).with_name('festival-atlas.js').read_text(encoding='utf8')
with sync_playwright() as pw:
    browser = pw.chromium.launch(channel='chrome', args=['--enable-unsafe-swiftshader'])
    page = browser.new_page()
    page.goto(design.as_uri() + '?still=8')
    for key in page.evaluate("FESTIVALS.filter(f=>f.shape && f.air!=='snow').map(f=>f.id)"):
        print(key, flush=True)
        result = page.evaluate(script, key)
        (out / (key + '.webp')).write_bytes(base64.b64decode(result['image']))
        (out / (key + '.json')).write_text(json.dumps(result['data'], separators=(',', ':')) + '\n', encoding='utf8')
    browser.close()

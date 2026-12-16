import io, json, re, time
from pathlib import Path
import requests
from requests.adapters import HTTPAdapter
from urllib3.util.retry import Retry
from PIL import Image

API = "https://commons.wikimedia.org/w/api.php"
OUT = Path("app/src/main/assets/flowers")
OUT.mkdir(parents=True, exist_ok=True)
HEADERS = {"User-Agent": "FlowerGramOfflineApp/1.1 (offline flower gallery; contact: project maintainer)"}
session = requests.Session()
session.headers.update(HEADERS)
retry = Retry(total=6, connect=6, read=6, status=6, backoff_factor=2, status_forcelist=(429, 500, 502, 503, 504), allowed_methods=("GET",), respect_retry_after_header=True)
session.mount("https://", HTTPAdapter(max_retries=retry))

def clean(value):
    return re.sub(r"<[^>]+>", "", str(value or "")).strip()

def permitted(meta):
    short = clean((meta.get("LicenseShortName") or {}).get("value", "")).lower()
    terms = clean((meta.get("UsageTerms") or {}).get("value", "")).lower()
    text = short + " " + terms
    return (
        "cc0" in text or "public domain" in text or
        "cc by" in text or "creative commons attribution" in text
    )

records, seen = [], set()
offset = None
queries = ["flower", "flowers", "blossom", "botanical flower", "rose flower"]

for query in queries:
    while len(records) < 150:
        params = {
            "action": "query", "format": "json", "list": "search",
            "srnamespace": 6, "srsearch": query, "srlimit": 50
        }
        if offset:
            params["sroffset"] = offset
        response = session.get(API, params=params, timeout=45)
        response.raise_for_status()
        data = response.json()
        titles = [item["title"] for item in data.get("query", {}).get("search", [])
                  if item.get("title") and item["title"] not in seen]
        seen.update(titles)

        for start in range(0, len(titles), 20):
            batch = titles[start:start + 20]
            if not batch:
                continue
            info_response = session.get(API, params={
                "action": "query", "format": "json", "prop": "imageinfo",
                "iiprop": "url|extmetadata", "iiurlwidth": 1000,
                "titles": "|".join(batch)
            }, timeout=45)
            info_response.raise_for_status()
            pages = info_response.json().get("query", {}).get("pages", {})
            for page in sorted(pages.values(), key=lambda p: p.get("title", "")):
                if len(records) >= 150:
                    break
                info = (page.get("imageinfo") or [{}])[0]
                meta = info.get("extmetadata") or {}
                if not permitted(meta):
                    continue
                url = info.get("thumburl") or info.get("url")
                if not url:
                    continue
                try:
                    image_response = session.get(url, timeout=60)
                    image_response.raise_for_status()
                    time.sleep(0.7)
                    if len(image_response.content) < 12000:
                        continue
                    image = Image.open(io.BytesIO(image_response.content)).convert("RGB")
                    image.thumbnail((1400, 1800))
                    index = len(records) + 1
                    filename = f"flower_{index:03d}.jpg"
                    image.save(OUT / filename, "JPEG", quality=86, optimize=True)
                    records.append({
                        "index": index,
                        "title": page.get("title", ""),
                        "license": clean((meta.get("LicenseShortName") or {}).get("value", "")) or clean((meta.get("UsageTerms") or {}).get("value", "")),
                        "artist": clean((meta.get("Artist") or {}).get("value", "")),
                        "source": info.get("descriptionurl", ""),
                        "file": filename
                    })
                    print(f"{len(records)}/150 {page.get('title')} ")
                except Exception as exc:
                    print("Skipped image:", page.get("title"), str(exc)[:160])

        continuation = data.get("continue", {})
        offset = continuation.get("sroffset")
        if not offset or not titles:
            break
    offset = None
    if len(records) >= 150:
        break

if len(records) != 150:
    raise SystemExit(f"Only {len(records)} openly licensed flower photos were downloaded after automatic retry; refusing to publish an incomplete gallery.")

credits = Path("app/src/main/assets/flower_credits.json")
credits.write_text(json.dumps(records, ensure_ascii=False, indent=2), encoding="utf-8")
print("Downloaded 150 licensed flower photos successfully.")

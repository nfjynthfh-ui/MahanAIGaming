import hashlib
import io
import json
import re
import time
from pathlib import Path

import requests
from PIL import Image, UnidentifiedImageError
from requests.adapters import HTTPAdapter
from urllib3.util.retry import Retry

API = "https://commons.wikimedia.org/w/api.php"
OUT = Path("app/src/main/assets/flowers")
OUT.mkdir(parents=True, exist_ok=True)
HEADERS = {
    "User-Agent": "FlowerGramOfflineApp/1.2 (offline flower gallery; educational personal project)"
}
session = requests.Session()
session.headers.update(HEADERS)
retry = Retry(
    total=8,
    connect=8,
    read=8,
    status=8,
    backoff_factor=2,
    status_forcelist=(429, 500, 502, 503, 504),
    allowed_methods=frozenset(["GET"]),
    respect_retry_after_header=True,
)
session.mount("https://", HTTPAdapter(max_retries=retry))


def clean(value):
    return re.sub(r"<[^>]+>", "", str(value or "")).strip()


def permitted(meta):
    short = clean((meta.get("LicenseShortName") or {}).get("value", "")).lower()
    terms = clean((meta.get("UsageTerms") or {}).get("value", "")).lower()
    license_text = short + " " + terms
    # Keep only licenses that allow redistribution in an offline app.
    return any(token in license_text for token in (
        "cc0", "public domain", "cc by", "creative commons attribution"
    ))


# Search many flower families instead of relying on five broad searches.
QUERIES = [
    "flower", "flowers", "flower close up", "flower macro", "flower garden",
    "wildflower", "wild flowers", "rose flower", "tulip flower", "sunflower",
    "orchid flower", "daisy flower", "lotus flower", "lily flower",
    "peony flower", "hibiscus flower", "lavender flower", "cherry blossom",
    "magnolia flower", "iris flower", "poppy flower", "camellia flower",
    "jasmine flower", "dahlia flower", "gerbera flower", "marigold flower",
    "bluebell flower", "crocus flower", "anemone flower", "hydrangea flower",
    "carnation flower", "plumeria flower", "passion flower", "foxglove flower",
    "clematis flower", "cosmos flower", "zinnia flower", "flowering plant",
    "botanical flower photography", "pink flower", "purple flower",
    "white flower", "red flower", "yellow flower"
]

records = []
seen_titles = set()
seen_hashes = set()
download_failures = 0


def fetch_json(params):
    # Wikimedia sometimes returns a temporary search-busy JSON error with HTTP 200.
    # Retry those API-level errors as well as network/HTTP failures.
    params = dict(params)
    params.setdefault("maxlag", 5)
    last_error = None
    for attempt in range(10):
        try:
            response = session.get(API, params=params, timeout=(20, 90))
            response.raise_for_status()
            payload = response.json()
            error = payload.get("error")
            if not error:
                return payload
            code = str(error.get("code", ""))
            if code not in (
                "cirrussearch-too-busy-error", "maxlag", "ratelimited",
                "readonly", "internal_api_error_DBConnectionError"
            ):
                raise RuntimeError("Wikimedia API error: " + str(error))
            last_error = RuntimeError("Temporary Wikimedia API error: " + str(error))
        except (requests.RequestException, ValueError) as exc:
            last_error = exc
        delay = min(60, 3 * (2 ** attempt))
        print(f"Wikimedia API temporarily unavailable; retry {attempt + 1}/10 in {delay}s", flush=True)
        time.sleep(delay)
    raise RuntimeError(f"Wikimedia API did not recover after 10 retries: {last_error}")


for query in QUERIES:
    if len(records) >= 150:
        break
    offset = None
    pages_seen_for_query = 0
    while len(records) < 150 and pages_seen_for_query < 8:
        params = {
            "action": "query",
            "format": "json",
            "list": "search",
            "srnamespace": 6,
            "srsearch": query,
            "srlimit": 50,
        }
        if offset:
            params["sroffset"] = offset
        data = fetch_json(params)
        pages_seen_for_query += 1
        search_items = data.get("query", {}).get("search", [])
        titles = [
            item["title"] for item in search_items
            if item.get("title") and item["title"] not in seen_titles
        ]
        seen_titles.update(titles)

        for start in range(0, len(titles), 20):
            if len(records) >= 150:
                break
            batch = titles[start:start + 20]
            if not batch:
                continue
            info_data = fetch_json({
                "action": "query",
                "format": "json",
                "prop": "imageinfo",
                "iiprop": "url|mime|size|extmetadata",
                "iiurlwidth": 1200,
                "titles": "|".join(batch),
            })
            image_pages = info_data.get("query", {}).get("pages", {})
            for page in sorted(image_pages.values(), key=lambda p: p.get("title", "")):
                if len(records) >= 150:
                    break
                info = (page.get("imageinfo") or [{}])[0]
                mime = (info.get("mime") or "").lower()
                if not mime.startswith("image/") or mime in ("image/svg+xml", "image/gif"):
                    continue
                if not permitted(info.get("extmetadata") or {}):
                    continue
                url = info.get("thumburl") or info.get("url")
                if not url:
                    continue
                try:
                    image_response = session.get(url, timeout=(20, 90))
                    image_response.raise_for_status()
                    if len(image_response.content) < 12000:
                        continue
                    digest = hashlib.sha256(image_response.content).hexdigest()
                    if digest in seen_hashes:
                        continue
                    with Image.open(io.BytesIO(image_response.content)) as source_image:
                        if source_image.width < 350 or source_image.height < 350:
                            continue
                        image = source_image.convert("RGB")
                        image.thumbnail((1400, 1800))
                        index = len(records) + 1
                        filename = f"flower_{index:03d}.jpg"
                        image.save(OUT / filename, "JPEG", quality=86, optimize=True)
                    seen_hashes.add(digest)
                    meta = info.get("extmetadata") or {}
                    records.append({
                        "index": index,
                        "title": page.get("title", ""),
                        "license": clean((meta.get("LicenseShortName") or {}).get("value", "")) or clean((meta.get("UsageTerms") or {}).get("value", "")),
                        "artist": clean((meta.get("Artist") or {}).get("value", "")),
                        "source": info.get("descriptionurl", ""),
                        "file": filename,
                    })
                    print(f"{len(records)}/150 {page.get('title', '')}", flush=True)
                    time.sleep(0.35)
                except (requests.RequestException, UnidentifiedImageError, OSError, ValueError) as exc:
                    download_failures += 1
                    print("Skipped image:", page.get("title", ""), str(exc)[:180], flush=True)
                    time.sleep(min(2 + download_failures, 10))

        continuation = data.get("continue", {})
        offset = continuation.get("sroffset")
        if not offset or not search_items:
            break

if len(records) != 150:
    raise SystemExit(
        f"Only {len(records)} unique, openly licensed raster flower photos were downloaded "
        f"after searching {len(QUERIES)} flower terms; refusing to publish an incomplete gallery."
    )

credits = Path("app/src/main/assets/flower_credits.json")
credits.write_text(json.dumps(records, ensure_ascii=False, indent=2), encoding="utf-8")
print("Downloaded and verified 150 licensed flower photos successfully.", flush=True)

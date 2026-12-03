#!/usr/bin/env python3
"""
Rekam golden traffic dari service Python fin-studio menjadi parity-fixtures/*.json.

Jalankan terhadap service Python di atas salinan database, dengan LLM provider diarahkan ke WireMock yang memutar ulang
respons LLM rekaman, supaya output deterministik. Butuh paket `httpx` (sudah ada di venv repo Python).

    PYTHON_BASE_URL=https://<python-host> \
    python tools/parity/record.py --requests tools/parity/requests.json --out parity-fixtures

Placeholder {nama} pada path/body/query diisi dari nilai yang di-"capture" respons sebelumnya
({run_id} selalu tersedia). Fixture menyimpan request TEMPLATE, sehingga replay Java memakai ID miliknya sendiri.
"""
import argparse
import json
import os
import pathlib
import time

import httpx


def fill(value, variables):
    if isinstance(value, str):
        for key, val in variables.items():
            value = value.replace("{" + key + "}", str(val))
        return value
    if isinstance(value, list):
        return [fill(v, variables) for v in value]
    if isinstance(value, dict):
        return {k: fill(v, variables) for k, v in value.items()}
    return value


def parse_sse(text):
    events = []
    for frame in text.split("\n\n"):
        if not frame.strip():
            continue
        data = frame[len("data: "):] if frame.startswith("data: ") else frame
        try:
            events.append(json.loads(data))
        except json.JSONDecodeError:
            events.append(data)
    return events


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--requests", default="tools/parity/requests.json")
    parser.add_argument("--out", default="parity-fixtures")
    args = parser.parse_args()

    base_url = os.environ["PYTHON_BASE_URL"].rstrip("/")
    specs = json.loads(pathlib.Path(args.requests).read_text(encoding="utf-8"))
    out = pathlib.Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    variables = {"run_id": str(int(time.time()))}

    with httpx.Client(base_url=base_url, timeout=900, follow_redirects=True) as client:
        for spec in specs:
            request = {k: spec.get(k) for k in ("method", "path", "query", "body")}
            response = client.request(
                spec["method"],
                fill(spec["path"], variables),
                params=fill(spec.get("query"), variables),
                json=fill(spec.get("body"), variables) if "body" in spec else None,
            )
            content_type = response.headers.get("content-type", "")
            if spec.get("sse"):
                body = parse_sse(response.text)
            elif "application/json" in content_type:
                body = response.json()
            else:
                body = response.text
            for name, key in (spec.get("capture") or {}).items():
                if isinstance(body, dict) and key in body:
                    variables[name] = body[key]
            fixture = {
                "name": spec["name"],
                "request": request,
                "sse": bool(spec.get("sse")),
                "compare_html": bool(spec.get("compare_html")),
                "capture": spec.get("capture") or {},
                "response": {"status": response.status_code, "content_type": content_type, "body": body},
            }
            (out / f"{spec['name']}.json").write_text(
                json.dumps(fixture, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
            print(f"{spec['name']}: {response.status_code}")


if __name__ == "__main__":
    main()

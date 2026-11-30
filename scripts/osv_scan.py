from __future__ import annotations

import json
import re
import sys
import urllib.request
from urllib.parse import quote
from pathlib import Path


TREE_LINE = re.compile(
    r"^(?:\[INFO\]\s+)?[|+\\\-\s]*[+\\-]\s+"
    r"(?P<group>[^:]+):(?P<artifact>[^:]+):jar:(?P<version>[^:]+):"
)


def parse_dependencies(path: Path) -> list[dict[str, str]]:
    dependencies: dict[tuple[str, str, str], dict[str, str]] = {}
    raw = path.read_bytes()
    text = raw.decode("utf-16") if raw.startswith(b"\xff\xfe") else raw.decode("utf-8")
    for line in text.splitlines():
        match = TREE_LINE.search(line)
        if not match:
            continue
        group = match.group("group")
        artifact = match.group("artifact")
        version = match.group("version")
        dependencies[(group, artifact, version)] = {
            "package": {"ecosystem": "Maven", "name": f"{group}:{artifact}"},
            "version": version,
        }
    return sorted(dependencies.values(), key=lambda item: item["package"]["name"])


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: python scripts/osv_scan.py <dependency-tree.log>")
        return 2

    tree_path = Path(sys.argv[1])
    dependencies = parse_dependencies(tree_path)
    if not dependencies:
        print("No Maven dependencies were parsed.")
        return 2

    request = urllib.request.Request(
        "https://api.osv.dev/v1/querybatch",
        data=json.dumps({"queries": dependencies}).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(request, timeout=30) as response:
        payload = json.loads(response.read().decode("utf-8"))

    vulnerable = 0
    details: list[str] = []
    for dependency, result in zip(dependencies, payload.get("results", []), strict=True):
        vulnerabilities = result.get("vulns", [])
        if not vulnerabilities:
            continue
        vulnerable += 1
        coordinate = (
            f"{dependency['package']['name']}:{dependency['version']}"
        )
        for vulnerability in vulnerabilities:
            identifier = vulnerability.get("id", "UNKNOWN")
            detail = fetch_detail(identifier)
            severity = (
                detail.get("database_specific", {}).get("severity")
                or "UNKNOWN"
            )
            fixed_versions = sorted({
                event["fixed"]
                for affected in detail.get("affected", [])
                for range_item in affected.get("ranges", [])
                for event in range_item.get("events", [])
                if event.get("fixed")
            })
            fixed_text = ", ".join(fixed_versions) if fixed_versions else "none"
            details.append(
                f"{coordinate} | {identifier} | severity={severity} | "
                f"fixed={fixed_text} | {detail.get('summary', '')}"
            )

    print(f"OSV_SCANNED_DEPENDENCIES={len(dependencies)}")
    print(f"OSV_VULNERABLE_DEPENDENCIES={vulnerable}")
    if details:
        print("\n".join(details))
        return 1
    print("No known vulnerabilities were reported for the supplied Maven coordinates.")
    return 0


def fetch_detail(identifier: str) -> dict:
    url = f"https://api.osv.dev/v1/vulns/{quote(identifier)}"
    with urllib.request.urlopen(url, timeout=30) as response:
        return json.loads(response.read().decode("utf-8"))


if __name__ == "__main__":
    raise SystemExit(main())

from __future__ import annotations

import re
import sys
from pathlib import Path
from urllib.parse import unquote, urlparse


ROOT = Path(__file__).resolve().parents[1]
LINK_PATTERN = re.compile(r"(?<!!)\[[^\]]+\]\(([^)]+)\)")


def local_target(source: Path, raw_target: str) -> Path | None:
    target = raw_target.strip().strip("<>")
    if target.startswith("#"):
        return None
    parsed = urlparse(target)
    if parsed.scheme in {"http", "https", "mailto"}:
        return None
    path_text = unquote(target.split("#", 1)[0])
    if not path_text:
        return None
    return (source.parent / path_text).resolve()


def main() -> int:
    errors: list[str] = []
    checked = 0
    for document in sorted(ROOT.rglob("*.md")):
        if any(part in {".git", "target", "node_modules"} for part in document.parts):
            continue
        text = document.read_text(encoding="utf-8")
        for raw_target in LINK_PATTERN.findall(text):
            target = local_target(document, raw_target)
            if target is None:
                continue
            checked += 1
            if not target.exists():
                relative = document.relative_to(ROOT)
                errors.append(f"{relative}: missing local link target -> {raw_target}")

    if errors:
        print("\n".join(errors))
        print(f"FAILED: {len(errors)} broken link(s), {checked} local link(s) checked.")
        return 1

    print(f"OK: {checked} local documentation link(s) checked.")
    return 0


if __name__ == "__main__":
    sys.exit(main())

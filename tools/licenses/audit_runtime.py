"""Cross-checks the shipped runtime dependencies against the CycloneDX SBOM.

Usage (from the repository root):

    ./gradlew :app:bilanpdf-reader:dependencies --configuration releaseRuntimeClasspath > runtime-deps.txt
    ./gradlew cyclonedxBom
    python tools/licenses/audit_runtime.py runtime-deps.txt legal/SBOM/bom.json

It prints the license of every component that actually ships in the reader
APK, grouped by license, and flags components missing from the SBOM.
"""

import json
import re
import sys
from collections import defaultdict

COORDINATE = re.compile(
    r"(?:---|\+---|\\---)\s+([\w.\-]+):([\w.\-]+):([\w.\-]+)(?:\s+->\s+([\w.\-]+))?"
)


def runtime_coordinates(path: str) -> set[tuple[str, str, str]]:
    text = open(path, encoding="utf-8", errors="replace").read()
    coords = set()
    for match in COORDINATE.finditer(text):
        group, name, version, upgraded = match.groups()
        if group in ("project",):
            continue
        coords.add((group, name, upgraded or version))
    return coords


def sbom_index(path: str) -> dict[tuple[str, str], list[str]]:
    document = json.load(open(path, encoding="utf-8"))
    index: dict[tuple[str, str], list[str]] = {}
    for component in document.get("components", []):
        key = (component.get("group", ""), component.get("name", ""))
        licenses = []
        for entry in component.get("licenses") or []:
            if "license" in entry:
                license_entry = entry["license"]
                licenses.append(
                    license_entry.get("id") or license_entry.get("name") or "?"
                )
            elif "expression" in entry:
                licenses.append(entry["expression"])
        index.setdefault(key, []).extend(licenses or ["NO-LICENSE"])
    return index


def main() -> int:
    if len(sys.argv) != 3:
        print(__doc__)
        return 2

    coords = runtime_coordinates(sys.argv[1])
    index = sbom_index(sys.argv[2])

    groups: dict[str, list[str]] = defaultdict(list)
    missing = []
    for group, name, version in sorted(coords):
        licenses = index.get((group, name))
        if not licenses:
            missing.append(f"{group}:{name}:{version}")
            continue
        for license_name in licenses:
            groups[license_name].append(f"{group}:{name}:{version}")

    print(f"runtime components: {len(coords)}")
    for license_name in sorted(groups, key=lambda key: (-len(groups[key]), key)):
        items = groups[license_name]
        print(f"\n## {license_name} ({len(items)})")
        for item in sorted(items):
            print("  ", item)

    if missing:
        print("\nnot found in SBOM:")
        for item in missing:
            print("  ", item)

    risky = [
        name
        for name in groups
        if any(token in name.upper() for token in ("GPL", "MPL", "EPL", "CC-BY-NC", "NO-LICENSE"))
    ]
    print("\nlicense groups needing review:", risky)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

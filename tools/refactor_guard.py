#!/usr/bin/env python3
"""Capture or compare fresh JUnit, JaCoCo and PIT results. Python 3.10+, no dependencies."""
import argparse
from collections import Counter
import json
from pathlib import Path
import subprocess
import sys
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / "build"


def measure():
    wrapper = ["gradlew.bat"] if sys.platform == "win32" else ["sh", "./gradlew"]
    subprocess.run([*wrapper, "clean", "test", "jar", "jacocoTestReport", "mutationTest"],
                   cwd=ROOT, check=True)
    tests = []
    for report in sorted((BUILD / "test-results/test").glob("TEST-*.xml")):
        suite = ET.parse(report).getroot()
        if any(int(suite.get(key, 0)) for key in ("failures", "errors", "skipped")):
            raise SystemExit(f"Failed or skipped tests in {report}")
        tests.extend(f"{case.get('classname')}::{case.get('name')}" for case in suite.findall("testcase"))
    if not tests:
        raise SystemExit("Missing JUnit results")
    coverage = ET.parse(BUILD / "reports/jacoco/test/jacocoTestReport.xml").getroot()
    scores = {}
    for key in ("LINE", "BRANCH"):
        item = coverage.find(f"counter[@type='{key}']")
        hit = int(item.attrib["covered"])
        scores[key] = hit / (hit + int(item.attrib["missed"]))
    mutations = ET.parse(BUILD / "reports/pit/mutations.xml").getroot()
    statuses = Counter(m.get("status") for m in mutations)
    if not statuses or set(statuses) - {"KILLED", "SURVIVED", "NO_COVERAGE"}:
        raise SystemExit(f"Incomplete mutation run: {statuses}")
    scores["PIT"] = statuses["KILLED"] / len(mutations)
    sources = (ROOT / "src/main/java").rglob("*.java")
    jar, = (BUILD / "libs").glob("MythicExpansion-*.jar")
    return {"tests": sorted(tests), "scores": scores, "mutations": dict(statuses),
            "targets": sorted({m.findtext("mutatedClass") for m in mutations}),
            "java_lines": sum(len(p.read_text(encoding="utf-8").splitlines()) for p in sources),
            "jar_bytes": jar.stat().st_size}


def compare(before, after):
    removed = Counter(before["tests"]) - Counter(after["tests"])
    for test in removed:
        print("Missing or renamed test:", test)
    issues = bool(removed)
    if before["targets"] != after["targets"]:
        print("PIT class selection changed. Review the scope before replacing the baseline.")
        issues = True
    for key, old in before["scores"].items():
        new = after["scores"][key]
        print(f"{key}: {old:.3%} -> {new:.3%}")
        issues |= new < old
    for key in ("java_lines", "jar_bytes"):
        print(f"{key}: {before[key]} -> {after[key]} ({after[key]-before[key]:+})")
    return int(issues)


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("action", choices=["save", "compare"])
    cli.add_argument("file", nargs="?", type=Path, default=ROOT / ".gradle/refactor-baseline.json")
    args = cli.parse_args()
    path = args.file.resolve()
    if path.is_relative_to(BUILD):
        cli.error("Keep the baseline outside build/ because clean removes it.")
    if args.action == "save":
        if path.exists():
            cli.error("Baseline already exists. Choose a new file so the reference survives.")
        data = measure()
        with path.open("x", encoding="utf-8") as out:
            json.dump(data, out, indent=2, ensure_ascii=False)
        print(f"Saved {len(data['tests'])} tests to {path}")
        return 0
    if not path.is_file():
        cli.error("Missing baseline. Run save on the reference version first.")
    before = json.loads(path.read_text(encoding="utf-8"))
    return compare(before, measure())


if __name__ == "__main__":
    sys.exit(main())

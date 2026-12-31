"""Run the pack input regression in a disposable Gradle project, without editing user packs."""
import argparse
from pathlib import Path
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
TASKS = ("test", "quickCheck")
PACK = Path("packs/regression-probe/MythicExpansion/weapons")
GOOD = """weapons:
  Probe:
    fallbackMaterial: NETHERITE_AXE
    forms: [DEFAULT]
    defaultForm: DEFAULT
    triggers:
      LEFT_CLICK:
        skill: Probe_Cleave
        cooldown: 0.45
"""


def run(project, options, tasks, *, force=False):
    command = [str(ROOT / "gradlew"), "-p", str(project), "--console=plain",
               "--no-build-cache", "--continue", "--max-workers=2"]
    if options.offline:
        command.append("--offline")
    for task in tasks:
        command.extend([task, "--tests", "*PackInputTest"])
        if force:
            command.append("--rerun")
    result = subprocess.run(command, cwd=project, text=True, stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT)
    reports = {}
    for task in tasks:
        report = project / f"build/test-results/{task}/TEST-dev.mythicexpansion.contract.PackInputTest.xml"
        if not report.is_file() or f"> Task :{task}" not in result.stdout:
            raise RuntimeError(result.stdout)
        xml = ET.parse(report).getroot()
        if int(xml.get("tests")) == 0 or int(xml.get("skipped")) or int(xml.get("errors")):
            raise RuntimeError(result.stdout)
        reports[task] = xml
    if bool(result.returncode) != any(int(x.get("failures")) for x in reports.values()):
        raise RuntimeError(result.stdout)
    return result.stdout, reports


def check_yaml(project, options):
    directory = project / PACK
    directory.mkdir(parents=True)
    files = [directory / f"probe.{ext}" for ext in ("yml", "yaml")]
    for path in files:
        path.write_text(GOOD, encoding="utf-8")

    def check_good():
        log, reports = run(project, options, TASKS)
        if any(int(x.get("failures")) for x in reports.values()):
            raise RuntimeError(log)

    check_good()
    stale = []
    for path in files:
        marker = "Wrong_" + path.suffix[1:]
        path.write_text(GOOD.replace("Probe_Cleave", marker), encoding="utf-8")
        log, reports = run(project, options, TASKS)
        missed = [task for task in TASKS if f"> Task :{task} UP-TO-DATE" in log.splitlines()]
        if missed:
            # A forced control must prove that this exact edit is observable by JUnit.
            control, rerun = run(project, options, missed, force=True)
            reports.update(rerun)
            log += control
        for task, xml in reports.items():
            failure = xml.find(".//failure")
            message = failure.get("message", "") if failure is not None else ""
            if marker not in message or "Probe_Cleave" not in message:
                raise RuntimeError(f"Unexpected control result for {task}: {message}\n{log}")
            if task in missed:
                stale.append((task, path.name))
                print(f"FAIL {task} {path.name}: UP-TO-DATE, forced run caught {marker}")
            else:
                print(f"PASS {task} {path.name}: edit detected without forcing")
        path.write_text(GOOD, encoding="utf-8")
        check_good()
    return not stale


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline", action="store_true")
    options = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="mx-paper-regressions-") as tmp:
        project = Path(tmp)
        for file in ("settings.gradle.kts", "build.gradle.kts"):
            shutil.copyfile(ROOT / file, project / file)
        shutil.copytree(ROOT / "src/main", project / "src/main")
        tests = project / "src/test/java/dev/mythicexpansion/contract"
        tests.mkdir(parents=True)
        shutil.copyfile(HERE / "PackInputTest.java", tests / "PackInputTest.java")
        return 0 if check_yaml(project, options) else 1


if __name__ == "__main__":
    raise SystemExit(main())

"""Write a Markdown summary of Surefire results, with the JaCoCo coverage when it is available."""

import csv
import sys
import xml.etree.ElementTree as ElementTree
from pathlib import Path


def main(title: str, reports: str, coverage: str | None = None) -> None:
    rows, failures = [], []
    for file in sorted(Path(reports).glob("TEST-*.xml")):
        cases = ElementTree.parse(file).getroot().findall("testcase")
        failed = [case for case in cases if case.find("failure") is not None or case.find("error") is not None]
        skipped = sum(case.find("skipped") is not None for case in cases)
        seconds = sum(float(case.get("time", "0").replace(",", "")) for case in cases)
        rows.append((len(cases), len(failed), skipped, seconds))
        for case in failed:
            problem = case.find("failure") if case.find("failure") is not None else case.find("error")
            reason = " ".join((problem.get("message") or problem.text or "").split())[:400]
            failures.append((f"{case.get('classname')}: {case.get('name')}", reason))
    total, failed, skipped, seconds = (sum(column) for column in zip(*rows)) if rows else (0, 0, 0, 0.0)
    run = total - skipped
    print(f"### {title}\n")
    if not total:
        print("No test result was found.\n")
        return
    print("| Tests | Passed | Failed | Skipped | Pass rate | Time |\n| --- | --- | --- | --- | --- | --- |")
    rate = f"{100 * (run - failed) / run:.1f}%" if run else "-"
    print(f"| {total} | {run - failed} | {failed} | {skipped} | {rate} | {seconds:.0f} s |\n")
    for name, reason in failures:
        print(f"- Failed: {name}")
        # GitHub shows this line as an annotation of the run.
        print(f"::error title={name}::{reason}", file=sys.stderr)
    if coverage and Path(coverage).is_file():
        with open(coverage, encoding="utf-8", newline="") as source:
            data = list(csv.DictReader(source))
        for label in ("LINE", "BRANCH"):
            covered = sum(int(row[f"{label}_COVERED"]) for row in data)
            missed = sum(int(row[f"{label}_MISSED"]) for row in data)
            print(f"- {label.title()} coverage: {100 * covered / max(covered + missed, 1):.1f}%")
    print()


if __name__ == "__main__":
    main(*sys.argv[1:])

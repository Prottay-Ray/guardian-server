"""Writes the test coverage as a table, from the CSV file of JaCoCo.

    python3 .github/coverage.py build/reports/jacoco/test/jacocoTestReport.csv
"""

import csv
import sys
from collections import Counter

ROOT = "io.github.prottayray.guardian.server"


def share(counts: Counter[str], kind: str) -> str:
    covered = counts[f"{kind}_COVERED"]
    total = covered + counts[f"{kind}_MISSED"]
    return f"{covered / total:.1%} of {total}" if total else "–"


def main() -> None:
    packages: dict[str, Counter[str]] = {}
    with open(sys.argv[1], encoding="utf-8", newline="") as report:
        for row in csv.DictReader(report):
            name = row["PACKAGE"].removeprefix(ROOT).removeprefix(".") or "(start)"
            numbers = {column: int(value) for column, value in row.items() if column.endswith(("_MISSED", "_COVERED"))}
            packages.setdefault(name, Counter()).update(numbers)
    print("### Test coverage\n\n| Package | Lines | Branches |\n|---|---:|---:|")
    rows = [("**All**", sum(packages.values(), Counter())), *sorted(packages.items())]
    for name, counts in rows:
        print(f"| {name} | {share(counts, 'LINE')} | {share(counts, 'BRANCH')} |")


if __name__ == "__main__":
    main()

"""Checks that every link between the documents of this repository leads to a file, and to a heading if it names one."""

import re
import subprocess
import sys
from pathlib import Path

LINK = re.compile(r"\[[^\]]*\]\(([^)\s]+)\)")
HEADING = re.compile(r"^#+ +(.+)$", re.MULTILINE)
CODE_BLOCK = re.compile(r"^```.*?^```", re.MULTILINE | re.DOTALL)


def text_of(document: Path) -> str:
    return CODE_BLOCK.sub("", document.read_text(encoding="utf-8"))


def anchors_of(document: Path) -> set[str]:
    """The names that GitHub gives to the headings."""
    headings = HEADING.findall(text_of(document))
    return {re.sub(r"[^\w\- ]", "", heading.lower()).replace(" ", "-") for heading in headings}


def problem_with(link: str, document: Path) -> str | None:
    path, _, anchor = link.partition("#")
    target = document.parent / path if path else document
    if not target.exists():
        return "leads nowhere"
    if anchor and anchor not in anchors_of(target):
        return "names a heading that does not exist"
    return None


def main() -> int:
    listed = subprocess.run(["git", "ls-files", "*.md"], capture_output=True, text=True, check=True)
    problems = [
        f"{document}: {link} {problem}"
        for document in map(Path, listed.stdout.split())
        for link in LINK.findall(text_of(document))
        if not re.match(r"[a-z]+:", link) and (problem := problem_with(link, document))
    ]
    print("\n".join(problems) or "All links lead somewhere")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())

"""Checks that a tag can become a release, and writes what the changelog says about it.

    python3 .github/release_notes.py v1.0.0

A release candidate such as v1.0.0-rc.1 takes the text of 1.0.0, or of [Unreleased] while 1.0.0 has none.
The same file is in all four repositories. Change it in guardian, and copy it to the others.
"""

import re
import subprocess
import sys
from pathlib import Path

NUMBER = r"(?:0|[1-9]\d*)"
TAG = re.compile(rf"v({NUMBER}\.{NUMBER}\.{NUMBER})(-rc\.[1-9]\d*)?")
DATED = re.compile(r"\] - \d{4}-\d{2}-\d{2}$")


def stop(message: str) -> None:
    sys.exit(f"::error::{message}")


def section(changelog: str, name: str) -> tuple[str, str]:
    """The heading and the text of a version. Both are empty when there is none."""
    found = re.search(rf"^(## \[{re.escape(name)}\][^\n]*)\n(.*?)(?=^## \[|\Z)", changelog, re.MULTILINE | re.DOTALL)
    return (found[1].strip(), found[2].strip()) if found else ("", "")


def notes(tag: str, changelog: str) -> str:
    parts = TAG.fullmatch(tag)
    if not parts:
        stop(f"{tag} is no version. Use a tag such as v1.0.0, or v1.0.0-rc.1 for a release candidate")
    version, candidate = parts[1], parts[2]
    heading, text = section(changelog, version)
    if candidate:
        text = text or section(changelog, "Unreleased")[1]
    elif not DATED.search(heading):
        stop(f"CHANGELOG.md needs a heading with a date for this version, such as ## [{version}] - 2027-01-31")
    if not text:
        stop(f"CHANGELOG.md says nothing about {version}")
    if candidate:
        return f"This is a release candidate of {version}, for testing. Do not use it in production.\n\n{text}"
    return text


def is_on_main() -> bool:
    return subprocess.run(["git", "merge-base", "--is-ancestor", "HEAD", "origin/main"], check=False).returncode == 0


if __name__ == "__main__":
    if len(sys.argv) != 2:
        stop("Say which tag, such as v1.0.0")
    text = notes(sys.argv[1], Path("CHANGELOG.md").read_text("utf-8"))
    if not is_on_main():
        stop("This commit is not on main, so its checks may never have run there")
    print(text)

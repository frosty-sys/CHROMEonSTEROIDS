#!/usr/bin/env python3
"""Safely append GitHub auto-generated release notes to the bottom of a release.

Guarantees:
- Never replaces or modifies existing release body content.
- Never flips a published release back to draft (or vice versa).
- Idempotent: skips appending if a changelog block or GitHub changelog marker is already present.
- Verifies prefix preservation, marker uniqueness, and draft status before and after PATCH.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
from typing import Any, Optional, Tuple

MARKER_START = "<!-- AUTO_CHANGELOG_START -->"
MARKER_END = "<!-- AUTO_CHANGELOG_END -->"

EXISTING_CHANGELOG_PATTERNS = (
    MARKER_START,
    MARKER_END,
    "**Full Changelog**:",
    "Full Changelog:",
    "## What's Changed",
    "## Changelog",
)

FULL_CHANGELOG_REGEX = re.compile(r"(?i)(\*\*full changelog\*\*:|full changelog|github\.com/[^/\s]+/[^/\s]+/compare/v)")


def has_changelog(body: str) -> bool:
    if not body:
        return False
    if any(token in body for token in EXISTING_CHANGELOG_PATTERNS):
        return True
    return bool(FULL_CHANGELOG_REGEX.search(body))


def compute_appended_body(orig_body: str, generated_notes: str) -> Tuple[str, bool]:
    base = (orig_body or "").rstrip()
    notes = (generated_notes or "").strip()

    if not notes:
        return base, False

    if has_changelog(base):
        return base, False

    block = f"{MARKER_START}\n{notes}\n{MARKER_END}"
    new_body = block if not base else f"{base}\n\n---\n\n{block}"

    # Safety assertions: enforce append-only semantics
    if base and not new_body.startswith(base):
        raise ValueError("Original release body prefix was not preserved!")
    if len(new_body) <= len(base):
        raise ValueError("Appended release body did not increase in length!")
    if new_body.count(MARKER_START) != 1 or new_body.count(MARKER_END) != 1:
        raise ValueError("Expected exactly one AUTO_CHANGELOG marker pair!")
    if not new_body.endswith(MARKER_END):
        raise ValueError("Generated changelog was not appended to the bottom!")
    if notes not in new_body:
        raise ValueError("Generated notes content missing from resulting body!")

    return new_body, True


def verify_body_preserved(orig_body: str, current_body: str, orig_draft: Optional[bool], current_draft: Optional[bool]) -> None:
    base = (orig_body or "").rstrip()
    cur = (current_body or "").rstrip()

    if base and not cur.startswith(base):
        raise RuntimeError(
            f"SAFETY CHECK FAILED: Existing release notes were modified or overwritten! "
            f"(original length={len(base)}, current length={len(cur)})"
        )
    if cur.count(MARKER_START) > 1 or cur.count(MARKER_END) > 1:
        raise RuntimeError("SAFETY CHECK FAILED: Duplicate AUTO_CHANGELOG markers detected!")
    if orig_draft is not None and current_draft is not None and orig_draft != current_draft:
        raise RuntimeError(
            f"SAFETY CHECK FAILED: Release draft flag changed unexpectedly! "
            f"(before={orig_draft}, after={current_draft})"
        )


def _api_request(url: str, token: str, method: str = "GET", payload: Optional[dict[str, Any]] = None) -> Any:
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    headers = {
        "Accept": "application/vnd.github+json",
        "Authorization": f"Bearer {token}",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "chrome-on-steroids-release-changelog-appender",
    }
    if data is not None:
        headers["Content-Type"] = "application/json"

    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            raw = resp.read().decode("utf-8")
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as exc:
        err_body = exc.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"GitHub API {method} {url} failed ({exc.code}): {err_body}") from exc


def find_release(repo: str, tag: str, token: str) -> Optional[dict[str, Any]]:
    # List releases rather than /releases/tags/{tag} so drafts are also found reliably.
    for page in range(1, 5):
        url = f"https://api.github.com/repos/{repo}/releases?per_page=50&page={page}"
        items = _api_request(url, token)
        if not isinstance(items, list) or not items:
            break
        for rel in items:
            if rel.get("tag_name") == tag:
                return rel
        if len(items) < 50:
            break
    return None


def main() -> int:
    parser = argparse.ArgumentParser(description="Safely append auto-generated changelog to a GitHub Release.")
    parser.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", ""))
    parser.add_argument("--tag", default=os.environ.get("RELEASE_TAG", ""))
    parser.add_argument("--snapshot", help="Write current release state JSON to this path and exit.")
    parser.add_argument("--verify-snapshot", help="Verify current release still preserves snapshot before appending.")
    parser.add_argument("--github-output", default=os.environ.get("GITHUB_OUTPUT", ""))
    args = parser.parse_args()

    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""
    if not token:
        print("ERROR: GH_TOKEN or GITHUB_TOKEN is required.", file=sys.stderr)
        return 1
    if not args.repo or not args.tag:
        print("ERROR: --repo and --tag are required.", file=sys.stderr)
        return 1

    release = find_release(args.repo, args.tag, token)

    if args.snapshot:
        exists = release is not None
        is_draft = bool(release.get("draft", True)) if exists else True
        existing_body = (release.get("body") or "") if exists else ""
        has_body = bool(existing_body.strip())
        snapshot_data = {
            "exists": exists,
            "id": release.get("id") if exists else None,
            "tag_name": args.tag,
            "draft": is_draft,
            "body": existing_body,
        }
        with open(args.snapshot, "w", encoding="utf-8") as fh:
            json.dump(snapshot_data, fh)
        if args.github_output:
            with open(args.github_output, "a", encoding="utf-8") as out:
                out.write(f"is_draft={'true' if is_draft else 'false'}\n")
                out.write(f"release_exists={'true' if exists else 'false'}\n")
                out.write(f"has_body={'true' if has_body else 'false'}\n")
        print(
            f"Snapshotted release {args.tag}: exists={exists}, draft={is_draft}, "
            f"has_body={has_body}, body_length={len(existing_body)}"
        )
        return 0

    if release is None:
        print(f"ERROR: Release for tag {args.tag} not found; cannot append changelog.", file=sys.stderr)
        return 1

    rel_id = release["id"]
    orig_body = release.get("body") or ""
    orig_draft = bool(release.get("draft", False))

    if args.verify_snapshot and os.path.exists(args.verify_snapshot):
        with open(args.verify_snapshot, "r", encoding="utf-8") as fh:
            snap = json.load(fh)
        if snap.get("exists"):
            verify_body_preserved(snap.get("body", ""), orig_body, bool(snap.get("draft", orig_draft)), orig_draft)
            print(f"Pre-append check passed: release {args.tag} preserved existing notes and draft={orig_draft}.")

    if has_changelog(orig_body):
        print(f"Release {args.tag} already contains a changelog — leaving body unchanged.")
        return 0

    gen_url = f"https://api.github.com/repos/{args.repo}/releases/generate-notes"
    gen_resp = _api_request(gen_url, token, method="POST", payload={"tag_name": args.tag})
    generated_notes = (gen_resp.get("body") or "").strip()

    if not generated_notes:
        print(f"GitHub returned empty generated notes for {args.tag} — leaving body unchanged.")
        return 0

    new_body, changed = compute_appended_body(orig_body, generated_notes)
    if not changed:
        print(f"No changelog change required for {args.tag}.")
        return 0

    patch_url = f"https://api.github.com/repos/{args.repo}/releases/{rel_id}"
    _api_request(patch_url, token, method="PATCH", payload={"body": new_body})

    # Re-fetch and confirm integrity
    verified = _api_request(patch_url, token, method="GET")
    verify_body_preserved(orig_body, verified.get("body") or "", orig_draft, bool(verified.get("draft", orig_draft)))
    if (verified.get("body") or "").rstrip() != new_body.rstrip():
        raise RuntimeError("SAFETY CHECK FAILED: Re-fetched release body does not match patched body!")

    print(
        f"Successfully appended changelog to {args.tag} "
        f"(before={len(orig_body.rstrip())} chars, after={len(new_body)} chars, draft={orig_draft})."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

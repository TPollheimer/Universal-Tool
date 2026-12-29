#!/usr/bin/env bash
# Prints the notes for a release (v1.4.0): RELEASE_NOTES.md without its title. Prints nothing if the release already has
# text, so notes typed on GitHub stay. $2 is the release's text so far.
set -euo pipefail
if [ -n "$(printf '%s' "${2:-}" | tr -d '[:space:]')" ]; then
  echo "The release has notes already, keeping them" >&2
elif [ "$(head -1 RELEASE_NOTES.md | tr -d '\r')" = "# Universal Tool ${1#v}" ]; then
  tail -n +2 RELEASE_NOTES.md | sed '/./,$!d'
else
  echo "::warning::RELEASE_NOTES.md is for another version, so only how to install is in the notes" >&2
  sed -n '/^## Install/,$p' RELEASE_NOTES.md
fi

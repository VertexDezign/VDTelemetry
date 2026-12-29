#!/usr/bin/env bash
# Prints one version's section of CHANGELOG.md, without its heading:
#
#   tools/release-notes.sh 0.6.0-beta.1
#
# Fails if the section is missing or has no entries, which is what stops a release nobody wrote
# up. Used by .github/workflows/release.yml.
set -euo pipefail

version="${1:?usage: release-notes.sh <version>}"
changelog="$(dirname "$0")/../CHANGELOG.md"

# A literal prefix match, not a regex: the dots in a version would match anything.
notes=$(awk -v heading="## [$version]" '
  /^## /  { inside = (index($0, heading) == 1); next }
  inside
' "$changelog")

# Group headings alone are not a text.
if ! grep -qE '^[^#[:space:]]' <<<"$notes"; then
  echo "::error::CHANGELOG.md has no entries under '## [$version]'" >&2
  exit 1
fi

# Leading blank lines go here; trailing ones went with the $(...) above.
sed '/./,$!d' <<<"$notes"

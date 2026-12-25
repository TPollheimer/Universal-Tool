#!/usr/bin/env bash
# Stops a release whose tag (v1.2.0) isn't the version in gradle.properties (1.2.0).
set -euo pipefail
version=$(sed -n 's/^mod_version=//p' gradle.properties | tr -d '[:space:]')
if [ "$1" != "v$version" ]; then
  echo "::error::This release is $1, but the code it was made from is version $version. Delete the release and its tag, then make it again from the branch with version ${1#v}."
  exit 1
fi
echo "ok: $1 is version $version"

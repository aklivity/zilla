#!/bin/bash
# Builds and pushes one zilla release image from its extracted build context.
#
#   publish-image.sh <platforms> [<variant>] [<dockerfile>]
#
# VERSION is required. MAJOR, MINOR and LATEST add the matching moving tags when
# not empty.

set -euo pipefail

platforms="$1"
variant="${2:-}"
dockerfile="${3:-Dockerfile}"

image=ghcr.io/aklivity/zilla
suffix="${variant:+-$variant}"
context="cloud/docker-image/target/docker/$image/$VERSION$suffix/tmp/docker-build"
cache="ghcr.io/aklivity/zilla-buildcache:${variant:-latest}"

tags=(--tag "$image:$VERSION$suffix")
[[ -n "${MINOR:-}" ]] && tags+=(--tag "$image:$MINOR$suffix")
[[ -n "${MAJOR:-}" ]] && tags+=(--tag "$image:$MAJOR$suffix")
[[ -n "${LATEST:-}" ]] && tags+=(--tag "$image:${variant:-latest}")

"$(dirname "$0")/retry.sh" docker buildx build \
    --file "$context/$dockerfile" \
    --platform "$platforms" \
    --provenance=false \
    --cache-from "type=registry,ref=$cache" \
    --cache-to "type=registry,ref=$cache,mode=max,ignore-error=true" \
    "${tags[@]}" \
    --push \
    "$context"

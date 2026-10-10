#!/usr/bin/env bash
set -Eeuo pipefail

# Build and deploy a traceable release. Secrets remain in deploy/.env; this
# script writes only public build metadata to the image labels and receipt.
#
# Builds are strictly sequential (`docker compose build <service>` one at a
# time): Compose v5.6+ buildx bake ignores COMPOSE_PARALLEL_LIMIT and a full
# `docker compose build` would compile every Java service in parallel and OOM a
# small VM. Use SKIP_BUILD=1 to restart without rebuilding, but only after all
# target image revisions have been verified equal to BUILD_COMMIT.
ROOT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
DEPLOY_DIR="$ROOT_DIR/deploy"
cd "$ROOT_DIR"

# Prefer the Git commit; never overwrite an externally provided BUILD_COMMIT
# with the empty output of a failed git invocation. BUILD_COMMIT must be a
# full 40-char hex SHA.
if git_commit=$(git rev-parse HEAD 2>/dev/null); then
  BUILD_COMMIT="$git_commit"
fi
if [ -z "${BUILD_COMMIT:-}" ]; then
  echo "BUILD_COMMIT is required (set it, or run inside a Git checkout)" >&2
  exit 2
fi
if ! printf '%s' "$BUILD_COMMIT" | grep -Eq '^[0-9a-fA-F]{40}$'; then
  echo "BUILD_COMMIT must be a 40-character hex SHA (got: $BUILD_COMMIT)" >&2
  exit 2
fi

BUILD_TIME="${BUILD_TIME:-$(date -u +%Y-%m-%dT%H:%M:%SZ)}"
MODEL_MANIFEST_SHA="${MODEL_MANIFEST_SHA:-unknown}"
RULESET_VERSION="${RULESET_VERSION:-unknown}"
INDEX_VERSION="${INDEX_VERSION:-unknown}"
# Keep the Maven builder bounded while the existing application containers are
# still running on small VMs. Override for a larger build host when needed.
MAVEN_BUILD_OPTS="${MAVEN_BUILD_OPTS:--Xmx768m -XX:MaxMetaspaceSize=256m -XX:+UseSerialGC}"
export TAG="$BUILD_COMMIT" BUILD_COMMIT BUILD_TIME MODEL_MANIFEST_SHA RULESET_VERSION INDEX_VERSION

RECEIPT_DIR="${RECEIPT_DIR:-/data/deploy-receipts}"
mkdir -p "$RECEIPT_DIR"
receipt="$RECEIPT_DIR/cloudbrain-${BUILD_COMMIT}-$(date -u +%Y%m%dT%H%M%SZ).json"

json_escape() {
  printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' -e 's/\t/\\t/g' -e 's/\n/\\n/g'
}

persist_tag() {
  local env_file="$DEPLOY_DIR/.env"
  [ -f "$env_file" ] || return 0
  if grep -q '^TAG=' "$env_file" 2>/dev/null; then
    sed -i "s/^TAG=.*/TAG=$BUILD_COMMIT/" "$env_file"
  else
    printf '\nTAG=%s\n' "$BUILD_COMMIT" >> "$env_file"
  fi
}

write_receipt() {
  local status="$1" first=1 container image image_id digest
  set +e
  {
    printf '{\n'
    printf '  "status": "%s",\n' "$status"
    printf '  "commit": "%s",\n' "$(json_escape "$BUILD_COMMIT")"
    printf '  "builtAt": "%s",\n' "$(json_escape "$BUILD_TIME")"
    printf '  "modelManifestSha": "%s",\n' "$(json_escape "$MODEL_MANIFEST_SHA")"
    printf '  "rulesetVersion": "%s",\n' "$(json_escape "$RULESET_VERSION")"
    printf '  "indexVersion": "%s",\n' "$(json_escape "$INDEX_VERSION")"
    printf '  "images": ['
    for container in $(docker compose -f "$DEPLOY_DIR/docker-compose.yml" --env-file "$DEPLOY_DIR/.env" ps -q 2>/dev/null); do
      image=$(docker inspect --format '{{.Config.Image}}' "$container" 2>/dev/null || true)
      image_id=$(docker inspect --format '{{.Image}}' "$container" 2>/dev/null || true)
      digest=$(docker image inspect --format '{{index .RepoDigests 0}}' "$image_id" 2>/dev/null || true)
      [ "$first" -eq 1 ] || printf ','
      first=0
      printf '\n    {"container":"%s","image":"%s","imageId":"%s","digest":"%s"}' \
        "$(json_escape "$container")" "$(json_escape "$image")" "$(json_escape "$image_id")" "$(json_escape "$digest")"
    done
    printf '\n  ]\n}\n'
  } > "$receipt"
  set -e
}

compose() {
  (cd "$DEPLOY_DIR" && docker compose --env-file .env "$@")
}

# Extract build-capable service names without printing the resolved config
# (which may contain interpolated secrets).
build_services() {
  compose config --format json \
    | python3 -c 'import json,sys; d=json.load(sys.stdin); print(" ".join(sorted(name for name, svc in d.get("services", {}).items() if "build" in svc)))'
}

# Resolve exactly one service image from the merged Compose configuration.
# `docker compose config --images <service>` does not filter by service, so
# using the JSON representation prevents revision checks from inspecting the
# wrong image when overrides are enabled.
image_for_service() {
  local service="$1"
  compose config --format json \
    | python3 -c 'import json,sys; service=sys.argv[1]; services=json.load(sys.stdin).get("services", {}); image=services.get(service, {}).get("image");
if not image:
    raise SystemExit(f"no image configured for service {service}")
print(image)' "$service"
}

# Verify every build target image carries BUILD_COMMIT as its OCI revision label.
verify_revisions() {
  local svc image revision
  for svc in $(build_services); do
    image=$(image_for_service "$svc")
    revision=$(docker image inspect --format '{{index .Config.Labels "org.opencontainers.image.revision"}}' "$image" 2>/dev/null || true)
    if [ "$revision" != "$BUILD_COMMIT" ]; then
      echo "Image $image revision '$revision' does not equal BUILD_COMMIT '$BUILD_COMMIT'" >&2
      return 1
    fi
  done
}

cd "$DEPLOY_DIR"
trap 'write_receipt "FAILED"' ERR

compose config --quiet

if [ "${SKIP_BUILD:-0}" = "1" ]; then
  echo "SKIP_BUILD=1: verifying target image revisions before restarting without building"
  verify_revisions
else
  for svc in $(build_services); do
    echo "Building $svc (sequential)"
    compose build --pull --build-arg "MAVEN_OPTS=$MAVEN_BUILD_OPTS" "$svc"
  done
fi

compose up -d --no-build --pull never --wait --wait-timeout "${DEPLOY_WAIT_TIMEOUT:-600}"
persist_tag
write_receipt "OK"

echo "Deployed commit $BUILD_COMMIT"
echo "Receipt: $receipt"
compose ps

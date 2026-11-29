#!/usr/bin/env bash
set -euo pipefail

UPSTREAM_REPO_URL="${UPSTREAM_REPO_URL:-https://github.com/EasyJet-Interview/ej-interview-aircraft-turn-performance-dashboard.git}"
UPSTREAM_BRANCH="${UPSTREAM_BRANCH:-main}"
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TMP_DIR="$(mktemp -d)"

cleanup() {
  rm -rf "$TMP_DIR"
}
trap cleanup EXIT

git clone --depth 1 --branch "$UPSTREAM_BRANCH" "$UPSTREAM_REPO_URL" "$TMP_DIR/upstream"
UPSTREAM_SHA="$(git -C "$TMP_DIR/upstream" rev-parse HEAD)"
SYNCED_AT="$(date -u +"%Y-%m-%dT%H:%M:%SZ")"

mkdir -p \
  "$REPO_ROOT/data" \
  "$REPO_ROOT/docs/reference/contracts" \
  "$REPO_ROOT/frontend/src" \
  "$REPO_ROOT/frontend/public"

rsync -a --delete "$TMP_DIR/upstream/data/" "$REPO_ROOT/data/"
cp "$TMP_DIR/upstream/ASSIGNMENT.md" "$REPO_ROOT/docs/reference/ASSIGNMENT.md"
cp "$TMP_DIR/upstream/docs/api-contract.md" "$REPO_ROOT/docs/reference/contracts/api-contract.md"
cp "$TMP_DIR/upstream/docs/event-contract.md" "$REPO_ROOT/docs/reference/contracts/event-contract.md"

for f in \
  .env.example \
  README.md \
  package.json \
  package-lock.json \
  eslint.config.js \
  index.html \
  tsconfig.app.json \
  tsconfig.json \
  tsconfig.node.json \
  vite.config.ts; do
  cp "$TMP_DIR/upstream/$f" "$REPO_ROOT/frontend/$f"
done

rsync -a --delete "$TMP_DIR/upstream/src/" "$REPO_ROOT/frontend/src/"
rsync -a --delete "$TMP_DIR/upstream/public/" "$REPO_ROOT/frontend/public/"

cat > "$REPO_ROOT/docs/reference/UPSTREAM_SNAPSHOT.md" <<EOF
# Upstream Snapshot

- Upstream repository: $UPSTREAM_REPO_URL
- Upstream branch: $UPSTREAM_BRANCH
- Upstream commit: \`$UPSTREAM_SHA\`
- Synced at (UTC): \`$SYNCED_AT\`

## Synced paths

- \`ASSIGNMENT.md\` -> \`docs/reference/ASSIGNMENT.md\`
- \`docs/api-contract.md\` -> \`docs/reference/contracts/api-contract.md\`
- \`docs/event-contract.md\` -> \`docs/reference/contracts/event-contract.md\`
- \`data/\` -> \`data/\`
- Frontend app files -> \`frontend/\`
EOF

echo "Synced upstream commit: $UPSTREAM_SHA"

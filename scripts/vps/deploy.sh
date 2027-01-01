#!/usr/bin/env bash
set -euo pipefail

tag="${1:-}"
image_prefix="${2:-}"
if [[ ! "$tag" =~ ^sha-[0-9a-f]{40}$ ]]; then
  echo "Usage: bash scripts/vps/deploy.sh sha-<full Git commit> ghcr.io/<owner>/tp2intervals" >&2
  exit 1
fi
if [[ ! "$image_prefix" =~ ^ghcr\.io/[a-z0-9][a-z0-9-]*/tp2intervals$ ]]; then
  echo "Invalid TP2 Intervals GHCR image prefix." >&2
  exit 1
fi
if [[ ! -f .deploy-incoming/docker-compose.vps.yml || ! -f .deploy-incoming/deploy/nginx/tp2intervals.conf ]]; then
  echo "The incoming Compose or Nginx file is missing." >&2
  exit 1
fi

if ! mkdir .deploy-lock 2>/dev/null; then
  echo "Another TP2 Intervals deployment is running, or .deploy-lock needs inspection." >&2
  exit 1
fi

cleanup() { rmdir .deploy-lock 2>/dev/null || true; }
trap cleanup EXIT

export TP2_IMAGE_PREFIX="$image_prefix"
export TP2_IMAGE_TAG="$tag"
stamp="$(date -u +%Y%m%dT%H%M%SZ)-$$"
umask 077
mkdir -p .deploy-backups data

previous_compose=no
previous_tag="$(cat .deploy-image-tag 2>/dev/null || true)"
rollback_image=""
database_backup=""
nginx_backup=""

compose() { docker compose --project-directory "$PWD" -f "$1" "${@:2}"; }

if [[ -f docker-compose.vps.yml ]]; then
  cp docker-compose.vps.yml ".deploy-backups/compose-$stamp.yml"
  previous_compose=yes
  container_id="$(compose docker-compose.vps.yml ps -q app 2>/dev/null || true)"
  if [[ -n "$container_id" ]]; then
    running_image="$(docker inspect --format '{{.Image}}' "$container_id")"
    rollback_image="tp2intervals-rollback:$stamp"
    docker tag "$running_image" "$rollback_image"
  fi
fi

# Preserve the existing manual installation's SQLite data on the first deploy.
legacy_db=/var/www/tp2intervals/backend/tp2intervals.sqlite
if [[ ! -e data/tp2intervals.sqlite && -f "$legacy_db" ]]; then
  cp -p "$legacy_db" data/tp2intervals.sqlite
fi

if [[ -n "$(find data -mindepth 1 -maxdepth 1 -print -quit)" ]]; then
  database_backup=".deploy-backups/data-$stamp.tar.gz"
  tar -C "$PWD" -czf "$database_backup" data
fi

rollback() {
  echo "Deployment failed. Restoring the previous app and database." >&2
  if [[ -n "$database_backup" && -f "$database_backup" ]]; then
    compose .deploy-incoming/docker-compose.vps.yml stop app >/dev/null 2>&1 || true
    tar -C "$PWD" -xzf "$database_backup" --overwrite
  fi

  if [[ "$previous_compose" == yes ]]; then
    cp ".deploy-backups/compose-$stamp.yml" docker-compose.vps.yml
    if [[ -n "$rollback_image" ]]; then
      override=".deploy-backups/rollback-$stamp.yml"
      printf 'services:\n  app:\n    image: %s\n' "$rollback_image" > "$override"
      export TP2_IMAGE_TAG="${previous_tag:-latest}"
      docker compose --project-directory "$PWD" -f docker-compose.vps.yml -f "$override" \
        up -d --no-build --pull never --wait --wait-timeout 180 || echo "App rollback needs manual attention." >&2
    fi
  else
    compose .deploy-incoming/docker-compose.vps.yml down || true
  fi

  if [[ -n "$nginx_backup" && -f "$nginx_backup" ]]; then
    sudo -n install -m 0644 "$nginx_backup" /etc/nginx/sites-available/default || true
    sudo -n nginx -t && sudo -n systemctl reload nginx || true
  fi
}

# Pull before changing the running service.
compose .deploy-incoming/docker-compose.vps.yml pull
cp .deploy-incoming/docker-compose.vps.yml docker-compose.vps.yml
if ! compose docker-compose.vps.yml up -d --no-build --pull never --wait --wait-timeout 180; then
  rollback
  exit 1
fi

nginx_backup=".deploy-backups/nginx-default-$stamp.conf"
if ! sudo -n cp -p /etc/nginx/sites-available/default "$nginx_backup"; then
  rollback
  exit 1
fi
if ! sudo -n install -m 0644 .deploy-incoming/deploy/nginx/tp2intervals.conf /etc/nginx/sites-available/default; then
  rollback
  exit 1
fi
if ! sudo -n nginx -t || ! sudo -n systemctl reload nginx; then
  rollback
  exit 1
fi

if ! curl --silent --show-error --fail --max-time 15 http://127.0.0.1/actuator/health | grep -q '"status":"UP"'; then
  rollback
  exit 1
fi

printf '%s\n' "$tag" > .deploy-image-tag
echo "Deployed TP2 Intervals $tag from $image_prefix"

#!/usr/bin/env bash
# Deploys one backend image on the VM, checks its health, and rolls back by itself if it isn't UP.
# Usage: bash ~/keian-deploy/deploy.sh ghcr.io/keian-luxandor/keian-backend:<commit-sha>
# Called by GitHub Actions (through Azure Run Command, as root), and can also be run by hand.
set -euo pipefail

IMAGE="${1:?usage: deploy.sh <image>}"
NAME=keian-backend
ENV_FILE=/home/azureuser/keian-deploy/backend.env
HEALTH=http://127.0.0.1:8080/actuator/health

run() {
  docker run -d --name "$NAME" --restart unless-stopped --env-file "$ENV_FILE" \
    --publish 127.0.0.1:8080:8080 --memory=700m --memory-swap=900m \
    --log-opt max-size=10m --log-opt max-file=3 "$1"
}

wait_up() {
  for _ in $(seq 1 36); do            # up to 3 minutes: the VM is low on memory, startup can be slow
    sleep 5
    if curl -fs "$HEALTH" | grep -q '"UP"'; then return 0; fi
  done
  return 1
}

echo "Pulling $IMAGE"
docker pull "$IMAGE"

# Keep the running version as keian-backend:previous, for rollback
if docker inspect "$NAME" >/dev/null 2>&1; then
  docker tag "$(docker inspect --format '{{.Image}}' "$NAME")" keian-backend:previous
  docker rm -f "$NAME" >/dev/null
fi

run "$IMAGE" >/dev/null
if wait_up; then
  docker logs "$NAME" 2>&1 | grep -iE 'migrat|Started' | tail -15 || true
  docker image prune -f >/dev/null
  echo "DEPLOY_OK $IMAGE"
  exit 0
fi

echo "New version did not become healthy. Last log lines:"
docker logs --tail 60 "$NAME" 2>&1 || true
if docker image inspect keian-backend:previous >/dev/null 2>&1; then
  echo "Rolling back to keian-backend:previous"
  docker rm -f "$NAME" >/dev/null
  run keian-backend:previous >/dev/null
  wait_up && echo "Rollback is UP" || echo "Rollback is NOT healthy either: check the server"
fi
echo "DEPLOY_FAILED"
exit 1

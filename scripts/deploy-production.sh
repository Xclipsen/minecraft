#!/usr/bin/env bash
set -euo pipefail

PROD_HOST="${PROD_HOST:-ionos}"
PROD_DIR="${PROD_DIR:-/root/workspace/network}"
RESTART=0
SKIP_BUILD="${SKIP_BUILD:-0}"

usage() {
  cat <<USAGE
Usage: scripts/deploy-production.sh [--restart]

Builds the local plugins and deploys update artifacts to:
  \${PROD_HOST:-ionos}:\${PROD_DIR:-/root/workspace/network}

Options:
  --restart   Run stop-network.sh and start-network.sh on production after upload.

Environment:
  PROD_HOST   SSH host alias. Default: ionos
  PROD_DIR    Production network directory. Default: /root/workspace/network
  SKIP_BUILD  Set to 1 to upload existing local build artifacts.
USAGE
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --restart)
      RESTART=1
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown argument: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
  shift
done

cd "$(dirname "$0")/.."

if [[ ! -x ./gradlew ]]; then
  echo "Missing ./gradlew; run this script from the project checkout." >&2
  exit 1
fi

citizens_runtime_jar=".local-challenge-network/pvp-jars/citizens.jar"
citizens_runtime_sha256="cbd2c507c634a58f327bdfcc0cff9fffe33367c34da3fe1c38a51614d2fefcbf"
if [[ ! -f "$citizens_runtime_jar" ]]; then
  echo "Missing Citizens runtime jar: $citizens_runtime_jar" >&2
  echo "Supply the Citizens runtime jar separately at that path; the build and deploy scripts do not download it." >&2
  exit 1
fi
read -r actual_citizens_sha256 _ < <(sha256sum "$citizens_runtime_jar")
if [[ "$actual_citizens_sha256" != "$citizens_runtime_sha256" ]]; then
  echo "Citizens runtime jar has unexpected SHA-256: $actual_citizens_sha256" >&2
  echo "Expected Citizens 2.0.43-b4215: $citizens_runtime_sha256" >&2
  exit 1
fi

if [[ "$SKIP_BUILD" != "1" ]]; then
  if command -v mise >/dev/null 2>&1; then
    mise exec java@25.0.2 -- ./gradlew build installLocalNetworkPlugins
  else
    ./gradlew build installLocalNetworkPlugins
  fi
fi

required_files=(
  ".local-challenge-network/plugin-catalog.json"
  ".local-challenge-network/plugin-jars/la-challenge.jar"
  ".local-challenge-network/pvp-jars/la-pvp.jar"
  "$citizens_runtime_jar"
  ".local-challenge-network/tools/seedfinder/seedfinder"
  ".local-challenge-network/tools/seed-validator/la-seed-validator.jar"
  ".local-challenge-network/templates/challenge-paper-26.1.2/plugins/la-challenge.jar"
  ".local-challenge-network/servers/lobby/plugins/la-challenge-hub.jar"
  ".local-challenge-network/velocity/plugins/la-challenge-proxy.jar"
)

for file in "${required_files[@]}"; do
  if [[ ! -f "$file" ]]; then
    echo "Missing deploy artifact: $file" >&2
    echo "Run ./gradlew installLocalNetworkPlugins or bootstrap the local network first." >&2
    exit 1
  fi
done

ssh "$PROD_HOST" "mkdir -p '$PROD_DIR/plugin-jars' '$PROD_DIR/pvp-jars' '$PROD_DIR/tools/seedfinder' '$PROD_DIR/tools/seed-validator' '$PROD_DIR/templates/challenge-paper-26.1.2/plugins' '$PROD_DIR/servers/lobby/plugins' '$PROD_DIR/velocity/plugins' '$PROD_DIR/instances' '$PROD_DIR/logs' '$PROD_DIR/run'"

rsync -az ".local-challenge-network/plugin-catalog.json" "$PROD_HOST:$PROD_DIR/plugin-catalog.json"
rsync -az ".local-challenge-network/plugin-jars/la-challenge.jar" "$PROD_HOST:$PROD_DIR/plugin-jars/la-challenge.jar"
rsync -az ".local-challenge-network/pvp-jars/la-pvp.jar" "$PROD_HOST:$PROD_DIR/pvp-jars/la-pvp.jar"
rsync -az "$citizens_runtime_jar" "$PROD_HOST:$PROD_DIR/pvp-jars/citizens.jar"
rsync -az ".local-challenge-network/tools/seedfinder/seedfinder" "$PROD_HOST:$PROD_DIR/tools/seedfinder/seedfinder"
rsync -az ".local-challenge-network/tools/seed-validator/la-seed-validator.jar" "$PROD_HOST:$PROD_DIR/tools/seed-validator/la-seed-validator.jar"
rsync -az ".local-challenge-network/templates/challenge-paper-26.1.2/plugins/la-challenge.jar" "$PROD_HOST:$PROD_DIR/templates/challenge-paper-26.1.2/plugins/la-challenge.jar"
rsync -az ".local-challenge-network/servers/lobby/plugins/la-challenge-hub.jar" "$PROD_HOST:$PROD_DIR/servers/lobby/plugins/la-challenge-hub.jar"
rsync -az ".local-challenge-network/velocity/plugins/la-challenge-proxy.jar" "$PROD_HOST:$PROD_DIR/velocity/plugins/la-challenge-proxy.jar"

ssh "$PROD_HOST" "chmod +x '$PROD_DIR/tools/seedfinder/seedfinder'"
ssh "$PROD_HOST" "cd '$PROD_DIR' && if [ -d instances ]; then find instances -mindepth 2 -maxdepth 2 -type d -name plugins ! -path 'instances/pvp/plugins' -exec cp -f plugin-jars/la-challenge.jar {}/la-challenge.jar \\; ; fi"
ssh "$PROD_HOST" "cd '$PROD_DIR' && if [ -d instances/pvp/plugins ]; then cp -f pvp-jars/la-pvp.jar instances/pvp/plugins/la-pvp.jar && cp -f pvp-jars/citizens.jar instances/pvp/plugins/citizens.jar; fi"

if [[ "$RESTART" == "1" ]]; then
  ssh "$PROD_HOST" "cd '$PROD_DIR' && if [ -x ./stop-network.sh ] && [ -x ./start-network.sh ]; then ./stop-network.sh && ./start-network.sh; else echo 'Production start/stop scripts are missing or not executable.' >&2; exit 1; fi"
fi

echo "Production update deployed to $PROD_HOST:$PROD_DIR"

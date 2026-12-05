#!/usr/bin/env bash
# Remote paths are intentionally expanded from the local deployment configuration.
# shellcheck disable=SC2029
set -euo pipefail

PROD_HOST="${PROD_HOST:-ionos}"
PROD_DIR="${PROD_DIR:-/root/workspace/network}"
RESTART=0
ALLOW_PRODUCTION_TESTING=0
SKIP_BUILD="${SKIP_BUILD:-0}"
SKIP_DISCORD_BRIDGE=0

if [[ ! "$PROD_DIR" =~ ^/[A-Za-z0-9._/-]+$ ]]; then
  echo "Invalid production path: $PROD_DIR" >&2
  exit 1
fi

usage() {
  cat <<USAGE
Usage: scripts/deploy-production.sh [--restart] [--allow-production-testing] [--skip-discord-bridge]

Builds the local plugins and deploys update artifacts to:
  \${PROD_HOST:-ionos}:\${PROD_DIR:-/root/workspace/network}

Options:
  --restart   Run stop-network.sh and start-network.sh on production after upload.
  --allow-production-testing  Permit an already enabled production testing configuration.
  --skip-discord-bridge  Leave Discord bridge files and its service unchanged.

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
    --allow-production-testing)
      ALLOW_PRODUCTION_TESTING=1
      ;;
    --skip-discord-bridge)
      SKIP_DISCORD_BRIDGE=1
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
citizens_runtime_sha256="0d96fb8f0a51c4d013cc5ff3fc0bb04c5529732e29d49c667fadc2afc43d520f"
hardcore_lod_runtime_jar=".local-challenge-network/hardcore-jars/lod-server-support.jar"
hardcore_plugin_jar=".local-challenge-network/hardcore-jars/hardcore.jar"
hardcore_lod_runtime_sha512="28058b456ee031640dfb5429ec5f52fedeb250cb37d9a7ce07ae79fd5607a49fda63efa5dd8570d13b3223ec0e6841795435ab1dbe57624bcfb4e966a90b04b5"
hardcore_chunk_preloader_runtime_jar=".local-challenge-network/hardcore-jars/chunky.jar"
hardcore_chunk_preloader_runtime_sha512="43ffecc6e6a734b752da41575bbb316526c124c3f878942437d5133c377bfbd9b78bda975520dc074d7158c15dade58a444ccd0fd8d8a25d165b6fc450140422"
hardcore_xp_clumps_runtime_jar=".local-challenge-network/hardcore-jars/pvp-clumps.jar"
hardcore_xp_clumps_runtime_sha512="d61cdd1bfda63eb7597c356bfc31f073ec3e81511124ada4cdf464fd3b9bd5cd76de3a0d65c38eae65190a324d974c22b7050e83fa26bd394035452841a0f4b0"
if [[ ! -f "$citizens_runtime_jar" ]]; then
  echo "Missing Citizens runtime jar: $citizens_runtime_jar" >&2
  echo "Supply the Citizens runtime jar separately at that path; the build and deploy scripts do not download it." >&2
  exit 1
fi
read -r actual_citizens_sha256 _ < <(sha256sum "$citizens_runtime_jar")
if [[ "$actual_citizens_sha256" != "$citizens_runtime_sha256" ]]; then
  echo "Citizens runtime jar has unexpected SHA-256: $actual_citizens_sha256" >&2
  echo "Expected Citizens 2.0.44-b4262: $citizens_runtime_sha256" >&2
  exit 1
fi
if [[ ! -f "$hardcore_lod_runtime_jar" ]]; then
  echo "Missing Hardcore LOD runtime jar: $hardcore_lod_runtime_jar" >&2
  echo "Supply LOD Server Support 0.5.1 for Paper 26.1.2 separately at that path; the build and deploy scripts do not download it." >&2
  exit 1
fi
read -r actual_hardcore_lod_sha512 _ < <(sha512sum "$hardcore_lod_runtime_jar")
if [[ "$actual_hardcore_lod_sha512" != "$hardcore_lod_runtime_sha512" ]]; then
  echo "Hardcore LOD runtime jar has unexpected SHA-512: $actual_hardcore_lod_sha512" >&2
  echo "Expected LOD Server Support 0.5.1 for Paper 26.1.2: $hardcore_lod_runtime_sha512" >&2
  exit 1
fi
if [[ ! -f "$hardcore_chunk_preloader_runtime_jar" ]]; then
  echo "Missing Hardcore Chunky runtime jar: $hardcore_chunk_preloader_runtime_jar" >&2
  echo "Supply Chunky 1.5.3 separately at that path; the build and deploy scripts do not download it." >&2
  exit 1
fi
read -r actual_hardcore_chunk_preloader_sha512 _ < <(sha512sum "$hardcore_chunk_preloader_runtime_jar")
if [[ "$actual_hardcore_chunk_preloader_sha512" != "$hardcore_chunk_preloader_runtime_sha512" ]]; then
  echo "Hardcore Chunky runtime jar has unexpected SHA-512: $actual_hardcore_chunk_preloader_sha512" >&2
  echo "Expected Chunky 1.5.3: $hardcore_chunk_preloader_runtime_sha512" >&2
  exit 1
fi
if [[ ! -f "$hardcore_xp_clumps_runtime_jar" ]]; then
  echo "Missing Hardcore PVP Clumps runtime jar: $hardcore_xp_clumps_runtime_jar" >&2
  echo "Supply PVP Clumps 1.0.3 separately at that path; the build and deploy scripts do not download it." >&2
  exit 1
fi
read -r actual_hardcore_xp_clumps_sha512 _ < <(sha512sum "$hardcore_xp_clumps_runtime_jar")
if [[ "$actual_hardcore_xp_clumps_sha512" != "$hardcore_xp_clumps_runtime_sha512" ]]; then
  echo "Hardcore PVP Clumps runtime jar has unexpected SHA-512: $actual_hardcore_xp_clumps_sha512" >&2
  echo "Expected PVP Clumps 1.0.3: $hardcore_xp_clumps_runtime_sha512" >&2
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
  "discord-bridge/hardcore-discord-bridge.mjs"
  "discord-bridge/hardcore-discord-bridge.service"
  ".local-challenge-network/plugin-catalog.json"
  ".local-challenge-network/plugin-jars/la-challenge.jar"
  "$hardcore_plugin_jar"
  "$hardcore_lod_runtime_jar"
  "$hardcore_chunk_preloader_runtime_jar"
  "$hardcore_xp_clumps_runtime_jar"
  ".local-challenge-network/pvp-jars/la-pvp.jar"
  "$citizens_runtime_jar"
  ".local-challenge-network/tools/seedfinder/seedfinder"
  ".local-challenge-network/templates/challenge-paper-26.3/plugins/la-challenge.jar"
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

ssh "$PROD_HOST" "mkdir -p '$PROD_DIR/discord-bridge' '$PROD_DIR/plugin-jars' '$PROD_DIR/pvp-jars' '$PROD_DIR/hardcore-jars' '$PROD_DIR/tools/seedfinder' '$PROD_DIR/templates/challenge-paper-26.3/plugins' '$PROD_DIR/servers/lobby/plugins' '$PROD_DIR/velocity/plugins' '$PROD_DIR/instances' '$PROD_DIR/logs' '$PROD_DIR/run'"

if [[ "$ALLOW_PRODUCTION_TESTING" != "1" ]]; then
  ssh "$PROD_HOST" "PROD_DIR='$PROD_DIR' bash -s" <<'REMOTE_TESTING_GUARD'
set -euo pipefail
velocity_config="$PROD_DIR/velocity/plugins/lachallengeproxy/config.properties"
lobby_config="$PROD_DIR/servers/lobby/plugins/LaChallengeHub/config.yml"
if [[ -f "$velocity_config" ]] && grep -Eiq '^testing-enabled([[:space:]]*[:=][[:space:]]*|[[:space:]]+)true[[:space:]]*([#!].*)?$' "$velocity_config"; then
  echo "Refusing deployment: production Velocity testing is enabled. Pass --allow-production-testing explicitly." >&2
  exit 1
fi
if [[ -f "$lobby_config" ]] && awk '
  BEGIN { in_testing = 0; enabled = 0 }
  /^testing:[[:space:]]*($|#)/ { in_testing = 1; next }
  in_testing && /^[^[:space:]#]/ { in_testing = 0 }
  in_testing && tolower($0) ~ /^[[:space:]]+enabled:[[:space:]]*true[[:space:]]*($|#)/ { enabled = 1 }
  END { exit enabled ? 0 : 1 }
' "$lobby_config"; then
  echo "Refusing deployment: production lobby testing is enabled. Pass --allow-production-testing explicitly." >&2
  exit 1
fi
REMOTE_TESTING_GUARD
fi

if [[ "$RESTART" == "1" ]]; then
  ssh "$PROD_HOST" "PROD_DIR='$PROD_DIR' bash -s" <<'REMOTE_RUNNING_GUARD'
set -euo pipefail
instances_real=$(realpath "$PROD_DIR/instances")
running_instances=()
for cwd in /proc/[0-9]*/cwd; do
  [[ -L "$cwd" ]] || continue
  process_cwd=$(readlink -f "$cwd" 2>/dev/null || true)
  if [[ "$process_cwd" == "$instances_real"/* ]]; then
    running_instances+=("${process_cwd##*/}")
  fi
done
if [[ ${#running_instances[@]} -gt 0 ]]; then
  printf 'Refusing production restart while dynamic instances are running: %s\n' "${running_instances[*]}" >&2
  echo "Stop them cleanly through the hub before deploying with --restart." >&2
  exit 1
fi
REMOTE_RUNNING_GUARD
fi

if [[ "$SKIP_DISCORD_BRIDGE" != "1" ]]; then
  rsync -az "discord-bridge/hardcore-discord-bridge.mjs" "$PROD_HOST:$PROD_DIR/discord-bridge/hardcore-discord-bridge.mjs"
  rsync -az "discord-bridge/hardcore-discord-bridge.service" "$PROD_HOST:$PROD_DIR/discord-bridge/hardcore-discord-bridge.service"
fi
rsync -az ".local-challenge-network/plugin-catalog.json" "$PROD_HOST:$PROD_DIR/plugin-catalog.json"
rsync -az ".local-challenge-network/plugin-jars/la-challenge.jar" "$PROD_HOST:$PROD_DIR/plugin-jars/la-challenge.jar"
rsync -az "$hardcore_plugin_jar" "$PROD_HOST:$PROD_DIR/hardcore-jars/hardcore.jar"
rsync -az ".local-challenge-network/pvp-jars/la-pvp.jar" "$PROD_HOST:$PROD_DIR/pvp-jars/la-pvp.jar"
rsync -az "$citizens_runtime_jar" "$PROD_HOST:$PROD_DIR/pvp-jars/citizens.jar"
rsync -az "$hardcore_lod_runtime_jar" "$PROD_HOST:$PROD_DIR/hardcore-jars/lod-server-support.jar"
rsync -az "$hardcore_chunk_preloader_runtime_jar" "$PROD_HOST:$PROD_DIR/hardcore-jars/chunky.jar"
rsync -az "$hardcore_xp_clumps_runtime_jar" "$PROD_HOST:$PROD_DIR/hardcore-jars/pvp-clumps.jar"
rsync -az ".local-challenge-network/tools/seedfinder/seedfinder" "$PROD_HOST:$PROD_DIR/tools/seedfinder/seedfinder"
rsync -az ".local-challenge-network/templates/challenge-paper-26.3/plugins/la-challenge.jar" "$PROD_HOST:$PROD_DIR/templates/challenge-paper-26.3/plugins/la-challenge.jar"
rsync -az ".local-challenge-network/servers/lobby/plugins/la-challenge-hub.jar" "$PROD_HOST:$PROD_DIR/servers/lobby/plugins/la-challenge-hub.jar.next"
rsync -az ".local-challenge-network/velocity/plugins/la-challenge-proxy.jar" "$PROD_HOST:$PROD_DIR/velocity/plugins/la-challenge-proxy.jar.next"

ssh "$PROD_HOST" "chmod +x '$PROD_DIR/tools/seedfinder/seedfinder'"
if [[ "$SKIP_DISCORD_BRIDGE" != "1" ]]; then
  ssh "$PROD_HOST" "if systemctl is-enabled --quiet hardcore-discord-bridge.service; then systemctl restart hardcore-discord-bridge.service; fi"
fi
ssh "$PROD_HOST" "PROD_DIR='$PROD_DIR' bash -s" <<'REMOTE_UPDATE'
set -euo pipefail
cd "$PROD_DIR"

if [[ -d instances ]]; then
  for plugins_dir in instances/*/plugins; do
    [[ -d "$plugins_dir" ]] || continue
    instance_dir=${plugins_dir%/plugins}
    instance_real=$(realpath "$instance_dir")
    instance_running=0
    for cwd in /proc/[0-9]*/cwd; do
      [[ -L "$cwd" ]] || continue
      if [[ $(readlink -f "$cwd" 2>/dev/null || true) == "$instance_real" ]]; then
        instance_running=1
        break
      fi
    done
    if [[ "$instance_running" == "1" ]]; then
      echo "Skipping loaded plugin jars for running instance: $instance_dir"
      continue
    fi
    instance_type=""
    if [[ -f "$instance_dir/instance.properties" ]]; then
      while IFS='=' read -r key value; do
        if [[ "$key" == "type" ]]; then
          instance_type=$value
          break
        fi
      done <"$instance_dir/instance.properties"
    fi

    case "$instance_type" in
      challenge|normal|hardcore|pvp) ;;
      *)
        echo "Skipping unmanaged instance with missing or unknown type '$instance_type': $instance_dir" >&2
        continue
        ;;
    esac

    staging_dir=$(mktemp -d "$plugins_dir/.managed-update.XXXXXX")
    case "$instance_type" in
      hardcore)
        cp -f hardcore-jars/hardcore.jar "$staging_dir/hardcore.jar"
        cp -f hardcore-jars/lod-server-support.jar "$staging_dir/lod-server-support.jar"
        cp -f hardcore-jars/chunky.jar "$staging_dir/chunky.jar"
        cp -f hardcore-jars/pvp-clumps.jar "$staging_dir/pvp-clumps.jar"
        ;;
      pvp)
        cp -f pvp-jars/la-pvp.jar "$staging_dir/la-pvp.jar"
        cp -f pvp-jars/citizens.jar "$staging_dir/citizens.jar"
        ;;
      challenge|normal)
        cp -f plugin-jars/la-challenge.jar "$staging_dir/la-challenge.jar"
        ;;
      *)
        echo "Refusing to update instance with missing or unknown type '$instance_type': $instance_dir" >&2
        exit 1
        ;;
    esac
    artifact_backup_dir="/home/la/Backups/minecraft-deploy/$(date +%Y-%m-%d_%H-%M-%S-%N)$PROD_DIR/$plugins_dir"
    for managed_jar in la-challenge.jar hardcore.jar la-pvp.jar citizens.jar lod-server-support.jar chunky.jar pvp-clumps.jar; do
      if [[ -f "$plugins_dir/$managed_jar" ]]; then
        mkdir -p "$artifact_backup_dir"
        mv "$plugins_dir/$managed_jar" "$artifact_backup_dir/$managed_jar"
      fi
    done
    for staged_jar in "$staging_dir"/*.jar; do
      mv -f "$staged_jar" "$plugins_dir/${staged_jar##*/}"
    done
    rmdir "$staging_dir"
  done
fi
REMOTE_UPDATE

if [[ "$RESTART" == "1" ]]; then
  ssh "$PROD_HOST" "cd '$PROD_DIR' && if [ -x ./stop-network.sh ] && [ -x ./start-network.sh ]; then ./stop-network.sh && mv velocity/plugins/la-challenge-proxy.jar.next velocity/plugins/la-challenge-proxy.jar && mv servers/lobby/plugins/la-challenge-hub.jar.next servers/lobby/plugins/la-challenge-hub.jar && ./start-network.sh; else echo 'Production start/stop scripts are missing or not executable.' >&2; exit 1; fi"
else
  echo "Lobby and Velocity updates were staged as .next files and require a later --restart deployment to activate."
fi

echo "Production update deployed to $PROD_HOST:$PROD_DIR"

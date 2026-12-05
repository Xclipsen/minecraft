#!/usr/bin/env bash
set -euo pipefail

PROD_HOST="${PROD_HOST:-ionos}"
PROD_DIR="${PROD_DIR:-/root/workspace/network}"

if [[ ! "$PROD_DIR" =~ ^/[A-Za-z0-9._/-]+$ ]]; then
  printf 'Invalid production path: %s\n' "$PROD_DIR" >&2
  exit 1
fi

cd "$(dirname "$0")/.."

read -r -s -p "New Discord bot token: " discord_token
printf '\n'
if [[ -z "$discord_token" ]]; then
  printf 'Discord bot token must not be empty.\n' >&2
  exit 1
fi

rcon_password="$(openssl rand -hex 32)"
environment="$(printf '%s\n' \
  "DISCORD_BOT_TOKEN=$discord_token" \
  "HARDCORE_LOG_FILE=$PROD_DIR/instances/hardcore/logs/latest.log" \
  "HARDCORE_RCON_HOST=127.0.0.1" \
  "HARDCORE_RCON_PORT=25575" \
  "HARDCORE_RCON_PASSWORD=$rcon_password")"
unset discord_token rcon_password

ssh "$PROD_HOST" "mkdir -p '$PROD_DIR/discord-bridge' '$PROD_DIR/secrets'"
rsync -az "discord-bridge/hardcore-discord-bridge.mjs" "$PROD_HOST:$PROD_DIR/discord-bridge/hardcore-discord-bridge.mjs"
rsync -az "discord-bridge/hardcore-discord-bridge.service" "$PROD_HOST:$PROD_DIR/discord-bridge/hardcore-discord-bridge.service"
printf '%s\n' "$environment" | ssh "$PROD_HOST" "umask 077 && tee '$PROD_DIR/secrets/hardcore-discord.env' >/dev/null"
unset environment

ssh "$PROD_HOST" "PROD_DIR='$PROD_DIR' bash -s" <<'REMOTE'
set -euo pipefail
properties="$PROD_DIR/instances/hardcore/server.properties"
environment="$PROD_DIR/secrets/hardcore-discord.env"
service_template="$PROD_DIR/discord-bridge/hardcore-discord-bridge.service"

if [[ ! -f "$properties" ]]; then
  printf 'Missing Hardcore server properties: %s\n' "$properties" >&2
  exit 1
fi

set_property() {
  local file="$1" key="$2" value="$3" temporary found=0 line
  temporary="$(mktemp "${file}.XXXXXX")"
  while IFS= read -r line || [[ -n "$line" ]]; do
    if [[ "$line" == "$key="* ]]; then
      printf '%s=%s\n' "$key" "$value" >>"$temporary"
      found=1
    else
      printf '%s\n' "$line" >>"$temporary"
    fi
  done <"$file"
  if [[ "$found" == "0" ]]; then
    printf '%s=%s\n' "$key" "$value" >>"$temporary"
  fi
  chmod --reference="$file" "$temporary"
  chown --reference="$file" "$temporary"
  mv "$temporary" "$file"
}

rcon_password="$(while IFS='=' read -r key value; do if [[ "$key" == "HARDCORE_RCON_PASSWORD" ]]; then printf '%s' "$value"; break; fi; done <"$environment")"
set_property "$properties" "enable-rcon" "true"
set_property "$properties" "rcon.port" "25575"
set_property "$properties" "rcon.password" "$rcon_password"
chmod 0600 "$properties" "$environment"

node_path="$(command -v node)"
if [[ -z "$node_path" ]] || ! "$node_path" -e 'if (typeof WebSocket !== "function") process.exit(1)'; then
  printf 'Node.js with WebSocket support is required.\n' >&2
  exit 1
fi
rendered_service="$(mktemp)"
while IFS= read -r line || [[ -n "$line" ]]; do
  line="${line//@PROD_DIR@/$PROD_DIR}"
  line="${line//@NODE_PATH@/$node_path}"
  printf '%s\n' "$line" >>"$rendered_service"
done <"$service_template"
install -m 0644 "$rendered_service" /etc/systemd/system/hardcore-discord-bridge.service
rm -f "$rendered_service"
systemctl daemon-reload
systemctl enable hardcore-discord-bridge.service
systemctl restart hardcore-discord-bridge.service
REMOTE

printf 'Discord bridge configured on %s. Restart Hardcore once to activate RCON.\n' "$PROD_HOST"

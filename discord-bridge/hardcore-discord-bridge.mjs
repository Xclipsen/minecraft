import { open } from "node:fs/promises";
import net from "node:net";
import process from "node:process";

const DISCORD_API = "https://discord.com/api/v10";
const DISCORD_GATEWAY = "wss://gateway.discord.gg/?v=10&encoding=json";
const MAX_DISCORD_MESSAGE = 1_900;
const LOG_POLL_MILLIS = 1_000;
const RECONNECT_MILLIS = 5_000;
const CHANNEL_ID = "1530528139388784693";
const COMMAND_USER_ID = "885542911511515146";

export function loadConfig(environment = process.env) {
    return {
        token: required(environment.DISCORD_BOT_TOKEN, "DISCORD_BOT_TOKEN"),
        channelId: CHANNEL_ID,
        commandUserId: COMMAND_USER_ID,
        logFile: environment.HARDCORE_LOG_FILE || "/root/workspace/network/instances/hardcore/logs/latest.log",
        rconHost: environment.HARDCORE_RCON_HOST || "127.0.0.1",
        rconPort: integer(environment.HARDCORE_RCON_PORT || "25575", "HARDCORE_RCON_PORT"),
        rconPassword: required(environment.HARDCORE_RCON_PASSWORD, "HARDCORE_RCON_PASSWORD")
    };
}

export function isAuthorizedCommand(message, config) {
    return message?.channel_id === config.channelId
        && message?.author?.id === config.commandUserId
        && message?.author?.bot !== true
        && normalizeCommand(message.content) !== "";
}

export function normalizeCommand(content) {
    const command = String(content || "").trim();
    return command.startsWith("/") ? command.slice(1).trim() : command;
}

export function isForwardedLogLine(rawLine) {
    const line = stripAnsi(rawLine);
    return !/\[LSS] Disk reader executor saturated, returning rate-limited for /.test(line)
        && (/\b(?:WARN|ERROR|FATAL)\b/.test(line)
        || /]: <[^>]+> /.test(line)
        || /\b(?:joined the game|left the game|lost connection:)\b/.test(line)
        || /\b(?:Starting minecraft server|Done \(|Stopping server|Saving players|All dimensions are saved)\b/.test(line));
}

export function formatLogLine(rawLine) {
    return stripAnsi(rawLine).replaceAll("@", "@\u200b").trim();
}

class DiscordBridge {
    constructor(config) {
        this.config = config;
        this.websocket = null;
        this.heartbeat = null;
        this.reconnect = null;
        this.reconnectAttempts = 0;
        this.sequence = null;
        this.sessionId = null;
        this.resumeGateway = DISCORD_GATEWAY;
        this.awaitingHeartbeatAck = false;
        this.stopping = false;
        this.commandQueue = Promise.resolve();
        this.logQueue = [];
        this.logFlush = null;
    }

    start() {
        this.connectGateway();
        this.followLog().catch(error => this.reportError("Log follower failed", error));
    }

    stop() {
        this.stopping = true;
        clearInterval(this.heartbeat);
        clearTimeout(this.reconnect);
        clearTimeout(this.logFlush);
        this.websocket?.close(1000, "Service stopping");
    }

    onGatewayMessage(rawPayload) {
        let payload;
        try {
            payload = JSON.parse(String(rawPayload));
        } catch (error) {
            this.reportError("Invalid Discord gateway payload", error);
            return;
        }
        if (payload.s !== null && payload.s !== undefined) {
            this.sequence = payload.s;
        }
        if (payload.op === 10) {
            this.startHeartbeat(payload.d.heartbeat_interval);
            this.sessionId ? this.resume() : this.identify();
            return;
        }
        if (payload.op === 1) {
            this.sendHeartbeat();
            return;
        }
        if (payload.op === 11) {
            this.awaitingHeartbeatAck = false;
            return;
        }
        if (payload.op === 7) {
            this.websocket?.close(4000, "Reconnect requested");
            return;
        }
        if (payload.op === 9) {
            if (!payload.d) {
                this.sessionId = null;
                this.sequence = null;
            }
            this.websocket?.close(4000, "Invalid session");
            return;
        }
        if (payload.op === 0 && payload.t === "READY") {
            this.sessionId = payload.d.session_id;
            this.resumeGateway = `${payload.d.resume_gateway_url}/?v=10&encoding=json`;
            this.reconnectAttempts = 0;
            console.log(`Discord connected as ${payload.d.user.username}`);
            void this.enqueueDiscord("Hardcore bridge online. Messages from the authorized user are executed as console commands.")
                .catch(error => this.reportError("Could not send ready message", error));
            return;
        }
        if (payload.op === 0 && payload.t === "RESUMED") {
            this.reconnectAttempts = 0;
            console.log("Discord gateway session resumed");
            return;
        }
        if (payload.op === 0 && payload.t === "MESSAGE_CREATE" && isAuthorizedCommand(payload.d, this.config)) {
            const command = normalizeCommand(payload.d.content);
            this.commandQueue = this.commandQueue
                .then(() => this.executeCommand(command))
                .catch(error => this.reportError("Command execution failed", error));
        }
    }

    identify() {
        this.sendGateway({
            op: 2,
            d: {
                token: this.config.token,
                intents: 33_281,
                properties: { os: "linux", browser: "la-hardcore-bridge", device: "la-hardcore-bridge" }
            }
        });
    }

    resume() {
        this.sendGateway({
            op: 6,
            d: { token: this.config.token, session_id: this.sessionId, seq: this.sequence }
        });
    }

    startHeartbeat(heartbeatMillis) {
        clearInterval(this.heartbeat);
        this.awaitingHeartbeatAck = false;
        const firstHeartbeat = setTimeout(() => {
            this.sendHeartbeat();
            this.heartbeat = setInterval(() => {
                if (this.awaitingHeartbeatAck) {
                    this.websocket?.close(4000, "Heartbeat ACK missing");
                    return;
                }
                this.sendHeartbeat();
            }, heartbeatMillis);
        }, Math.floor(Math.random() * heartbeatMillis));
        this.heartbeat = firstHeartbeat;
    }

    sendHeartbeat() {
        this.awaitingHeartbeatAck = true;
        this.sendGateway({ op: 1, d: this.sequence });
    }

    onGatewayClose(event) {
        clearInterval(this.heartbeat);
        this.heartbeat = null;
        this.awaitingHeartbeatAck = false;
        if ([4004, 4010, 4011, 4012, 4013, 4014].includes(event.code)) {
            this.reportError(`Fatal Discord gateway close ${event.code}`, event.reason);
            this.stop();
            process.exitCode = 0;
            return;
        }
        if ([4007, 4009].includes(event.code)) {
            this.sessionId = null;
            this.sequence = null;
            this.resumeGateway = DISCORD_GATEWAY;
        }
        this.scheduleReconnect();
    }

    connectGateway() {
        if (this.stopping) {
            return;
        }
        const websocket = new WebSocket(this.sessionId ? this.resumeGateway : DISCORD_GATEWAY);
        this.websocket = websocket;
        websocket.addEventListener("message", event => this.onGatewayMessage(event.data));
        websocket.addEventListener("close", event => this.onGatewayClose(event));
        websocket.addEventListener("error", event => this.reportError("Discord gateway error", event.error));
    }

    scheduleReconnect() {
        if (!this.stopping && this.reconnect === null) {
            const delay = Math.min(RECONNECT_MILLIS * (2 ** this.reconnectAttempts), 60_000);
            this.reconnectAttempts++;
            this.reconnect = setTimeout(() => {
                this.reconnect = null;
                this.connectGateway();
            }, delay);
        }
    }

    enqueueDiscord(content) {
        this.discordQueue = (this.discordQueue || Promise.resolve())
            .catch(() => undefined)
            .then(() => this.sendDiscord(content));
        return this.discordQueue;
    }

    sendGateway(payload) {
        if (this.websocket?.readyState === WebSocket.OPEN) {
            this.websocket.send(JSON.stringify(payload));
        }
    }

    async executeCommand(command) {
        console.log(`Executing an authorized Discord command (length ${command.length})`);
        try {
            const response = await sendRconCommand(this.config, command);
            await this.enqueueDiscord(commandResult("Command", command, response || "Command executed."));
        } catch (error) {
            await this.enqueueDiscord(commandResult("Command failed", command, error.message));
        }
    }

    async followLog() {
        let identity = null;
        let offset = 0;
        let partial = "";
        while (!this.stopping) {
            try {
                const file = await open(this.config.logFile, "r");
                try {
                    const details = await file.stat();
                    const nextIdentity = `${details.dev}:${details.ino}`;
                    if (identity === null) {
                        identity = nextIdentity;
                        offset = details.size;
                    } else if (identity !== nextIdentity || details.size < offset) {
                        identity = nextIdentity;
                        offset = 0;
                        partial = "";
                    }
                    if (details.size > offset) {
                        const length = details.size - offset;
                        const buffer = Buffer.alloc(length);
                        const { bytesRead } = await file.read(buffer, 0, length, offset);
                        offset += bytesRead;
                        const lines = (partial + buffer.subarray(0, bytesRead).toString("utf8")).split(/\r?\n/);
                        partial = lines.pop() || "";
                        for (const line of lines) {
                            if (isForwardedLogLine(line)) {
                                this.queueLog(formatLogLine(line));
                            }
                        }
                    }
                } finally {
                    await file.close();
                }
            } catch (error) {
                if (error.code !== "ENOENT") {
                    this.reportError("Could not read Hardcore log", error);
                }
            }
            await sleep(LOG_POLL_MILLIS);
        }
    }

    queueLog(line) {
        this.logQueue.push(line);
        if (this.logFlush === null) {
            this.logFlush = setTimeout(() => this.flushLogs(), 1_000);
        }
    }

    async flushLogs() {
        this.logFlush = null;
        while (this.logQueue.length > 0) {
            let content = "";
            let count = 0;
            while (count < this.logQueue.length) {
                const candidate = `${content}${content ? "\n" : ""}${this.logQueue[count]}`;
                if (candidate.length > MAX_DISCORD_MESSAGE - 8 && content) {
                    break;
                }
                content = candidate.slice(0, MAX_DISCORD_MESSAGE - 8);
                count++;
            }
            try {
                await this.enqueueDiscord(codeBlock(content));
                this.logQueue.splice(0, count);
            } catch (error) {
                this.reportError("Could not forward logs", error);
                this.logFlush = setTimeout(() => this.flushLogs(), RECONNECT_MILLIS);
                return;
            }
        }
    }

    async sendDiscord(content) {
        for (let attempt = 0; attempt < 4; attempt++) {
            let response;
            try {
                response = await fetch(`${DISCORD_API}/channels/${this.config.channelId}/messages`, {
                    method: "POST",
                    headers: {
                        authorization: `Bot ${this.config.token}`,
                        "content-type": "application/json"
                    },
                    body: JSON.stringify({ content: content.slice(0, 2_000), allowed_mentions: { parse: [] } })
                });
            } catch (error) {
                if (attempt === 3) {
                    throw error;
                }
                await sleep(RECONNECT_MILLIS * (attempt + 1));
                continue;
            }
            if (response.status === 429) {
                const rateLimit = await response.json();
                await sleep(Math.ceil(Number(rateLimit.retry_after || 1) * 1_000));
                continue;
            }
            if (!response.ok) {
                if (response.status >= 500 && attempt < 3) {
                    await sleep(RECONNECT_MILLIS * (attempt + 1));
                    continue;
                }
                throw new Error(`Discord API ${response.status}: ${await response.text()}`);
            }
            return;
        }
        throw new Error("Discord API rate limit did not clear");
    }

    reportError(message, error) {
        console.error(`${message}:`, error?.stack || error || "unknown error");
    }
}

export function sendRconCommand(config, command) {
    return new Promise((resolve, reject) => {
        const socket = net.createConnection({ host: config.rconHost, port: config.rconPort });
        let buffer = Buffer.alloc(0);
        let authenticated = false;
        let response = "";
        let responseTimer = null;
        let settled = false;
        const timeout = setTimeout(() => finish(new Error("RCON timed out")), 5_000);

        function finish(error) {
            if (settled) {
                return;
            }
            settled = true;
            clearTimeout(timeout);
            clearTimeout(responseTimer);
            socket.destroy();
            error ? reject(error) : resolve(response.trim());
        }

        socket.on("connect", () => socket.write(rconPacket(1, 3, config.rconPassword)));
        socket.on("data", chunk => {
            buffer = Buffer.concat([buffer, chunk]);
            while (buffer.length >= 4) {
                const packetLength = buffer.readInt32LE(0);
                if (packetLength < 10 || packetLength > 4_096) {
                    finish(new Error("Invalid RCON packet"));
                    return;
                }
                if (buffer.length < packetLength + 4) {
                    return;
                }
                const packet = buffer.subarray(4, packetLength + 4);
                buffer = buffer.subarray(packetLength + 4);
                const requestId = packet.readInt32LE(0);
                const type = packet.readInt32LE(4);
                const body = packet.subarray(8, packet.length - 2).toString("utf8");
                if (!authenticated && type === 2) {
                    if (requestId === -1) {
                        finish(new Error("RCON authentication failed"));
                        return;
                    }
                    authenticated = true;
                    socket.write(rconPacket(2, 2, command));
                    continue;
                }
                if (authenticated && requestId === 2) {
                    response += body;
                    clearTimeout(responseTimer);
                    responseTimer = setTimeout(() => finish(), 500);
                }
            }
        });
        socket.on("error", error => finish(error));
        socket.on("close", () => {
            if (authenticated && responseTimer !== null) {
                finish();
            }
        });
    });
}

function rconPacket(requestId, type, body) {
    const payload = Buffer.from(body, "utf8");
    const packet = Buffer.alloc(payload.length + 14);
    packet.writeInt32LE(payload.length + 10, 0);
    packet.writeInt32LE(requestId, 4);
    packet.writeInt32LE(type, 8);
    payload.copy(packet, 12);
    return packet;
}

function required(value, name) {
    if (!value?.trim()) {
        throw new Error(`Missing required environment variable ${name}`);
    }
    return value.trim();
}

function integer(value, name) {
    const parsed = Number.parseInt(value, 10);
    if (!Number.isInteger(parsed) || parsed < 1 || parsed > 65_535) {
        throw new Error(`Invalid ${name}: ${value}`);
    }
    return parsed;
}

function stripAnsi(value) {
    return String(value || "").replace(/\x1B\[[0-?]*[ -/]*[@-~]/g, "");
}

function inlineCode(value) {
    return `\`${String(value).replaceAll("`", "'").slice(0, 1_800)}\``;
}

function codeBlock(value) {
    return `\`\`\`\n${String(value || "").replaceAll("```", "''' ").slice(0, MAX_DISCORD_MESSAGE)}\n\`\`\``;
}

function commandResult(label, command, result) {
    return `${label}: ${inlineCode(String(command).slice(0, 300))}\n${codeBlock(String(result).slice(0, 1_500))}`;
}

function sleep(milliseconds) {
    return new Promise(resolve => setTimeout(resolve, milliseconds));
}

if (process.argv[1] && import.meta.url === new URL(`file://${process.argv[1]}`).href) {
    let bridge;
    try {
        bridge = new DiscordBridge(loadConfig());
        bridge.start();
    } catch (error) {
        console.error(error.stack || error);
        process.exit(1);
    }
    process.on("SIGTERM", () => bridge.stop());
    process.on("SIGINT", () => bridge.stop());
}

import assert from "node:assert/strict";
import test from "node:test";
import {
    formatLogLine,
    isAuthorizedCommand,
    isForwardedLogLine,
    loadConfig,
    normalizeCommand
} from "./hardcore-discord-bridge.mjs";

const config = {
    channelId: "1530528139388784693",
    commandUserId: "885542911511515146"
};

test("accepts commands only from the configured user and channel", () => {
    assert.equal(isAuthorizedCommand({
        channel_id: config.channelId,
        author: { id: config.commandUserId, bot: false },
        content: "/time set day"
    }, config), true);
    assert.equal(isAuthorizedCommand({
        channel_id: "other",
        author: { id: config.commandUserId, bot: false },
        content: "stop"
    }, config), false);
    assert.equal(isAuthorizedCommand({
        channel_id: config.channelId,
        author: { id: "other", bot: false },
        content: "op player"
    }, config), false);
    assert.equal(isAuthorizedCommand({
        channel_id: config.channelId,
        author: { id: config.commandUserId, bot: true },
        content: "stop"
    }, config), false);
});

test("normalizes optional Minecraft slash", () => {
    assert.equal(normalizeCommand(" /weather clear "), "weather clear");
    assert.equal(normalizeCommand("say hello"), "say hello");
    assert.equal(normalizeCommand("   "), "");
});

test("forwards chat, lifecycle and actionable warnings but not noisy LSS messages", () => {
    assert.equal(isForwardedLogLine("[12:00:00 INFO]: <Xclipsen> hello"), true);
    assert.equal(isForwardedLogLine("[12:00:00 INFO]: Xclipsen joined the game"), true);
    assert.equal(isForwardedLogLine("[12:00:00 WARN]: Server is overloaded"), true);
    assert.equal(isForwardedLogLine("[12:00:00 INFO]: [LSS] Saved 800000 timestamp entries"), false);
    assert.equal(isForwardedLogLine("[12:16:52] [LSS Processing Thread/WARN]: [LSS] Disk reader executor saturated, returning rate-limited for -664,131"), false);
});

test("neutralizes Discord mentions in log output", () => {
    assert.equal(formatLogLine("[INFO]: <Player> @everyone hi"), "[INFO]: <Player> @\u200beveryone hi");
});

test("loads secrets from environment and validates the RCON port", () => {
    const loaded = loadConfig({
        DISCORD_BOT_TOKEN: "token",
        HARDCORE_RCON_PASSWORD: "password",
        HARDCORE_RCON_PORT: "25576"
    });
    assert.equal(loaded.channelId, config.channelId);
    assert.equal(loaded.commandUserId, config.commandUserId);
    assert.equal(loaded.rconPort, 25576);
    assert.throws(() => loadConfig({ DISCORD_BOT_TOKEN: "token", HARDCORE_RCON_PASSWORD: "password", HARDCORE_RCON_PORT: "bad" }));
});

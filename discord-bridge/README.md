# Hardcore Discord Bridge

The standalone Node.js bridge forwards selected Hardcore server log lines to Discord channel
`1530528139388784693`. Every non-empty message sent there by Discord user
`885542911511515146` is executed through Minecraft RCON. Messages from every other user,
bot, or channel are ignored.

## Discord setup

1. Create or reset the bot token in the Discord Developer Portal.
2. Enable the privileged **Message Content Intent** for the bot.
3. Invite the bot with `View Channel`, `Send Messages`, and `Read Message History` in the
   configured channel.
4. Run `scripts/configure-hardcore-discord.sh`. It prompts for the token without displaying
   it and stores the Production environment with mode `0600`.
5. Restart the Hardcore instance once so Paper loads the generated RCON configuration.

Never place the bot token or RCON password in Git, chat, command-line arguments, or the
example environment file.

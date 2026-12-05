package io.github.la.pvp.duel;

import io.github.la.pvp.kit.KitManager;
import io.github.la.pvp.kit.PvpKit;
import io.github.la.pvp.match.MatchManager;
import io.github.la.pvp.queue.QueueService;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class DuelInviteService {
    private final JavaPlugin plugin;
    private final KitManager kitManager;
    private final MatchManager matchManager;
    private final QueueService queueService;
    private final int ttlSeconds;
    private final Map<UUID, Map<UUID, Invite>> invitesByTarget = new HashMap<>();

    public DuelInviteService(JavaPlugin plugin, KitManager kitManager, MatchManager matchManager, QueueService queueService) {
        this.plugin = plugin;
        this.kitManager = kitManager;
        this.matchManager = matchManager;
        this.queueService = queueService;
        this.ttlSeconds = Math.max(10, plugin.getConfig().getInt("duels.invite-ttl-seconds", 60));
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::expireInvites, 20L, 20L);
    }

    public boolean invite(Player sender, Player target, String kitId) {
        if (sender.getUniqueId().equals(target.getUniqueId())) {
            sender.sendMessage("You cannot duel yourself.");
            return false;
        }
        Optional<PvpKit> kit = this.kitManager.kit(kitId);
        if (kit.isEmpty()) {
            sender.sendMessage("Unknown kit: " + kitId);
            return false;
        }
        if (this.matchManager.isBusy(sender.getUniqueId()) || this.matchManager.isBusy(target.getUniqueId())) {
            sender.sendMessage("Both players must be out of matches.");
            return false;
        }
        if (this.queueService.isQueued(sender.getUniqueId()) || this.queueService.isQueued(target.getUniqueId())) {
            sender.sendMessage("Both players must leave queues before dueling.");
            return false;
        }
        Invite existing = this.invitesByTarget.getOrDefault(target.getUniqueId(), Map.of()).get(sender.getUniqueId());
        if (existing != null && existing.expiresAt() > System.currentTimeMillis()) {
            sender.sendMessage("A duel invite to " + target.getName() + " is already pending.");
            return false;
        }
        long expiresAt = System.currentTimeMillis() + this.ttlSeconds * 1000L;
        this.invitesByTarget.computeIfAbsent(target.getUniqueId(), ignored -> new HashMap<>())
            .put(sender.getUniqueId(), new Invite(sender.getUniqueId(), target.getUniqueId(), kit.get().id(), expiresAt));
        sender.sendMessage("Duel invite sent to " + target.getName() + " with kit " + kit.get().displayName() + ".");
        target.sendMessage(sender.getName() + " invited you to a duel with kit " + kit.get().displayName() + ". Use /duel accept " + sender.getName() + " or /duel deny " + sender.getName() + ".");
        return true;
    }

    public void accept(Player target, String senderName) {
        Invite invite = invite(target, senderName);
        if (invite == null) {
            target.sendMessage("No active invite from " + senderName + ".");
            return;
        }
        Player sender = Bukkit.getPlayer(invite.sender());
        if (sender == null || !sender.isOnline()) {
            remove(invite);
            target.sendMessage("That player is no longer online.");
            return;
        }
        Optional<PvpKit> kit = this.kitManager.kit(invite.kitId());
        if (kit.isEmpty()) {
            remove(invite);
            target.sendMessage("The invite kit no longer exists.");
            return;
        }
        if (this.matchManager.isBusy(sender.getUniqueId()) || this.matchManager.isBusy(target.getUniqueId())
            || this.queueService.isQueued(sender.getUniqueId()) || this.queueService.isQueued(target.getUniqueId())) {
            target.sendMessage("Both players must be available before the duel can start.");
            return;
        }
        boolean started = this.matchManager.startMatch(sender, target, kit.get());
        if (!started) {
            target.sendMessage("No free arena for " + kit.get().displayName() + " right now.");
            sender.sendMessage("No free arena for " + kit.get().displayName() + " right now.");
            return;
        }
        remove(invite);
    }

    public void deny(Player target, String senderName) {
        Invite invite = invite(target, senderName);
        if (invite == null) {
            target.sendMessage("No active invite from " + senderName + ".");
            return;
        }
        Player sender = Bukkit.getPlayer(invite.sender());
        remove(invite);
        target.sendMessage("Duel invite denied.");
        if (sender != null) {
            sender.sendMessage(target.getName() + " denied your duel invite.");
        }
    }

    public void accept(Player target, UUID senderUuid) {
        Invite invite = invite(target, senderUuid);
        if (invite == null) {
            target.sendMessage("No active invite from that player.");
            return;
        }
        accept(target, invite);
    }

    public void deny(Player target, UUID senderUuid) {
        Invite invite = invite(target, senderUuid);
        if (invite == null) {
            target.sendMessage("No active invite from that player.");
            return;
        }
        deny(target, invite);
    }

    public void clearPlayer(UUID uuid) {
        this.invitesByTarget.remove(uuid);
        for (Map<UUID, Invite> invites : this.invitesByTarget.values()) {
            invites.remove(uuid);
        }
    }

    public void clear() {
        this.invitesByTarget.clear();
    }

    private Invite invite(Player target, String senderName) {
        expireInvites();
        Map<UUID, Invite> invites = this.invitesByTarget.get(target.getUniqueId());
        if (invites == null) {
            return null;
        }
        for (Invite invite : invites.values()) {
            Player sender = Bukkit.getPlayer(invite.sender());
            if (sender != null && sender.getName().equalsIgnoreCase(senderName)) {
                return invite;
            }
        }
        return null;
    }

    private Invite invite(Player target, UUID senderUuid) {
        expireInvites();
        return this.invitesByTarget.getOrDefault(target.getUniqueId(), Map.of()).get(senderUuid);
    }

    private void accept(Player target, Invite invite) {
        Player sender = Bukkit.getPlayer(invite.sender());
        if (sender == null || !sender.isOnline()) {
            remove(invite);
            target.sendMessage("That player is no longer online.");
            return;
        }
        Optional<PvpKit> kit = this.kitManager.kit(invite.kitId());
        if (kit.isEmpty()) {
            remove(invite);
            target.sendMessage("The invite kit no longer exists.");
            return;
        }
        if (this.matchManager.isBusy(sender.getUniqueId()) || this.matchManager.isBusy(target.getUniqueId())
            || this.queueService.isQueued(sender.getUniqueId()) || this.queueService.isQueued(target.getUniqueId())) {
            target.sendMessage("Both players must be available before the duel can start.");
            return;
        }
        boolean started = this.matchManager.startMatch(sender, target, kit.get());
        if (!started) {
            target.sendMessage("No free arena for " + kit.get().displayName() + " right now.");
            sender.sendMessage("No free arena for " + kit.get().displayName() + " right now.");
            return;
        }
        remove(invite);
    }

    private void deny(Player target, Invite invite) {
        Player sender = Bukkit.getPlayer(invite.sender());
        remove(invite);
        target.sendMessage("Duel invite denied.");
        if (sender != null) {
            sender.sendMessage(target.getName() + " denied your duel invite.");
        }
    }

    private void remove(Invite invite) {
        Map<UUID, Invite> invites = this.invitesByTarget.get(invite.target());
        if (invites != null) {
            invites.remove(invite.sender());
            if (invites.isEmpty()) {
                this.invitesByTarget.remove(invite.target());
            }
        }
    }

    private void expireInvites() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Map<UUID, Invite>>> targetIterator = this.invitesByTarget.entrySet().iterator(); targetIterator.hasNext();) {
            Map.Entry<UUID, Map<UUID, Invite>> targetEntry = targetIterator.next();
            targetEntry.getValue().values().removeIf(invite -> invite.expiresAt() <= now);
            if (targetEntry.getValue().isEmpty()) {
                targetIterator.remove();
            }
        }
    }

    private record Invite(UUID sender, UUID target, String kitId, long expiresAt) {
    }
}

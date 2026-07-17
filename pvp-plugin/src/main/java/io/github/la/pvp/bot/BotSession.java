package io.github.la.pvp.bot;

import io.github.la.pvp.arena.Arena;
import io.github.la.pvp.kit.PvpKit;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffectType;

public final class BotSession {
    private final UUID id;
    private final UUID matchId;
    private final UUID humanId;
    private final PvpKit kit;
    private final BotDifficulty difficulty;
    private final Arena arena;
    private final NPC npc;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private boolean active;
    private boolean ending;
    private long ticks;
    private Location lastSeen;
    private long lastSeenAt;
    private Location navigationTarget;
    private Location lookTarget;
    private BotMovementPolicy.Mode movementMode;
    private long navigationRefreshAt;
    private long lookLockUntil;
    private PendingAction pendingAction;
    private ConsumableAction consumableAction;
    private double aimYawError;
    private double aimPitchError;
    private long aimRefreshAt;
    private int strafeDirection;
    private long strafeSwitchAt;
    private long sprintResumeAt;
    private long retreatUntil;
    private long jumpReleaseAt;
    private long actionLockUntil;
    private long aimAppliedAt = -1L;
    private boolean aimInitialized;
    private float aimYaw;
    private float aimPitch;

    BotSession(UUID id, UUID matchId, UUID humanId, PvpKit kit, BotDifficulty difficulty, Arena arena, NPC npc) {
        this.id = id;
        this.matchId = matchId;
        this.humanId = humanId;
        this.kit = kit;
        this.difficulty = difficulty;
        this.arena = arena;
        this.npc = npc;
    }

    public UUID id() {
        return this.id;
    }

    public UUID matchId() {
        return this.matchId;
    }

    public UUID humanId() {
        return this.humanId;
    }

    public PvpKit kit() {
        return this.kit;
    }

    public BotDifficulty difficulty() {
        return this.difficulty;
    }

    public Arena arena() {
        return this.arena;
    }

    public NPC npc() {
        return this.npc;
    }

    public Player player() {
        return this.npc.isSpawned() && this.npc.getEntity() instanceof Player player ? player : null;
    }

    public boolean active() {
        return this.active;
    }

    void active(boolean active) {
        this.active = active;
        if (!active) {
            clearTransientState();
        }
    }

    boolean ending() {
        return this.ending;
    }

    void ending(boolean ending) {
        this.ending = ending;
        if (ending) {
            clearTransientState();
        }
    }

    long tick(int amount) {
        this.ticks += amount;
        return this.ticks;
    }

    long ticks() {
        return this.ticks;
    }

    boolean ready(String action) {
        return this.cooldowns.getOrDefault(action, 0L) <= this.ticks;
    }

    void cooldown(String action, int ticks) {
        this.cooldowns.put(action, this.ticks + ticks);
    }

    Location lastSeen() {
        return this.lastSeen == null ? null : this.lastSeen.clone();
    }

    void lastSeen(Location lastSeen) {
        this.lastSeen = lastSeen.clone();
        this.lastSeenAt = this.ticks;
    }

    boolean sawRecently(long graceTicks) {
        return this.lastSeen != null && this.ticks - this.lastSeenAt <= graceTicks;
    }

    void clearLastSeen() {
        this.lastSeen = null;
        this.lastSeenAt = 0L;
    }

    Location navigationTarget() {
        return this.navigationTarget == null ? null : this.navigationTarget.clone();
    }

    void navigationTarget(Location navigationTarget) {
        this.navigationTarget = navigationTarget == null ? null : navigationTarget.clone();
    }

    BotMovementPolicy.Mode movementMode() {
        return this.movementMode;
    }

    long navigationRefreshAt() {
        return this.navigationRefreshAt;
    }

    void commitNavigation(BotMovementPolicy.Mode mode, long durationTicks) {
        this.movementMode = mode;
        this.navigationRefreshAt = this.ticks + durationTicks;
    }

    void clearNavigation() {
        this.navigationTarget = null;
        this.movementMode = null;
        this.navigationRefreshAt = 0L;
    }

    Location lookTarget() {
        return this.lookTarget == null ? null : this.lookTarget.clone();
    }

    void lookTarget(Location lookTarget) {
        this.lookTarget = lookTarget == null ? null : lookTarget.clone();
    }

    void combatLookTarget(Location lookTarget) {
        if (this.ticks >= this.lookLockUntil) {
            lookTarget(lookTarget);
        }
    }

    void lockLookTarget(Location lookTarget, long durationTicks) {
        lookTarget(lookTarget);
        this.lookLockUntil = this.ticks + durationTicks;
    }

    PendingAction pendingAction() {
        return this.pendingAction;
    }

    boolean beginPending(PendingAction pendingAction) {
        if (this.pendingAction != null) {
            return false;
        }
        this.pendingAction = pendingAction;
        return true;
    }

    void clearPending() {
        this.pendingAction = null;
    }

    ConsumableAction consumableAction() {
        return this.consumableAction;
    }

    boolean beginConsumable(ConsumableAction consumableAction) {
        if (this.consumableAction != null || this.pendingAction != null) {
            return false;
        }
        this.consumableAction = consumableAction;
        return true;
    }

    void clearConsumable() {
        this.consumableAction = null;
    }

    double aimYawError() {
        return this.aimYawError;
    }

    double aimPitchError() {
        return this.aimPitchError;
    }

    boolean aimErrorExpired() {
        return this.ticks >= this.aimRefreshAt;
    }

    void aimError(double yaw, double pitch, long holdTicks) {
        this.aimYawError = yaw;
        this.aimPitchError = pitch;
        this.aimRefreshAt = this.ticks + holdTicks;
    }

    int strafeDirection() {
        return this.strafeDirection;
    }

    boolean shouldSwitchStrafe() {
        return this.strafeDirection == 0 || this.ticks >= this.strafeSwitchAt;
    }

    void switchStrafe(int direction, long holdTicks) {
        this.strafeDirection = direction < 0 ? -1 : 1;
        this.strafeSwitchAt = this.ticks + holdTicks;
    }

    long sprintResumeAt() {
        return this.sprintResumeAt;
    }

    void sprintResumeAt(long sprintResumeAt) {
        this.sprintResumeAt = sprintResumeAt;
    }

    long jumpReleaseAt() {
        return this.jumpReleaseAt;
    }

    void jumpReleaseAt(long jumpReleaseAt) {
        this.jumpReleaseAt = jumpReleaseAt;
    }

    boolean actionsLocked() {
        return this.ticks < this.actionLockUntil;
    }

    void lockActions(long durationTicks) {
        this.actionLockUntil = Math.max(this.actionLockUntil, this.ticks + durationTicks);
    }

    boolean claimAimStep() {
        if (this.aimAppliedAt == this.ticks) {
            return false;
        }
        this.aimAppliedAt = this.ticks;
        return true;
    }

    boolean aimInitialized() {
        return this.aimInitialized;
    }

    float aimYaw() {
        return this.aimYaw;
    }

    float aimPitch() {
        return this.aimPitch;
    }

    void aim(float yaw, float pitch) {
        this.aimInitialized = true;
        this.aimYaw = yaw;
        this.aimPitch = pitch;
    }

    boolean retreating() {
        return this.ticks < this.retreatUntil;
    }

    void retreatFor(long durationTicks) {
        this.retreatUntil = Math.max(this.retreatUntil, this.ticks + durationTicks);
    }

    boolean has(Material material) {
        Player player = player();
        return player != null && (player.getInventory().contains(material) || player.getInventory().getItemInOffHand().getType() == material);
    }

    int count(Material material) {
        Player player = player();
        if (player == null) {
            return 0;
        }
        int amount = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && item.getType() == material) {
                amount += item.getAmount();
            }
        }
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (offhand.getType() == material) {
            amount += offhand.getAmount();
        }
        return amount;
    }

    boolean consume(Material material) {
        Player player = player();
        if (player == null) {
            return false;
        }
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (offhand.getType() == material) {
            player.getInventory().setItemInOffHand(decrement(offhand));
            return true;
        }
        for (int slot = 0; slot < player.getInventory().getStorageContents().length; slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (item != null && item.getType() == material) {
                player.getInventory().setItem(slot, decrement(item));
                return true;
            }
        }
        return false;
    }

    boolean hasPotion(Material material, PotionEffectType effectType) {
        Player player = player();
        if (player == null) {
            return false;
        }
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (isPotion(item, material, effectType)) {
                return true;
            }
        }
        return false;
    }

    ItemStack takePotion(Material material, PotionEffectType effectType) {
        Player player = player();
        if (player == null) {
            return null;
        }
        for (int slot = 0; slot < player.getInventory().getStorageContents().length; slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (!isPotion(item, material, effectType)) {
                continue;
            }
            ItemStack taken = item.clone();
            taken.setAmount(1);
            player.getInventory().setItem(slot, decrement(item));
            return taken;
        }
        return null;
    }

    boolean holdPotion(Material material, PotionEffectType effectType) {
        Player player = player();
        if (player == null) {
            return false;
        }
        for (int slot = 0; slot < 9; slot++) {
            if (isPotion(player.getInventory().getItem(slot), material, effectType)) {
                player.getInventory().setHeldItemSlot(slot);
                return true;
            }
        }
        return false;
    }

    boolean consumeReplacing(Material material, Material replacement) {
        Player player = player();
        if (!consume(material) || player == null) {
            return false;
        }
        player.getInventory().addItem(new ItemStack(replacement));
        return true;
    }

    boolean hold(Material material) {
        Player player = player();
        if (player == null) {
            return false;
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (item != null && item.getType() == material) {
                player.getInventory().setHeldItemSlot(slot);
                return true;
            }
        }
        return false;
    }

    private void clearTransientState() {
        this.pendingAction = null;
        this.consumableAction = null;
        clearNavigation();
        this.lookTarget = null;
        this.lookLockUntil = 0L;
        this.retreatUntil = 0L;
        this.sprintResumeAt = 0L;
        this.jumpReleaseAt = 0L;
        this.actionLockUntil = 0L;
    }

    enum PendingActionType {
        PLACE_BLOCK,
        PLACE_FLUID,
        PLACE_CRYSTAL,
        DETONATE_CRYSTAL,
        PLACE_ANCHOR,
        DETONATE_ANCHOR,
        USE_WIND_CHARGE
    }

    record PendingAction(
        PendingActionType type,
        Location target,
        Material placed,
        Material consumed,
        Material replacement,
        UUID entityId,
        BotActionWindup windup
    ) {
        PendingAction {
            target = target.clone();
        }

        @Override
        public Location target() {
            return this.target.clone();
        }
    }

    enum ConsumableActionType {
        GOLDEN_APPLE
    }

    record ConsumableAction(ConsumableActionType type, long completeAt, int startingAmount) {
    }

    private static ItemStack decrement(ItemStack item) {
        if (item.getAmount() <= 1) {
            return null;
        }
        item.setAmount(item.getAmount() - 1);
        return item;
    }

    private static boolean isPotion(ItemStack item, Material material, PotionEffectType effectType) {
        return item != null
            && item.getType() == material
            && item.getItemMeta() instanceof PotionMeta meta
            && meta.hasCustomEffect(effectType);
    }
}

package io.github.la.pvp.bot;

import io.github.la.pvp.arena.Arena;
import io.github.la.pvp.kit.PvpKit;
import io.github.la.pvp.match.MatchManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.event.NPCDeathEvent;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.trait.RotationTrait;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.RespawnAnchor;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.entity.WindCharge;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.bukkit.util.BoundingBox;

public final class BotManager implements Listener {
    private final JavaPlugin plugin;
    private final MatchManager matchManager;
    private final Map<UUID, BotSession> sessions = new HashMap<>();
    private final Map<UUID, BotSession> entitySessions = new HashMap<>();
    private final boolean enabled;
    private final int maxSimultaneous;
    private final int controllerInterval;
    private final int decisionInterval;
    private final int navigationInterval;
    private final int windupMin;
    private final int windupMax;
    private final int detonationWindup;
    private final int maximumLookTicks;
    private final int aimErrorHoldTicks;
    private final int strafeMinTicks;
    private final int strafeMaxTicks;
    private final int waypointMinTicks;
    private final int waypointMaxTicks;
    private final int stationaryTicks;
    private final int lostSightGraceTicks;
    private final int sprintResetTicks;
    private final int healRetreatTicks;
    private final int failedDecisionRetryTicks;
    private final int gappleUseTicks;
    private final double placementReach;
    private final double placementLookTolerance;
    private final double shotLookTolerance;
    private final double navigationTargetTolerance;
    private final double navigationArrivalDistance;
    private final double arenaEdgeMargin;
    private final double orbitStep;
    private final double kiteStep;
    private final double bowKiteDistance;
    private final double crystalSafeDistance;
    private final float maximumYawPerTick;
    private final float maximumPitchPerTick;

    public BotManager(JavaPlugin plugin, MatchManager matchManager) {
        this.plugin = plugin;
        this.matchManager = matchManager;
        this.enabled = plugin.getConfig().getBoolean("bots.enabled", true);
        this.maxSimultaneous = Math.max(1, plugin.getConfig().getInt("bots.max-simultaneous", 4));
        this.controllerInterval = boundedInt("bots.controller-interval-ticks", 1, 1, 4);
        this.decisionInterval = Math.max(2, plugin.getConfig().getInt("bots.decision-interval-ticks", 4));
        this.navigationInterval = Math.max(this.controllerInterval, plugin.getConfig().getInt("bots.navigation-update-ticks", 8));
        this.windupMin = boundedInt("bots.placement.windup-min-ticks", 3, 1, 20);
        this.windupMax = Math.max(this.windupMin, boundedInt("bots.placement.windup-max-ticks", 6, 1, 30));
        this.detonationWindup = boundedInt("bots.placement.detonation-windup-ticks", 2, 1, 10);
        this.maximumLookTicks = boundedInt("bots.placement.maximum-look-ticks", 20, 4, 60);
        this.aimErrorHoldTicks = boundedInt("bots.rotation.aim-error-hold-ticks", 16, 4, 80);
        this.strafeMinTicks = boundedInt("bots.movement.strafe-switch-min-ticks", 24, 5, 200);
        this.strafeMaxTicks = Math.max(this.strafeMinTicks, boundedInt("bots.movement.strafe-switch-max-ticks", 50, 5, 300));
        this.waypointMinTicks = boundedInt("bots.movement.waypoint-min-ticks", 16, 8, 80);
        this.waypointMaxTicks = Math.max(this.waypointMinTicks, boundedInt("bots.movement.waypoint-max-ticks", 28, 8, 120));
        this.stationaryTicks = boundedInt("bots.movement.stationary-ticks", 40, 20, 200);
        this.lostSightGraceTicks = boundedInt("bots.movement.lost-sight-grace-ticks", 10, 0, 40);
        this.sprintResetTicks = boundedInt("bots.movement.sprint-reset-ticks", 2, 1, 8);
        this.healRetreatTicks = boundedInt("bots.movement.heal-retreat-ticks", 34, 5, 100);
        this.failedDecisionRetryTicks = boundedInt("bots.failed-decision-retry-ticks", 2, 1, 5);
        this.gappleUseTicks = boundedInt("bots.consumables.gapple-use-ticks", 32, 20, 50);
        this.placementReach = boundedDouble("bots.placement.reach", 5.0D, 3.0D, 6.0D);
        this.placementLookTolerance = boundedDouble("bots.rotation.placement-tolerance-degrees", 3.0D, 0.5D, 12.0D);
        this.shotLookTolerance = boundedDouble("bots.rotation.shot-tolerance-degrees", 12.0D, 2.0D, 35.0D);
        this.navigationTargetTolerance = boundedDouble("bots.movement.target-change-distance", 0.8D, 0.25D, 4.0D);
        this.navigationArrivalDistance = boundedDouble("bots.movement.arrival-distance", 0.9D, 0.4D, 2.0D);
        this.arenaEdgeMargin = boundedDouble("bots.movement.arena-edge-margin", 3.0D, 1.0D, 8.0D);
        this.orbitStep = boundedDouble("bots.movement.orbit-step", 3.2D, 1.0D, 7.0D);
        this.kiteStep = boundedDouble("bots.movement.kite-step", 5.0D, 2.0D, 9.0D);
        this.bowKiteDistance = boundedDouble("bots.movement.bow-kite-distance", 10.5D, 6.0D, 18.0D);
        this.crystalSafeDistance = boundedDouble("bots.placement.crystal-safe-distance", 4.5D, 3.0D, 8.0D);
        this.maximumYawPerTick = (float) boundedDouble("bots.rotation.max-yaw-degrees-per-tick", 18.0D, 2.0D, 45.0D);
        this.maximumPitchPerTick = (float) boundedDouble("bots.rotation.max-pitch-degrees-per-tick", 12.0D, 2.0D, 35.0D);
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> tick(), this.controllerInterval, this.controllerInterval);
    }

    public boolean startTraining(Player human, PvpKit kit, BotDifficulty difficulty) {
        if (!this.enabled) {
            human.sendMessage("Bot training is disabled.");
            return false;
        }
        if (this.sessions.size() >= this.maxSimultaneous) {
            human.sendMessage("All training bot slots are in use.");
            return false;
        }
        return this.matchManager.startBotMatch(human, kit, difficulty);
    }

    public Optional<BotSession> createSession(UUID matchId, Player human, PvpKit kit, BotDifficulty difficulty, Arena arena, Location spawn) {
        if (!this.enabled || this.sessions.size() >= this.maxSimultaneous || !CitizensAPI.hasImplementation()) {
            return Optional.empty();
        }
        String prefix = this.plugin.getConfig().getString("bots.name-prefix", "Training");
        String name = (prefix + " " + difficulty.displayName());
        if (name.length() > 16) {
            name = name.substring(0, 16);
        }
        NPC npc = CitizensAPI.getTemporaryNPCRegistry().createNPC(EntityType.PLAYER, name);
        npc.setProtected(false);
        npc.setUseMinecraftAI(false);
        npc.getOrAddTrait(RotationTrait.class).getGlobalParameters()
            .maxYawPerTick(this.maximumYawPerTick)
            .maxPitchPerTick(this.maximumPitchPerTick)
            .linkedBody(true)
            .headOnly(false)
            .immediate(false);
        npc.getNavigator().getDefaultParameters()
            .speedModifier(configuredSpeed(difficulty))
            .distanceMargin(this.navigationArrivalDistance)
            .stationaryTicks(this.stationaryTicks);
        if (!npc.spawn(spawn)) {
            npc.destroy();
            return Optional.empty();
        }
        if (!(npc.getEntity() instanceof Player bot)) {
            npc.destroy();
            return Optional.empty();
        }
        bot.setHealth(20.0D);
        bot.setFoodLevel(20);
        bot.setSaturation(20.0F);
        kit.apply(bot);
        BotSession session = new BotSession(UUID.randomUUID(), matchId, human.getUniqueId(), kit, difficulty, arena, npc);
        npc.getNavigator().getDefaultParameters().lookAtFunction(ignored -> {
            Location lookTarget = session.lookTarget();
            return lookTarget == null ? bot.getEyeLocation().add(bot.getLocation().getDirection()) : lookTarget;
        });
        this.sessions.put(session.id(), session);
        this.entitySessions.put(bot.getUniqueId(), session);
        return Optional.of(session);
    }

    public Optional<BotSession> session(UUID sessionId) {
        return Optional.ofNullable(this.sessions.get(sessionId));
    }

    public Optional<BotSession> session(Entity entity) {
        return entity == null ? Optional.empty() : Optional.ofNullable(this.entitySessions.get(entity.getUniqueId()));
    }

    public boolean isBot(Entity entity) {
        return session(entity).isPresent();
    }

    public Player player(UUID sessionId) {
        BotSession session = this.sessions.get(sessionId);
        return session == null ? null : session.player();
    }

    public void activate(UUID sessionId) {
        BotSession session = this.sessions.get(sessionId);
        if (session != null) {
            session.active(true);
        }
    }

    public void destroy(UUID sessionId) {
        BotSession session = this.sessions.remove(sessionId);
        if (session == null) {
            return;
        }
        Player player = session.player();
        if (player != null) {
            this.entitySessions.remove(player.getUniqueId());
        }
        this.entitySessions.values().removeIf(candidate -> candidate == session);
        session.active(false);
        session.npc().getNavigator().cancelNavigation();
        session.npc().destroy();
    }

    public void stop(UUID sessionId) {
        BotSession session = this.sessions.get(sessionId);
        if (session == null) {
            return;
        }
        session.active(false);
        session.ending(true);
        session.npc().getNavigator().cancelNavigation();
    }

    public void shutdown() {
        for (UUID sessionId : new ArrayList<>(this.sessions.keySet())) {
            destroy(sessionId);
        }
    }

    @EventHandler
    public void onNpcDeath(NPCDeathEvent event) {
        BotSession session = this.sessions.values().stream()
            .filter(candidate -> candidate.npc().equals(event.getNPC()))
            .findFirst()
            .orElse(null);
        if (session == null) {
            return;
        }
        event.getDrops().clear();
        event.setDroppedExp(0);
        session.ending(true);
        this.matchManager.handleBotDeath(session.id());
    }

    private void tick() {
        for (BotSession session : new ArrayList<>(this.sessions.values())) {
            if (session.ending()) {
                continue;
            }
            try {
                tick(session);
            } catch (RuntimeException exception) {
                if (session.ready("runtime-error")) {
                    this.plugin.getLogger().warning("Training bot action failed for " + session.kit().id() + ": " + exception.getMessage());
                    session.cooldown("runtime-error", 200);
                }
            }
        }
    }

    private void tick(BotSession session) {
        session.tick(this.controllerInterval);
        Player human = this.plugin.getServer().getPlayer(session.humanId());
        Player bot = session.player();
        if (human == null || !human.isOnline() || bot == null || !bot.isValid()) {
            this.matchManager.handleBotUnavailable(session.id());
            return;
        }
        if (!session.active()) {
            rotateTowards(session, human.getEyeLocation());
            return;
        }
        if (session.arena().isOutOfBounds(bot.getLocation())) {
            this.matchManager.handleBotOutOfBounds(session.id());
            return;
        }
        boolean visible = bot.hasLineOfSight(human);
        if (visible) {
            session.lastSeen(human.getLocation());
        }
        if (session.jumpReleaseAt() > 0L && session.ticks() >= session.jumpReleaseAt()) {
            bot.setJumping(false);
            session.jumpReleaseAt(0L);
        }
        if (session.pendingAction() != null) {
            processPendingAction(session, bot, human);
            return;
        }
        refreshAimError(session, false);
        if (visible) {
            session.combatLookTarget(aimLocation(session, human));
        }
        advanceAim(session, bot);
        if (session.ticks() % this.navigationInterval < this.controllerInterval) {
            navigate(session, bot, human, visible);
        }
        bot.setSprinting(session.ticks() >= session.sprintResumeAt() && session.npc().getNavigator().isNavigating());
        if (session.consumableAction() != null) {
            bot.setSprinting(false);
            processConsumableAction(session, bot);
            return;
        }
        if (visible && !session.actionsLocked() && session.ready("decision")) {
            boolean acted = decide(session, bot, human);
            session.cooldown("decision", acted ? reactionTicks(session) : this.failedDecisionRetryTicks);
        }
    }

    private void navigate(BotSession session, Player bot, Player human, boolean visible) {
        if (!visible) {
            if (session.sawRecently(this.lostSightGraceTicks)) {
                return;
            }
            Location lastSeen = session.lastSeen();
            if (lastSeen != null && session.arena().contains(lastSeen)) {
                if (!session.npc().getNavigator().isNavigating()
                    && bot.getLocation().distanceSquared(lastSeen) <= this.navigationArrivalDistance * this.navigationArrivalDistance) {
                    session.clearLastSeen();
                    setNavigationTarget(session, null);
                    return;
                }
                BotMovementPolicy.Mode mode = BotMovementPolicy.Mode.SEARCH;
                if (!BotMovementPolicy.shouldReplaceWaypoint(
                    session.movementMode(),
                    mode,
                    session.ticks(),
                    session.navigationRefreshAt(),
                    session.npc().getNavigator().isNavigating()
                )) {
                    return;
                }
                session.combatLookTarget(lastSeen.clone().add(0.0D, 1.4D, 0.0D));
                commitNavigation(session, mode, safeMovementTarget(session, bot, lastSeen));
            } else {
                setNavigationTarget(session, null);
            }
            return;
        }
        double distance = bot.getLocation().distance(human.getLocation());
        double desired = desiredRange(session.kit().id());
        BotMovementPolicy.Mode mode = BotMovementPolicy.selectMode(
            session.movementMode(),
            distance,
            desired,
            session.retreating(),
            session.kit().id().equals("bow_crossbow"),
            this.bowKiteDistance
        );
        if (!BotMovementPolicy.shouldReplaceWaypoint(
            session.movementMode(),
            mode,
            session.ticks(),
            session.navigationRefreshAt(),
            session.npc().getNavigator().isNavigating()
        )) {
            return;
        }
        updateStrafeDirection(session);
        Vector outward = horizontalDirection(human.getLocation(), bot.getLocation());
        Vector tangent = new Vector(-outward.getZ(), 0.0D, outward.getX()).multiply(session.strafeDirection());
        double variation = ThreadLocalRandom.current().nextDouble(0.85D, 1.16D);
        Location target = switch (mode) {
            case CHASE -> {
                double closingRadius = Math.max(1.4D, desired - 0.55D);
                yield human.getLocation()
                    .add(outward.clone().multiply(closingRadius))
                    .add(tangent.clone().multiply(Math.min(2.2D, distance * 0.14D) * variation));
            }
            case RETREAT -> bot.getLocation()
                .add(outward.clone().multiply(this.kiteStep * variation))
                .add(tangent.clone().multiply(this.orbitStep * 0.5D));
            case ORBIT -> bot.getLocation()
                .add(tangent.clone().multiply(this.orbitStep * variation))
                .add(outward.clone().multiply(BotMovementPolicy.radialCorrection(distance, desired)));
            case SEARCH -> throw new IllegalStateException("Visible movement cannot use search mode");
        };
        Location safe = safeMovementTarget(session, bot, target);
        if (safe == null) {
            session.switchStrafe(-session.strafeDirection(), this.strafeMinTicks);
            safe = safeMovementTarget(session, bot, bot.getLocation().add(tangent.clone().multiply(-this.orbitStep)));
        }
        commitNavigation(session, mode, safe);
    }

    private boolean decide(BotSession session, Player bot, Player human) {
        double distance = bot.getLocation().distance(human.getLocation());
        if (useEmergencyRecovery(session, bot, human, distance)) {
            return true;
        }
        return switch (session.kit().id()) {
            case "axe_shield" -> axeShield(session, bot, human, distance);
            case "sword_pot" -> swordPot(session, bot, human, distance);
            case "uhc" -> uhc(session, bot, human, distance);
            case "mace" -> mace(session, bot, human, distance);
            case "bow_crossbow" -> bowCrossbow(session, bot, human, distance);
            case "crystal" -> crystal(session, bot, human, distance);
            case "smp_op" -> smpOp(session, bot, human, distance);
            default -> melee(session, bot, human, Material.NETHERITE_SWORD, distance, 3.1D, 12);
        };
    }

    private boolean axeShield(BotSession session, Player bot, Player human, double distance) {
        ensureOffhand(session, Material.SHIELD);
        if (waitForShieldRecovery(session, bot)) {
            return true;
        }
        if (distance > 2.4D && raiseShield(session, bot, distance)) {
            return true;
        }
        if (distance > 8.0D && shootArrow(session, bot, human, (session.ticks() / 40L) % 2L == 0L, 24)) {
            return true;
        }
        Material weapon = human.isBlocking() ? Material.DIAMOND_AXE : Material.DIAMOND_SWORD;
        return melee(session, bot, human, weapon, distance, 3.35D, weapon == Material.DIAMOND_AXE ? 20 : 12);
    }

    private boolean swordPot(BotSession session, Player bot, Player human, double distance) {
        if (maintainSpeed(session, bot)) {
            return true;
        }
        if (maintainStrength(session, bot)) {
            return true;
        }
        return melee(session, bot, human, Material.NETHERITE_SWORD, distance, 3.25D, 12);
    }

    private boolean uhc(BotSession session, Player bot, Player human, double distance) {
        ensureOffhand(session, Material.SHIELD);
        if (bot.getFireTicks() > 0 && placeBucket(session, bot.getLocation(), Material.WATER, Material.WATER_BUCKET)) {
            return true;
        }
        if (distance < 4.0D && placeAt(session, human.getLocation(), Material.COBWEB, Material.COBWEB)) {
            return true;
        }
        if (distance < 6.0D && placeBucketBeside(session, human, Material.LAVA, Material.LAVA_BUCKET)) {
            return true;
        }
        boolean useCrossbow = (session.ticks() / 40L) % 2L == 0L;
        if (distance > 7.0D && shootArrow(session, bot, human, useCrossbow, 22)) {
            return true;
        }
        if (distance > 4.5D && placeBeside(session, bot, Material.OAK_LOG, Material.OAK_LOG)) {
            return true;
        }
        Material weapon = human.isBlocking() ? Material.DIAMOND_AXE : Material.DIAMOND_SWORD;
        return melee(session, bot, human, weapon, distance, 3.25D, weapon == Material.DIAMOND_AXE ? 20 : 12);
    }

    private boolean mace(BotSession session, Player bot, Player human, double distance) {
        if (bot.getHealth() <= 8.0D) {
            equipTotem(session);
        } else {
            ensureOffhand(session, Material.SHIELD);
        }
        if (bot.getFallDistance() > 1.5F && melee(session, bot, human, Material.MACE, distance, 3.6D, 30)) {
            return true;
        }
        if (distance < 7.0D && session.ready("wind") && session.has(Material.WIND_CHARGE)) {
            return beginPending(session, new BotSession.PendingAction(
                BotSession.PendingActionType.USE_WIND_CHARGE,
                bot.getLocation().subtract(0.0D, 1.0D, 0.0D),
                null,
                Material.WIND_CHARGE,
                null,
                null,
                placementWindup(session)
            ));
        }
        if (distance > 14.0D && pearl(session, bot, human)) {
            return true;
        }
        return melee(session, bot, human, Material.NETHERITE_AXE, distance, 3.25D, 20);
    }

    private boolean bowCrossbow(BotSession session, Player bot, Player human, double distance) {
        ensureOffhand(session, Material.SHIELD);
        if (distance < 5.0D && raiseShield(session, bot, distance)) {
            return true;
        }
        boolean useCrossbow = session.has(Material.TIPPED_ARROW) || (session.ticks() / 40L) % 2L == 0L;
        if (distance > 4.0D && shootArrow(session, bot, human, useCrossbow, 18)) {
            return true;
        }
        return melee(session, bot, human, Material.NETHERITE_SWORD, distance, 3.25D, 12);
    }

    private boolean crystal(BotSession session, Player bot, Player human, double distance) {
        if (maintainSpeed(session, bot) || maintainStrength(session, bot)) {
            return true;
        }
        equipTotem(session);
        Block anchor = nearestSafeAnchor(session, bot, human);
        if (anchor != null && queueAnchorDetonation(session, anchor)) {
            return true;
        }
        EnderCrystal crystal = nearestSafeCrystal(session, bot, human);
        if (crystal != null && queueCrystalDetonation(session, crystal)) {
            return true;
        }
        if (distance < 7.0D) {
            boolean anchorTurn = (session.ticks() / 40L) % 2L == 1L;
            if (anchorTurn && placeAnchor(session, bot, human)) {
                return true;
            }
            if (placeCrystal(session, bot, human) || placeAnchor(session, bot, human)) {
                return true;
            }
        }
        if (distance > 15.0D && pearl(session, bot, human)) {
            return true;
        }
        return melee(session, bot, human, Material.NETHERITE_SWORD, distance, 3.2D, 11);
    }

    private boolean smpOp(BotSession session, Player bot, Player human, double distance) {
        if (maintainSpeed(session, bot)) {
            return true;
        }
        if (maintainStrength(session, bot) || maintainFireResistance(session, bot)) {
            return true;
        }
        if (bot.getHealth() <= 8.0D) {
            equipTotem(session);
        } else {
            ensureOffhand(session, Material.SHIELD);
            if (waitForShieldRecovery(session, bot)) {
                return true;
            }
            if (raiseShield(session, bot, distance)) {
                return true;
            }
        }
        if (distance > 9.0D && shootArrow(session, bot, human, session.has(Material.TIPPED_ARROW), 22)) {
            return true;
        }
        if (distance > 14.0D && pearl(session, bot, human)) {
            return true;
        }
        Material weapon = human.getInventory().getItemInOffHand().getType() == Material.SHIELD ? Material.NETHERITE_AXE : Material.NETHERITE_SWORD;
        return melee(session, bot, human, weapon, distance, 3.2D, weapon == Material.NETHERITE_AXE ? 20 : 11);
    }

    private boolean useEmergencyRecovery(BotSession session, Player bot, Player human, double distance) {
        if (bot.getHealth() > 11.0D || !session.ready("heal")) {
            return false;
        }
        ItemStack healingPotion = session.takePotion(Material.SPLASH_POTION, PotionEffectType.INSTANT_HEALTH);
        if (healingPotion != null) {
            session.cooldown("heal", 45);
            session.retreatFor(this.healRetreatTicks);
            session.lockActions(10L);
            ThrownPotion thrown = bot.launchProjectile(ThrownPotion.class, new Vector(0.0D, -0.8D, 0.0D));
            thrown.setItem(healingPotion);
            this.matchManager.trackBotEntity(session.id(), thrown);
            return true;
        }
        if (session.has(Material.GOLDEN_APPLE) && session.hold(Material.GOLDEN_APPLE)
            && session.beginConsumable(new BotSession.ConsumableAction(
                BotSession.ConsumableActionType.GOLDEN_APPLE,
                session.ticks() + this.gappleUseTicks,
                session.count(Material.GOLDEN_APPLE)
            ))) {
            bot.startUsingItem(EquipmentSlot.HAND);
            session.cooldown("heal", 70);
            session.retreatFor(Math.max(this.healRetreatTicks + 12L, this.gappleUseTicks));
            return true;
        }
        return distance > 12.0D && pearl(session, bot, human);
    }

    private boolean melee(BotSession session, Player bot, Player human, Material weapon, double distance, double range, int cooldown) {
        if (distance > range || !session.ready("melee") || !bot.hasLineOfSight(human) || !session.hold(weapon)) {
            return false;
        }
        if (!facingTarget(session, bot, human.getEyeLocation(), 38.0D)) {
            return false;
        }
        if (distance > 2.5D && distance < range && bot.isOnGround() && session.ready("crit-jump")
            && ThreadLocalRandom.current().nextDouble() < critChance(session.difficulty())) {
            bot.setJumping(true);
            session.jumpReleaseAt(session.ticks() + 2L);
            session.cooldown("crit-jump", 32 + reactionTicks(session));
            return true;
        }
        bot.setSprinting(true);
        bot.attack(human);
        bot.setSprinting(false);
        session.sprintResumeAt(session.ticks() + this.sprintResetTicks);
        session.cooldown("melee", cooldown);
        return true;
    }

    private boolean shootArrow(BotSession session, Player bot, Player human, boolean crossbow, int cooldown) {
        if (!session.ready("ranged") || !bot.hasLineOfSight(human)) {
            return false;
        }
        Location aim = aimLocation(session, human);
        if (!facingTarget(session, bot, aim, this.shotLookTolerance)) {
            return false;
        }
        Material ammunition = crossbow && session.has(Material.TIPPED_ARROW) ? Material.TIPPED_ARROW : Material.ARROW;
        if (!session.consume(ammunition)) {
            return false;
        }
        Material weapon = crossbow && session.has(Material.CROSSBOW) ? Material.CROSSBOW : Material.BOW;
        session.hold(weapon);
        Vector velocity = direction(bot.getEyeLocation(), aim).multiply(weapon == Material.CROSSBOW ? 3.4D : 3.0D);
        Arrow arrow = bot.launchProjectile(Arrow.class, velocity);
        arrow.setCritical(true);
        if (weapon == Material.CROSSBOW) {
            arrow.setDamage(3.0D);
            if (session.kit().id().equals("bow_crossbow")) {
                arrow.setPierceLevel(4);
            }
        } else {
            arrow.setDamage(session.kit().id().equals("bow_crossbow") ? 5.0D : 4.0D);
            if (session.kit().id().equals("bow_crossbow")) {
                // Ranged practice uses cover and spacing rather than artificial bot-only Punch.
            }
        }
        if (ammunition == Material.TIPPED_ARROW) {
            arrow.addCustomEffect(new PotionEffect(PotionEffectType.SLOWNESS, 120, 0), true);
            arrow.setColor(Color.GRAY);
        }
        this.matchManager.trackBotEntity(session.id(), arrow);
        session.cooldown("ranged", cooldown + reactionTicks(session));
        refreshAimError(session, true);
        return true;
    }

    private boolean pearl(BotSession session, Player bot, Player human) {
        if (!session.ready("pearl") || !bot.hasLineOfSight(human)
            || !facingTarget(session, bot, human.getEyeLocation(), this.shotLookTolerance)
            || !session.consume(Material.ENDER_PEARL)) {
            return false;
        }
        session.hold(Material.ENDER_PEARL);
        EnderPearl pearl = bot.launchProjectile(EnderPearl.class, direction(bot.getEyeLocation(), human.getEyeLocation()).multiply(1.7D));
        this.matchManager.trackBotEntity(session.id(), pearl);
        session.cooldown("pearl", 100 + reactionTicks(session));
        return true;
    }

    private boolean maintainSpeed(BotSession session, Player bot) {
        return maintainPotionEffect(session, bot, PotionEffectType.SPEED, "speed", 1800);
    }

    private boolean maintainStrength(BotSession session, Player bot) {
        return maintainPotionEffect(session, bot, PotionEffectType.STRENGTH, "strength", 1800);
    }

    private boolean maintainFireResistance(BotSession session, Player bot) {
        return maintainPotionEffect(session, bot, PotionEffectType.FIRE_RESISTANCE, "fire-resistance", 3600);
    }

    private boolean maintainPotionEffect(BotSession session, Player bot, PotionEffectType type, String cooldown, int duration) {
        if (bot.hasPotionEffect(type) || !session.ready(cooldown) || !session.hasPotion(Material.POTION, type)) {
            return false;
        }
        session.holdPotion(Material.POTION, type);
        session.cooldown(cooldown, Math.max(100, duration - 100));
        session.lockActions(32L);
        session.retreatFor(32L);
        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> {
            Player current = session.player();
            if (session.active() && current != null && session.takePotion(Material.POTION, type) != null) {
                current.addPotionEffect(new PotionEffect(type, duration, type == PotionEffectType.FIRE_RESISTANCE ? 0 : 1));
            }
        }, 32L);
        return true;
    }

    private boolean placeAt(BotSession session, Location location, Material placed, Material consumed) {
        Block block = location.getBlock();
        if (!session.ready("place") || !session.has(consumed) || !legalBlockPlacement(session, block.getLocation(), placed)) {
            return false;
        }
        return beginPending(session, new BotSession.PendingAction(
            BotSession.PendingActionType.PLACE_BLOCK,
            block.getLocation().add(0.5D, 0.5D, 0.5D),
            placed,
            consumed,
            null,
            null,
            placementWindup(session)
        ));
    }

    private boolean placeBeside(BotSession session, Player target, Material placed, Material consumed) {
        if (!session.ready("place")) {
            return false;
        }
        Location base = target.getLocation().getBlock().getLocation();
        int[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] offset : offsets) {
            Location candidate = base.clone().add(offset[0], 0.0D, offset[1]);
            if (session.arena().contains(candidate) && candidate.getBlock().isEmpty() && !candidate.clone().subtract(0.0D, 1.0D, 0.0D).getBlock().isEmpty()) {
                if (placeAt(session, candidate, placed, consumed)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean placeBucket(BotSession session, Location location, Material placed, Material bucket) {
        Block block = location.getBlock();
        if (!session.ready("place") || !session.has(bucket) || !legalBlockPlacement(session, block.getLocation(), placed)) {
            return false;
        }
        return beginPending(session, new BotSession.PendingAction(
            BotSession.PendingActionType.PLACE_FLUID,
            block.getLocation().add(0.5D, 0.5D, 0.5D),
            placed,
            bucket,
            Material.BUCKET,
            null,
            placementWindup(session)
        ));
    }

    private boolean placeBucketBeside(BotSession session, Player target, Material placed, Material bucket) {
        if (!session.ready("place")) {
            return false;
        }
        Location base = target.getLocation().getBlock().getLocation();
        int[][] offsets = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] offset : offsets) {
            Location candidate = base.clone().add(offset[0], 0.0D, offset[1]);
            if (session.arena().contains(candidate) && candidate.getBlock().isEmpty()
                && !candidate.clone().subtract(0.0D, 1.0D, 0.0D).getBlock().isEmpty()) {
                if (placeBucket(session, candidate, placed, bucket)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean placeCrystal(BotSession session, Player bot, Player human) {
        if (!session.ready("crystal-place") || !session.has(Material.OBSIDIAN) || !session.has(Material.END_CRYSTAL)) {
            return false;
        }
        Location base = human.getLocation().getBlock().getLocation();
        Vector away = horizontalDirection(human.getLocation(), bot.getLocation());
        int offsetX = Math.abs(away.getX()) >= Math.abs(away.getZ()) ? (away.getX() < 0.0D ? -1 : 1) : 0;
        int offsetZ = offsetX == 0 ? (away.getZ() < 0.0D ? -1 : 1) : 0;
        Location obsidianAt = base.clone().add(offsetX, 0.0D, offsetZ);
        if (!legalCrystalPlacement(session, bot, human, obsidianAt)) {
            return false;
        }
        return beginPending(session, new BotSession.PendingAction(
            BotSession.PendingActionType.PLACE_CRYSTAL,
            obsidianAt.clone().add(0.5D, 0.5D, 0.5D),
            Material.OBSIDIAN,
            Material.END_CRYSTAL,
            null,
            null,
            placementWindup(session)
        ));
    }

    private boolean placeAnchor(BotSession session, Player bot, Player human) {
        if (!session.ready("anchor-place") || !session.has(Material.RESPAWN_ANCHOR) || !session.has(Material.GLOWSTONE)) {
            return false;
        }
        Location base = human.getLocation().getBlock().getLocation();
        Vector away = horizontalDirection(human.getLocation(), bot.getLocation());
        int offsetX = Math.abs(away.getX()) >= Math.abs(away.getZ()) ? (away.getX() < 0.0D ? -1 : 1) : 0;
        int offsetZ = offsetX == 0 ? (away.getZ() < 0.0D ? -1 : 1) : 0;
        Location anchorAt = base.clone().add(offsetX, 0.0D, offsetZ);
        if (!legalExplosivePlacement(session, bot, human, anchorAt)) {
            return false;
        }
        return beginPending(session, new BotSession.PendingAction(
            BotSession.PendingActionType.PLACE_ANCHOR,
            anchorAt.clone().add(0.5D, 0.5D, 0.5D),
            Material.RESPAWN_ANCHOR,
            Material.RESPAWN_ANCHOR,
            null,
            null,
            placementWindup(session)
        ));
    }

    private boolean queueCrystalDetonation(BotSession session, EnderCrystal crystal) {
        if (!session.ready("crystal-hit")) {
            return false;
        }
        Location target = crystal.getBoundingBox().getCenter().toLocation(crystal.getWorld());
        return beginPending(session, new BotSession.PendingAction(
            BotSession.PendingActionType.DETONATE_CRYSTAL,
            target,
            null,
            null,
            null,
            crystal.getUniqueId(),
            new BotActionWindup(session.ticks(), this.detonationWindup, this.maximumLookTicks)
        ));
    }

    private boolean queueAnchorDetonation(BotSession session, Block anchor) {
        if (!session.ready("anchor-hit") || !session.has(Material.GLOWSTONE)) {
            return false;
        }
        return beginPending(session, new BotSession.PendingAction(
            BotSession.PendingActionType.DETONATE_ANCHOR,
            anchor.getLocation().add(0.5D, 0.5D, 0.5D),
            null,
            Material.GLOWSTONE,
            null,
            null,
            new BotActionWindup(session.ticks(), this.detonationWindup, this.maximumLookTicks)
        ));
    }

    private boolean beginPending(BotSession session, BotSession.PendingAction action) {
        if (!session.beginPending(action)) {
            return false;
        }
        session.npc().getNavigator().cancelNavigation();
        session.navigationTarget(null);
        Player bot = session.player();
        if (bot != null) {
            bot.setSprinting(false);
            Material held = switch (action.type()) {
                case PLACE_CRYSTAL -> Material.OBSIDIAN;
                case PLACE_ANCHOR -> Material.RESPAWN_ANCHOR;
                default -> action.consumed();
            };
            if (held != null) {
                session.hold(held);
            }
        }
        return true;
    }

    private void processPendingAction(BotSession session, Player bot, Player human) {
        BotSession.PendingAction action = session.pendingAction();
        if (action == null) {
            return;
        }
        Location target = action.target();
        rotateTowards(session, target);
        BotTuningMath.Angles angles = lookAngles(bot.getEyeLocation(), target);
        boolean aligned = BotTuningMath.angularError(bot.getYaw(), bot.getPitch(), angles) <= this.placementLookTolerance;
        BotActionWindup.Status status = action.windup().status(session.ticks(), aligned);
        if (status == BotActionWindup.Status.WAITING) {
            return;
        }
        if (status == BotActionWindup.Status.READY) {
            executePendingAction(session, bot, human, action);
        } else if (status == BotActionWindup.Status.EXPIRED) {
            switch (action.type()) {
                case PLACE_BLOCK, PLACE_FLUID -> session.cooldown("place", 8);
                case PLACE_CRYSTAL -> session.cooldown("crystal-place", 8);
                case DETONATE_CRYSTAL -> session.cooldown("crystal-hit", 8);
                case PLACE_ANCHOR -> session.cooldown("anchor-place", 8);
                case DETONATE_ANCHOR -> session.cooldown("anchor-hit", 8);
                case USE_WIND_CHARGE -> session.cooldown("wind", 8);
            }
        }
        session.clearPending();
    }

    private void executePendingAction(BotSession session, Player bot, Player human, BotSession.PendingAction action) {
        Block block = action.target().getBlock();
        switch (action.type()) {
            case PLACE_BLOCK -> {
                if (legalBlockPlacement(session, block.getLocation(), action.placed()) && session.consume(action.consumed())) {
                    block.setType(action.placed(), false);
                    this.matchManager.trackBotBlock(session.id(), block.getLocation());
                    session.cooldown("place", 18 + reactionTicks(session));
                } else {
                    session.cooldown("place", 5);
                }
            }
            case PLACE_FLUID -> {
                if (legalBlockPlacement(session, block.getLocation(), action.placed())
                    && session.consumeReplacing(action.consumed(), action.replacement())) {
                    block.setType(action.placed(), false);
                    this.matchManager.trackBotBlock(session.id(), block.getLocation());
                    if (action.placed() == Material.WATER) {
                        bot.setFireTicks(0);
                    }
                    session.cooldown("place", 18 + reactionTicks(session));
                } else {
                    session.cooldown("place", 5);
                }
            }
            case PLACE_CRYSTAL -> executeCrystalPlacement(session, bot, human, block.getLocation());
            case DETONATE_CRYSTAL -> executeCrystalDetonation(session, bot, human, action.entityId());
            case PLACE_ANCHOR -> executeAnchorPlacement(session, bot, human, block.getLocation());
            case DETONATE_ANCHOR -> executeAnchorDetonation(session, bot, human, block);
            case USE_WIND_CHARGE -> executeWindCharge(session, bot);
        }
    }

    private void executeWindCharge(BotSession session, Player bot) {
        if (!session.consume(Material.WIND_CHARGE)) {
            session.cooldown("wind", 8);
            return;
        }
        WindCharge windCharge = bot.launchProjectile(WindCharge.class, new Vector(0.0D, -1.0D, 0.0D));
        this.matchManager.trackBotEntity(session.id(), windCharge);
        session.cooldown("wind", 10 + reactionTicks(session));
    }

    private void executeCrystalPlacement(BotSession session, Player bot, Player human, Location obsidianAt) {
        if (!legalCrystalPlacement(session, bot, human, obsidianAt)
            || !session.has(Material.OBSIDIAN)
            || !session.has(Material.END_CRYSTAL)) {
            session.cooldown("crystal-place", 5);
            return;
        }
        if (!session.consume(Material.OBSIDIAN) || !session.consume(Material.END_CRYSTAL)) {
            session.cooldown("crystal-place", 5);
            return;
        }
        obsidianAt.getBlock().setType(Material.OBSIDIAN, false);
        this.matchManager.trackBotBlock(session.id(), obsidianAt);
        Location crystalAt = obsidianAt.clone().add(0.5D, 1.0D, 0.5D);
        EnderCrystal crystal = obsidianAt.getWorld().spawn(crystalAt, EnderCrystal.class);
        crystal.setShowingBottom(false);
        this.matchManager.trackBotEntity(session.id(), crystal);
        session.cooldown("crystal-place", 14 + reactionTicks(session));
    }

    private void executeCrystalDetonation(BotSession session, Player bot, Player human, UUID entityId) {
        Entity entity = this.plugin.getServer().getEntity(entityId);
        if (!(entity instanceof EnderCrystal crystal)
            || !crystal.isValid()
            || !safeCrystal(session, bot, human, crystal)
            || !bot.hasLineOfSight(crystal)) {
            session.cooldown("crystal-hit", 4);
            return;
        }
        session.hold(Material.NETHERITE_SWORD);
        bot.attack(crystal);
        session.cooldown("crystal-hit", 8);
    }

    private void executeAnchorPlacement(BotSession session, Player bot, Player human, Location anchorAt) {
        if (!legalExplosivePlacement(session, bot, human, anchorAt) || !session.consume(Material.RESPAWN_ANCHOR)) {
            session.cooldown("anchor-place", 5);
            return;
        }
        anchorAt.getBlock().setType(Material.RESPAWN_ANCHOR, false);
        this.matchManager.trackBotBlock(session.id(), anchorAt);
        session.cooldown("anchor-place", 18 + reactionTicks(session));
    }

    private void executeAnchorDetonation(BotSession session, Player bot, Player human, Block block) {
        Location center = block.getLocation().add(0.5D, 0.5D, 0.5D);
        if (block.getType() != Material.RESPAWN_ANCHOR
            || center.distanceSquared(bot.getLocation()) < this.crystalSafeDistance * this.crystalSafeDistance
            || center.distanceSquared(human.getLocation()) > 12.25D
            || !session.consume(Material.GLOWSTONE)) {
            session.cooldown("anchor-hit", 5);
            return;
        }
        RespawnAnchor data = (RespawnAnchor) block.getBlockData();
        data.setCharges(1);
        block.setBlockData(data, false);
        bot.swingMainHand();
        block.setType(Material.AIR, false);
        block.getWorld().createExplosion(center, 5.0F, false, false, bot);
        session.cooldown("anchor-hit", 10 + reactionTicks(session));
    }

    private Block nearestSafeAnchor(BotSession session, Player bot, Player human) {
        Location origin = human.getLocation().getBlock().getLocation();
        Block nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (int x = -4; x <= 4; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -4; z <= 4; z++) {
                    Block candidate = origin.clone().add(x, y, z).getBlock();
                    Location center = candidate.getLocation().add(0.5D, 0.5D, 0.5D);
                    double humanDistance = center.distanceSquared(human.getLocation());
                    if (candidate.getType() == Material.RESPAWN_ANCHOR
                        && session.arena().contains(center)
                        && center.distanceSquared(bot.getLocation()) >= this.crystalSafeDistance * this.crystalSafeDistance
                        && humanDistance <= 12.25D
                        && humanDistance < nearestDistance) {
                        nearest = candidate;
                        nearestDistance = humanDistance;
                    }
                }
            }
        }
        return nearest;
    }

    private boolean legalBlockPlacement(BotSession session, Location blockLocation, Material placed) {
        Player bot = session.player();
        if (bot == null || !session.arena().contains(blockLocation) || !blockLocation.getBlock().isEmpty()) {
            return false;
        }
        Location center = blockLocation.clone().add(0.5D, 0.5D, 0.5D);
        Location eye = bot.getEyeLocation();
        double distance = eye.distance(center);
        if (distance > this.placementReach
            || blockLocation.clone().subtract(0.0D, 1.0D, 0.0D).getBlock().isEmpty()
            || blockLocation.getWorld().rayTraceBlocks(eye, direction(eye, center), distance, FluidCollisionMode.NEVER, true) != null) {
            return false;
        }
        if (!placed.isSolid()) {
            return true;
        }
        return blockLocation.getWorld().getNearbyEntities(BoundingBox.of(center, 0.49D, 0.49D, 0.49D)).stream()
            .noneMatch(Entity::isValid);
    }

    private boolean legalCrystalPlacement(BotSession session, Player bot, Player human, Location obsidianAt) {
        Location crystalAt = obsidianAt.clone().add(0.5D, 1.0D, 0.5D);
        return legalBlockPlacement(session, obsidianAt, Material.OBSIDIAN)
            && obsidianAt.clone().add(0.0D, 1.0D, 0.0D).getBlock().isEmpty()
            && obsidianAt.clone().add(0.0D, 2.0D, 0.0D).getBlock().isEmpty()
            && crystalAt.distanceSquared(bot.getLocation()) >= this.crystalSafeDistance * this.crystalSafeDistance
            && crystalAt.distanceSquared(human.getLocation()) <= 10.0D
            && obsidianAt.getWorld().getNearbyEntities(BoundingBox.of(crystalAt, 0.9D, 1.8D, 0.9D)).isEmpty();
    }

    private boolean legalExplosivePlacement(BotSession session, Player bot, Player human, Location location) {
        Location center = location.clone().add(0.5D, 0.5D, 0.5D);
        return legalBlockPlacement(session, location, Material.RESPAWN_ANCHOR)
            && center.distanceSquared(bot.getLocation()) >= this.crystalSafeDistance * this.crystalSafeDistance
            && center.distanceSquared(human.getLocation()) <= 12.25D;
    }

    private BotActionWindup placementWindup(BotSession session) {
        int randomTicks = ThreadLocalRandom.current().nextInt(this.windupMin, this.windupMax + 1);
        int difficultyDelay = switch (session.difficulty()) {
            case EASY -> 2;
            case NORMAL -> 1;
            case HARD -> 0;
        };
        return new BotActionWindup(session.ticks(), randomTicks + difficultyDelay, this.maximumLookTicks);
    }

    private EnderCrystal nearestSafeCrystal(BotSession session, Player bot, Player human) {
        for (Entity entity : human.getNearbyEntities(6.0D, 6.0D, 6.0D)) {
            if (entity instanceof EnderCrystal crystal && safeCrystal(session, bot, human, crystal) && bot.hasLineOfSight(crystal)) {
                return crystal;
            }
        }
        return null;
    }

    private boolean safeCrystal(BotSession session, Player bot, Player human, EnderCrystal crystal) {
        return session.arena().contains(crystal.getLocation())
            && crystal.getLocation().distanceSquared(human.getLocation()) <= 36.0D
            && crystal.getLocation().distanceSquared(bot.getLocation()) >= this.crystalSafeDistance * this.crystalSafeDistance
            && crystal.getLocation().distanceSquared(bot.getLocation()) <= this.placementReach * this.placementReach;
    }

    private static void ensureOffhand(BotSession session, Material material) {
        Player bot = session.player();
        if (bot == null || bot.getInventory().getItemInOffHand().getType() == material) {
            return;
        }
        moveToOffhand(bot, material);
    }

    private boolean raiseShield(BotSession session, Player bot, double distance) {
        if (distance > 4.0D || bot.getInventory().getItemInOffHand().getType() != Material.SHIELD || !session.ready("shield")) {
            return false;
        }
        bot.startUsingItem(EquipmentSlot.OFF_HAND);
        session.cooldown("shield", 45 + reactionTicks(session));
        session.lockActions(14L);
        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> {
            Player current = session.player();
            if (current != null && current.hasActiveItem()) {
                current.clearActiveItem();
            }
        }, 14L);
        return true;
    }

    private boolean waitForShieldRecovery(BotSession session, Player bot) {
        int remaining = bot.getCooldown(Material.SHIELD);
        if (remaining <= 0) {
            return false;
        }
        if (bot.hasActiveItem()) {
            bot.clearActiveItem();
        }
        session.retreatFor(remaining + 4L);
        session.cooldown("shield", remaining);
        return true;
    }

    private void processConsumableAction(BotSession session, Player bot) {
        BotSession.ConsumableAction action = session.consumableAction();
        if (action == null) {
            return;
        }
        if (session.ticks() < action.completeAt()) {
            if (!bot.hasActiveItem() && session.hold(Material.GOLDEN_APPLE)) {
                bot.startUsingItem(EquipmentSlot.HAND);
            }
            return;
        }
        int currentAmount = session.count(Material.GOLDEN_APPLE);
        if (bot.hasActiveItem()) {
            bot.clearActiveItem();
        }
        boolean vanillaConsumed = currentAmount < action.startingAmount();
        if (!vanillaConsumed && action.type() == BotSession.ConsumableActionType.GOLDEN_APPLE
            && session.consume(Material.GOLDEN_APPLE)) {
            bot.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1));
            bot.setAbsorptionAmount(Math.max(bot.getAbsorptionAmount(), 4.0D));
            bot.setFoodLevel(Math.min(20, bot.getFoodLevel() + 4));
            bot.setSaturation(Math.min(20.0F, bot.getSaturation() + 9.6F));
            bot.getWorld().playSound(bot.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.8F, 1.0F);
        }
        session.clearConsumable();
    }

    private static void equipTotem(BotSession session) {
        Player bot = session.player();
        if (bot == null || bot.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING) {
            return;
        }
        moveToOffhand(bot, Material.TOTEM_OF_UNDYING);
    }

    private static void moveToOffhand(Player bot, Material material) {
        for (int slot = 0; slot < bot.getInventory().getStorageContents().length; slot++) {
            ItemStack item = bot.getInventory().getItem(slot);
            if (item == null || item.getType() != material) {
                continue;
            }
            ItemStack previous = bot.getInventory().getItemInOffHand();
            ItemStack one = item.clone();
            one.setAmount(1);
            item.setAmount(item.getAmount() - 1);
            bot.getInventory().setItem(slot, item.getAmount() == 0 ? null : item);
            bot.getInventory().setItemInOffHand(one);
            if (!previous.getType().isAir()) {
                bot.getInventory().addItem(previous);
            }
            return;
        }
    }

    private Location aimLocation(BotSession session, Player human) {
        Player bot = session.player();
        if (bot == null) {
            return human.getEyeLocation();
        }
        Location source = bot.getEyeLocation();
        Location target = human.getEyeLocation().add(human.getVelocity().multiply(0.35D));
        BotTuningMath.Angles exact = lookAngles(source, target);
        double yaw = Math.toRadians(exact.yaw() + session.aimYawError());
        double pitch = Math.toRadians(exact.pitch() + session.aimPitchError());
        double distance = Math.max(1.0D, source.distance(target));
        Vector direction = new Vector(
            -Math.sin(yaw) * Math.cos(pitch),
            -Math.sin(pitch),
            Math.cos(yaw) * Math.cos(pitch)
        );
        return source.add(direction.multiply(distance));
    }

    private void refreshAimError(BotSession session, boolean force) {
        if (!force && !session.aimErrorExpired()) {
            return;
        }
        double error = configuredAimError(session.difficulty());
        double yaw = ThreadLocalRandom.current().nextDouble(-error, error);
        double pitch = ThreadLocalRandom.current().nextDouble(-error * 0.65D, error * 0.65D);
        int minimumHold = Math.max(2, this.aimErrorHoldTicks / 2);
        int hold = ThreadLocalRandom.current().nextInt(minimumHold, this.aimErrorHoldTicks + 1);
        session.aimError(yaw, pitch, hold);
    }

    private void rotateTowards(BotSession session, Location target) {
        Player bot = session.player();
        if (bot == null || target.getWorld() == null || !target.getWorld().equals(bot.getWorld())) {
            return;
        }
        session.lockLookTarget(target, this.controllerInterval + 1L);
        advanceAim(session, bot);
        if (session.npc().getNavigator().isNavigating()) {
            return;
        }
        RotationTrait.RotationSession rotation = session.npc().getOrAddTrait(RotationTrait.class).getPhysicalSession();
        if (rotation != null) {
            rotation.rotateToFace(target);
        }
    }

    private boolean facingTarget(BotSession session, Player bot, Location target, double tolerance) {
        session.lockLookTarget(target, reactionTicks(session) + 2L);
        advanceAim(session, bot);
        return BotTuningMath.angularError(session.aimYaw(), session.aimPitch(), lookAngles(bot.getEyeLocation(), target)) <= tolerance;
    }

    private void advanceAim(BotSession session, Player bot) {
        Location target = session.lookTarget();
        if (target == null || target.getWorld() == null || !target.getWorld().equals(bot.getWorld())) {
            return;
        }
        if (!session.aimInitialized()) {
            session.aim(bot.getYaw(), bot.getPitch());
        }
        if (!session.claimAimStep()) {
            return;
        }
        BotTuningMath.Angles desired = lookAngles(bot.getEyeLocation(), target);
        session.aim(
            BotTuningMath.stepAngle(session.aimYaw(), desired.yaw(), this.maximumYawPerTick * this.controllerInterval),
            BotTuningMath.stepLinear(session.aimPitch(), desired.pitch(), this.maximumPitchPerTick * this.controllerInterval)
        );
    }

    private void updateStrafeDirection(BotSession session) {
        if (!session.shouldSwitchStrafe()) {
            return;
        }
        int direction = session.strafeDirection() == 0
            ? (ThreadLocalRandom.current().nextBoolean() ? 1 : -1)
            : -session.strafeDirection();
        int hold = ThreadLocalRandom.current().nextInt(this.strafeMinTicks, this.strafeMaxTicks + 1);
        session.switchStrafe(direction, hold);
    }

    private void setNavigationTarget(BotSession session, Location target) {
        if (target == null) {
            if (session.npc().getNavigator().isNavigating()) {
                session.npc().getNavigator().cancelNavigation();
            }
            session.clearNavigation();
            return;
        }
        Location current = session.navigationTarget();
        if (current != null
            && session.npc().getNavigator().isNavigating()
            && BotTuningMath.effectivelySame(
                current.getX(), current.getY(), current.getZ(),
                target.getX(), target.getY(), target.getZ(),
                this.navigationTargetTolerance
            )) {
            return;
        }
        session.npc().getNavigator().setTarget(target);
        session.navigationTarget(target);
    }

    private void commitNavigation(BotSession session, BotMovementPolicy.Mode mode, Location target) {
        if (target == null) {
            setNavigationTarget(session, null);
            return;
        }
        setNavigationTarget(session, target);
        int duration = ThreadLocalRandom.current().nextInt(this.waypointMinTicks, this.waypointMaxTicks + 1);
        session.commitNavigation(mode, duration);
    }

    private Location safeMovementTarget(BotSession session, Player bot, Location requested) {
        if (requested == null || requested.getWorld() == null || !requested.getWorld().equals(bot.getWorld())) {
            return null;
        }
        Location center = session.arena().center();
        Location candidate = requested.clone();
        candidate.setY(Math.floor(bot.getLocation().getY()));
        Vector fromCenter = candidate.toVector().subtract(center.toVector()).setY(0.0D);
        double maximumRadius = Math.max(4.0D, session.arena().radius() - this.arenaEdgeMargin);
        if (fromCenter.lengthSquared() > maximumRadius * maximumRadius) {
            Vector clamped = fromCenter.normalize().multiply(maximumRadius);
            candidate.setX(center.getX() + clamped.getX());
            candidate.setZ(center.getZ() + clamped.getZ());
        }
        if (hasSafeFloor(candidate)) {
            return candidate;
        }
        for (int step = 1; step <= 6; step++) {
            double weight = step / 6.0D;
            Location fallback = candidate.clone();
            fallback.setX(candidate.getX() + (center.getX() - candidate.getX()) * weight);
            fallback.setZ(candidate.getZ() + (center.getZ() - candidate.getZ()) * weight);
            if (hasSafeFloor(fallback)) {
                return fallback;
            }
        }
        return null;
    }

    private static boolean hasSafeFloor(Location location) {
        Block feet = location.getBlock();
        return feet.isPassable()
            && feet.getRelative(0, 1, 0).isPassable()
            && !feet.getRelative(0, -1, 0).isPassable();
    }

    private static Vector horizontalDirection(Location from, Location to) {
        Vector result = to.toVector().subtract(from.toVector()).setY(0.0D);
        return result.lengthSquared() < 0.01D ? new Vector(0.0D, 0.0D, 1.0D) : result.normalize();
    }

    private static BotTuningMath.Angles lookAngles(Location from, Location to) {
        Vector delta = to.toVector().subtract(from.toVector());
        return BotTuningMath.lookAngles(delta.getX(), delta.getY(), delta.getZ());
    }

    private static double critChance(BotDifficulty difficulty) {
        return switch (difficulty) {
            case EASY -> 0.08D;
            case NORMAL -> 0.16D;
            case HARD -> 0.25D;
        };
    }

    private int reactionTicks(BotSession session) {
        return Math.max(this.decisionInterval, this.plugin.getConfig().getInt(
            "bots.difficulty." + session.difficulty().name().toLowerCase(java.util.Locale.ROOT) + ".reaction-ticks",
            session.difficulty().reactionTicks()
        ));
    }

    private double configuredAimError(BotDifficulty difficulty) {
        return Math.max(0.0D, this.plugin.getConfig().getDouble(
            "bots.difficulty." + difficulty.name().toLowerCase(java.util.Locale.ROOT) + ".aim-error-degrees",
            difficulty.aimErrorDegrees()
        ));
    }

    private float configuredSpeed(BotDifficulty difficulty) {
        return (float) Math.max(0.5D, Math.min(1.5D, this.plugin.getConfig().getDouble(
            "bots.difficulty." + difficulty.name().toLowerCase(java.util.Locale.ROOT) + ".speed",
            difficulty.speed()
        )));
    }

    private static double desiredRange(String kitId) {
        return switch (kitId) {
            case "bow_crossbow" -> 12.0D;
            case "uhc" -> 7.0D;
            case "axe_shield" -> 3.0D;
            case "crystal" -> 4.5D;
            default -> 2.7D;
        };
    }

    private static Vector direction(Location from, Location to) {
        Vector direction = to.toVector().subtract(from.toVector());
        return direction.lengthSquared() == 0.0D ? new Vector(0.0D, 0.0D, 1.0D) : direction.normalize();
    }

    private int boundedInt(String path, int fallback, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, this.plugin.getConfig().getInt(path, fallback)));
    }

    private double boundedDouble(String path, double fallback, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, this.plugin.getConfig().getDouble(path, fallback)));
    }
}

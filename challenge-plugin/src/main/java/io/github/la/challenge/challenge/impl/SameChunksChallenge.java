package io.github.la.challenge.challenge.impl;

import io.github.la.challenge.challenge.Challenge;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

public final class SameChunksChallenge extends Challenge {
    private static final String DATA_FILE = "same-chunks.yml";
    private static final String CONFIG_PATH = "challenges.same_chunks.";

    private final Map<HistoryKey, Snapshot> history = new LinkedHashMap<>();
    private final Queue<ChunkReplay> replayQueue = new ArrayDeque<>();
    private final Set<ChunkKey> queuedChunks = new HashSet<>();

    private Map<UUID, List<ReplayEntry>> replayCache = Map.of();
    private boolean replayCacheDirty = true;
    private boolean loaded;
    private boolean mirroring;
    private boolean dirty;
    private boolean historyLimitWarned;
    private long nextUpdateOrder = 1L;
    private BukkitTask replayTask;
    private BukkitTask saveTask;

    @Override
    public String id() {
        return "same_chunks";
    }

    @Override
    public String displayName() {
        return "Same Chunks";
    }

    @Override
    public Material icon() {
        return Material.GRASS_BLOCK;
    }

    @Override
    public List<String> description() {
        return List.of(
            "Placed blocks appear",
            "at the same chunk position everywhere.",
            "Breaks and containers are mirrored."
        );
    }

    @Override
    public void onActivated() {
        ensureLoaded();
        startReplayTask();
        if (includeFutureLoadedChunks()) {
            queueLoadedChunks();
        }
    }

    @Override
    public void onDeactivated() {
        this.replayQueue.clear();
        this.queuedChunks.clear();
        stopReplayTask();
        flushSave();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (event instanceof BlockMultiPlaceEvent || this.mirroring || !shouldAffect(event.getPlayer())) {
            return;
        }
        scheduleCapture(List.of(BlockRef.from(event.getBlockPlaced())));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockMultiPlace(BlockMultiPlaceEvent event) {
        if (this.mirroring || !shouldAffect(event.getPlayer())) {
            return;
        }
        Set<BlockRef> refs = new LinkedHashSet<>();
        for (BlockState state : event.getReplacedBlockStates()) {
            refs.add(BlockRef.from(state.getBlock()));
        }
        if (refs.isEmpty()) {
            refs.add(BlockRef.from(event.getBlockPlaced()));
        }
        scheduleCapture(List.copyOf(refs));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (this.mirroring || !mirrorBreaks() || !shouldAffect(event.getPlayer())) {
            return;
        }
        ensureLoaded();
        Block block = event.getBlock();
        HistoryKey key = HistoryKey.from(block);
        Snapshot snapshot = Snapshot.air();
        mirrorSnapshotToLoadedChunks(block.getWorld(), sourceChunk(block), key, snapshot);
        recordHistory(key, snapshot);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (this.mirroring || !mirrorContainerContents() || !(event.getPlayer() instanceof Player player) || !shouldAffect(player)) {
            return;
        }
        if (event.getInventory().getLocation() == null || event.getInventory().getLocation().getWorld() == null) {
            return;
        }
        ensureLoaded();
        Block source = event.getInventory().getLocation().getBlock();
        if (!(source.getState() instanceof Container)) {
            return;
        }

        HistoryKey key = HistoryKey.from(source);
        Snapshot snapshot = captureSnapshot(source, event.getInventory().getContents());
        mirrorContainerContentsToLoadedChunks(source, snapshot.copyContainerContents());
        recordHistory(key, snapshot);
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (this.mirroring || !context().manager().isEnabled(id()) || !includeFutureLoadedChunks()) {
            return;
        }
        ensureLoaded();
        queueChunk(event.getChunk());
    }

    private void scheduleCapture(List<BlockRef> refs) {
        ensureLoaded();
        context().plugin().getServer().getScheduler().runTaskLater(context().plugin(), () -> captureAndMirror(refs), 1L);
    }

    private void captureAndMirror(List<BlockRef> refs) {
        if (!context().timer().isActive()) {
            return;
        }
        for (BlockRef ref : refs) {
            World world = Bukkit.getWorld(ref.worldId());
            if (world == null || !isValidY(world, ref.y()) || !world.isChunkLoaded(ref.chunkX(), ref.chunkZ())) {
                continue;
            }
            Block block = world.getBlockAt(ref.x(), ref.y(), ref.z());
            HistoryKey key = HistoryKey.from(block);
            Snapshot snapshot = captureSnapshot(block, null);
            mirrorSnapshotToLoadedChunks(world, new ChunkKey(ref.worldId(), ref.chunkX(), ref.chunkZ()), key, snapshot);
            recordHistory(key, snapshot);
        }
    }

    private Snapshot captureSnapshot(Block block, ItemStack[] contentsOverride) {
        ItemStack[] contents = null;
        if (mirrorContainerContents() && block.getState() instanceof Container container) {
            contents = contentsOverride == null ? container.getInventory().getContents() : contentsOverride;
        }
        return new Snapshot(block.getType(), block.getBlockData().getAsString(), contents, 0L);
    }

    private void mirrorSnapshotToLoadedChunks(World world, ChunkKey sourceChunk, HistoryKey key, Snapshot snapshot) {
        if (!isValidY(world, key.y())) {
            return;
        }
        BlockData data = createBlockData(snapshot);
        runMirroring(() -> {
            for (Chunk chunk : world.getLoadedChunks()) {
                if (chunk.getX() == sourceChunk.chunkX() && chunk.getZ() == sourceChunk.chunkZ()) {
                    continue;
                }
                Block target = world.getBlockAt(chunk.getX() * 16 + key.localX(), key.y(), chunk.getZ() * 16 + key.localZ());
                applySnapshot(target, snapshot, data);
            }
        });
    }

    private void mirrorContainerContentsToLoadedChunks(Block source, ItemStack[] contents) {
        if (contents == null) {
            return;
        }
        World world = source.getWorld();
        HistoryKey key = HistoryKey.from(source);
        ChunkKey sourceChunk = sourceChunk(source);
        runMirroring(() -> {
            for (Chunk chunk : world.getLoadedChunks()) {
                if (chunk.getX() == sourceChunk.chunkX() && chunk.getZ() == sourceChunk.chunkZ()) {
                    continue;
                }
                Block target = world.getBlockAt(chunk.getX() * 16 + key.localX(), key.y(), chunk.getZ() * 16 + key.localZ());
                applyContents(target, contents);
            }
        });
    }

    private void applySnapshot(Block block, Snapshot snapshot, BlockData data) {
        block.setBlockData(data, false);
        if (snapshot.hasContainerContents()) {
            applyContents(block, snapshot.copyContainerContents());
        }
    }

    private void applyContents(Block block, ItemStack[] contents) {
        if (!(block.getState() instanceof Container container)) {
            return;
        }
        copyContents(container.getInventory(), contents);
    }

    private boolean recordHistory(HistoryKey key, Snapshot snapshot) {
        boolean existing = this.history.containsKey(key);
        int maxEntries = maxHistoryEntries();
        if (!existing && this.history.size() >= maxEntries) {
            if (!this.historyLimitWarned) {
                context().plugin().getLogger().warning("same_chunks history reached max-history-entries (" + maxEntries + "); new local positions will not be recorded.");
                this.historyLimitWarned = true;
            }
            return false;
        }

        Snapshot ordered = snapshot.withUpdateOrder(this.nextUpdateOrder++);
        this.history.remove(key);
        this.history.put(key, ordered);
        this.replayCacheDirty = true;
        markDirty();
        return true;
    }

    private void queueLoadedChunks() {
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                queueChunk(chunk);
            }
        }
    }

    private void queueChunk(Chunk chunk) {
        List<ReplayEntry> entries = replayEntries(chunk.getWorld().getUID());
        if (entries.isEmpty()) {
            return;
        }

        ChunkKey key = new ChunkKey(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
        if (this.queuedChunks.add(key)) {
            this.replayQueue.add(new ChunkReplay(key, entries));
        }
    }

    private void startReplayTask() {
        if (this.replayTask != null) {
            return;
        }
        this.replayTask = context().plugin().getServer().getScheduler().runTaskTimer(context().plugin(), this::drainReplayQueue, 1L, 1L);
    }

    private void stopReplayTask() {
        if (this.replayTask != null) {
            this.replayTask.cancel();
            this.replayTask = null;
        }
    }

    private void drainReplayQueue() {
        if (!context().timer().isActive()) {
            return;
        }

        int remaining = replayEntriesPerTick();
        while (remaining > 0 && !this.replayQueue.isEmpty()) {
            ChunkReplay replay = this.replayQueue.peek();
            World world = Bukkit.getWorld(replay.chunkKey().worldId());
            if (world == null || !world.isChunkLoaded(replay.chunkKey().chunkX(), replay.chunkKey().chunkZ())) {
                finishReplay(replay);
                continue;
            }

            if (!replay.hasNext()) {
                finishReplay(replay);
                continue;
            }

            ReplayEntry entry = replay.next();
            remaining--;
            if (this.history.get(entry.key()) != entry.snapshot()) {
                continue;
            }
            applyReplayEntry(world, replay.chunkKey(), entry);
        }
    }

    private void applyReplayEntry(World world, ChunkKey chunkKey, ReplayEntry entry) {
        HistoryKey key = entry.key();
        if (!isValidY(world, key.y())) {
            return;
        }
        Block target = world.getBlockAt(chunkKey.chunkX() * 16 + key.localX(), key.y(), chunkKey.chunkZ() * 16 + key.localZ());
        BlockData data = createBlockData(entry.snapshot());
        runMirroring(() -> applySnapshot(target, entry.snapshot(), data));
    }

    private void finishReplay(ChunkReplay replay) {
        this.replayQueue.remove();
        this.queuedChunks.remove(replay.chunkKey());
    }

    private List<ReplayEntry> replayEntries(UUID worldId) {
        if (this.replayCacheDirty) {
            Map<UUID, List<ReplayEntry>> grouped = new HashMap<>();
            this.history.entrySet().stream()
                .sorted(Comparator.comparingLong(entry -> entry.getValue().updateOrder()))
                .forEach(entry -> grouped
                    .computeIfAbsent(entry.getKey().worldId(), ignored -> new ArrayList<>())
                    .add(new ReplayEntry(entry.getKey(), entry.getValue())));

            Map<UUID, List<ReplayEntry>> immutable = new HashMap<>();
            grouped.forEach((key, value) -> immutable.put(key, List.copyOf(value)));
            this.replayCache = Map.copyOf(immutable);
            this.replayCacheDirty = false;
        }
        return this.replayCache.getOrDefault(worldId, List.of());
    }

    private void ensureLoaded() {
        if (this.loaded) {
            return;
        }
        this.loaded = true;
        loadHistory();
    }

    private void loadHistory() {
        File file = dataFile();
        if (!file.isFile()) {
            return;
        }

        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection entries = data.getConfigurationSection("entries");
        long maxOrder = 0L;
        if (entries != null) {
            for (String entryKey : entries.getKeys(false)) {
                ConfigurationSection section = entries.getConfigurationSection(entryKey);
                if (section == null) {
                    continue;
                }
                LoadedEntry loadedEntry = loadEntry(section);
                if (loadedEntry == null) {
                    continue;
                }
                Snapshot previous = this.history.get(loadedEntry.key());
                if (previous == null || loadedEntry.snapshot().updateOrder() >= previous.updateOrder()) {
                    this.history.put(loadedEntry.key(), loadedEntry.snapshot());
                }
                maxOrder = Math.max(maxOrder, loadedEntry.snapshot().updateOrder());
            }
        }
        this.nextUpdateOrder = Math.max(data.getLong("next-update-order", 1L), maxOrder + 1L);
        this.replayCacheDirty = true;
    }

    private LoadedEntry loadEntry(ConfigurationSection section) {
        try {
            UUID worldId = UUID.fromString(section.getString("world-uuid", ""));
            int localX = section.getInt("local-x");
            int y = section.getInt("y");
            int localZ = section.getInt("local-z");
            String blockDataString = section.getString("block-data");
            if (blockDataString == null || blockDataString.isBlank()) {
                return null;
            }
            BlockData blockData = Bukkit.createBlockData(blockDataString);
            Material material = Material.matchMaterial(section.getString("material", ""));
            if (material == null) {
                material = blockData.getMaterial();
            }
            long updateOrder = section.getLong("update-order");
            ItemStack[] contents = loadContents(section);
            return new LoadedEntry(new HistoryKey(worldId, localX, y, localZ), new Snapshot(material, blockDataString, contents, updateOrder));
        } catch (IllegalArgumentException ex) {
            context().plugin().getLogger().warning("Ignoring invalid same_chunks history entry: " + ex.getMessage());
            return null;
        }
    }

    private ItemStack[] loadContents(ConfigurationSection section) {
        if (!section.contains("container-size")) {
            return null;
        }
        int size = Math.max(0, section.getInt("container-size"));
        ItemStack[] contents = new ItemStack[size];
        ConfigurationSection contentSection = section.getConfigurationSection("container-contents");
        if (contentSection == null) {
            return contents;
        }
        for (String slotKey : contentSection.getKeys(false)) {
            try {
                int slot = Integer.parseInt(slotKey);
                if (slot >= 0 && slot < contents.length) {
                    contents[slot] = contentSection.getItemStack(slotKey);
                }
            } catch (NumberFormatException ignored) {
                context().plugin().getLogger().warning("Ignoring invalid same_chunks container slot: " + slotKey);
            }
        }
        return contents;
    }

    private void markDirty() {
        this.dirty = true;
        if (this.saveTask != null) {
            return;
        }
        this.saveTask = context().plugin().getServer().getScheduler().runTaskLater(context().plugin(), this::runScheduledSave, 100L);
    }

    private void runScheduledSave() {
        this.saveTask = null;
        saveIfDirty();
    }

    private void flushSave() {
        if (this.saveTask != null) {
            this.saveTask.cancel();
            this.saveTask = null;
        }
        saveIfDirty();
    }

    private void saveIfDirty() {
        if (!this.dirty) {
            return;
        }
        if (saveHistory()) {
            this.dirty = false;
        }
    }

    private boolean saveHistory() {
        YamlConfiguration data = new YamlConfiguration();
        data.set("next-update-order", this.nextUpdateOrder);
        ConfigurationSection entries = data.createSection("entries");
        this.history.entrySet().stream()
            .sorted(Comparator.comparingLong(entry -> entry.getValue().updateOrder()))
            .forEach(entry -> saveEntry(entries, entry.getKey(), entry.getValue()));

        File file = dataFile();
        File parent = file.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        try {
            data.save(file);
            return true;
        } catch (IOException ex) {
            context().plugin().getLogger().warning("Could not save same_chunks history: " + ex.getMessage());
            return false;
        }
    }

    private void saveEntry(ConfigurationSection entries, HistoryKey key, Snapshot snapshot) {
        ConfigurationSection section = entries.createSection(key.storageKey());
        section.set("world-uuid", key.worldId().toString());
        section.set("local-x", key.localX());
        section.set("y", key.y());
        section.set("local-z", key.localZ());
        section.set("material", snapshot.material().name());
        section.set("block-data", snapshot.blockData());
        section.set("update-order", snapshot.updateOrder());
        if (snapshot.hasContainerContents()) {
            ItemStack[] contents = snapshot.copyContainerContents();
            section.set("container-size", contents.length);
            ConfigurationSection contentSection = section.createSection("container-contents");
            for (int slot = 0; slot < contents.length; slot++) {
                ItemStack item = contents[slot];
                if (item != null && item.getType() != Material.AIR) {
                    contentSection.set(Integer.toString(slot), item);
                }
            }
        }
    }

    private File dataFile() {
        return new File(context().plugin().getDataFolder(), DATA_FILE);
    }

    private BlockData createBlockData(Snapshot snapshot) {
        return Bukkit.createBlockData(snapshot.blockData());
    }

    private void runMirroring(Runnable action) {
        this.mirroring = true;
        try {
            action.run();
        } finally {
            this.mirroring = false;
        }
    }

    private boolean isValidY(World world, int y) {
        return y >= world.getMinHeight() && y < world.getMaxHeight();
    }

    private ChunkKey sourceChunk(Block block) {
        return new ChunkKey(block.getWorld().getUID(), Math.floorDiv(block.getX(), 16), Math.floorDiv(block.getZ(), 16));
    }

    private boolean includeFutureLoadedChunks() {
        return context().plugin().getConfig().getBoolean(CONFIG_PATH + "include-future-loaded-chunks", true);
    }

    private boolean mirrorBreaks() {
        return context().plugin().getConfig().getBoolean(CONFIG_PATH + "mirror-breaks", true);
    }

    private boolean mirrorContainerContents() {
        return context().plugin().getConfig().getBoolean(CONFIG_PATH + "mirror-container-contents", true);
    }

    private int maxHistoryEntries() {
        return Math.max(0, context().plugin().getConfig().getInt(CONFIG_PATH + "max-history-entries", 100000));
    }

    private int replayEntriesPerTick() {
        return Math.max(1, context().plugin().getConfig().getInt(CONFIG_PATH + "replay-entries-per-tick", 512));
    }

    private static void copyContents(Inventory inventory, ItemStack[] contents) {
        inventory.clear();
        int size = Math.min(inventory.getSize(), contents.length);
        for (int slot = 0; slot < size; slot++) {
            ItemStack item = contents[slot];
            if (item != null && item.getType() != Material.AIR) {
                inventory.setItem(slot, item.clone());
            }
        }
    }

    private static ItemStack[] cloneContents(ItemStack[] contents) {
        if (contents == null) {
            return null;
        }
        ItemStack[] copy = new ItemStack[contents.length];
        for (int index = 0; index < contents.length; index++) {
            ItemStack item = contents[index];
            if (item != null) {
                copy[index] = item.clone();
            }
        }
        return copy;
    }

    private record HistoryKey(UUID worldId, int localX, int y, int localZ) {
        private static HistoryKey from(Block block) {
            return new HistoryKey(
                block.getWorld().getUID(),
                Math.floorMod(block.getX(), 16),
                block.getY(),
                Math.floorMod(block.getZ(), 16)
            );
        }

        private String storageKey() {
            return this.worldId + "_" + this.localX + "_" + this.y + "_" + this.localZ;
        }
    }

    private record ChunkKey(UUID worldId, int chunkX, int chunkZ) {
    }

    private record BlockRef(UUID worldId, int x, int y, int z, int chunkX, int chunkZ) {
        private static BlockRef from(Block block) {
            return new BlockRef(
                block.getWorld().getUID(),
                block.getX(),
                block.getY(),
                block.getZ(),
                Math.floorDiv(block.getX(), 16),
                Math.floorDiv(block.getZ(), 16)
            );
        }
    }

    private record Snapshot(Material material, String blockData, ItemStack[] containerContents, long updateOrder) {
        private Snapshot {
            containerContents = cloneContents(containerContents);
        }

        private static Snapshot air() {
            return new Snapshot(Material.AIR, Material.AIR.createBlockData().getAsString(), null, 0L);
        }

        private Snapshot withUpdateOrder(long updateOrder) {
            return new Snapshot(this.material, this.blockData, this.containerContents, updateOrder);
        }

        private boolean hasContainerContents() {
            return this.containerContents != null;
        }

        private ItemStack[] copyContainerContents() {
            return cloneContents(this.containerContents);
        }
    }

    private record ReplayEntry(HistoryKey key, Snapshot snapshot) {
    }

    private record LoadedEntry(HistoryKey key, Snapshot snapshot) {
    }

    private static final class ChunkReplay {
        private final ChunkKey chunkKey;
        private final List<ReplayEntry> entries;
        private int index;

        private ChunkReplay(ChunkKey chunkKey, List<ReplayEntry> entries) {
            this.chunkKey = chunkKey;
            this.entries = entries;
        }

        private ChunkKey chunkKey() {
            return this.chunkKey;
        }

        private boolean hasNext() {
            return this.index < this.entries.size();
        }

        private ReplayEntry next() {
            return this.entries.get(this.index++);
        }
    }
}

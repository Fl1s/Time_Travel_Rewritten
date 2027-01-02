package com.fl1s.rewritten.timetravel.journal;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.data.Levels;
import com.google.gson.reflect.TypeToken;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.*;

public final class ProcessJournal {
    private ProcessJournal() {
    }

    private static final int SIM_BUDGET_PER_TICK = 50_000;
    private static final int MAX_SNAPS = 6000;

    public static final class Entry {
        String dim;
        int x, y, z;
        long tick;
        long seq;
        int visit = -1;
        String nbt;
        boolean event;
        boolean origin;
    }

    private record Key(String dim, long pos) {
    }

    private static final Journal<Entry> STORE = new Journal<>("timetravel_rewritten/processes.json",
            new TypeToken<ArrayList<Entry>>() {
            }.getType(), e -> e.tick, e -> e.seq, e -> e.visit);

    private static final Set<Key> tracked = new HashSet<>();
    private static final Map<Key, Long> pendingSim = new HashMap<>();
    private static volatile boolean fastSimulating = false;

    public static boolean isFastSimulating() {
        return fastSimulating;
    }

    public static boolean isProcess(BlockEntity be) {
        return be instanceof AbstractFurnaceBlockEntity || be instanceof BrewingStandBlockEntity;
    }

    private static Key key(ServerLevel level, BlockPos pos) {
        return new Key(level.dimension().location().toString(), pos.asLong());
    }

    private static Key key(Entry entry) {
        return new Key(entry.dim, BlockPos.asLong(entry.x, entry.y, entry.z));
    }

    private static ServerLevel levelOf(Key key) {
        return TimeTravel.server.getLevel(Levels.key(key.dim()));
    }

    private static BlockEntity beAt(ServerLevel level, Key key) {
        BlockPos pos = BlockPos.of(key.pos());
        if (!level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos);
    }

    private static String snapshot(BlockEntity be) {
        return be.saveWithFullMetadata(TimeTravel.server.registryAccess()).toString();
    }

    private static void tickBlockEntity(ServerLevel level, BlockPos pos, BlockState state, BlockEntity be) {
        if (be instanceof AbstractFurnaceBlockEntity furnace) {
            AbstractFurnaceBlockEntity.serverTick(level, pos, state, furnace);
        } else if (be instanceof BrewingStandBlockEntity stand) {
            BrewingStandBlockEntity.serverTick(level, pos, state, stand);
        }
    }

    private static Entry createEntry(Key key, BlockEntity be, boolean event, boolean origin, int visit) {
        Entry entry = new Entry();
        BlockPos pos = BlockPos.of(key.pos());
        entry.dim = key.dim();
        entry.x = pos.getX();
        entry.y = pos.getY();
        entry.z = pos.getZ();
        entry.tick = TimeTravel.timelineTick;
        entry.seq = STORE.nextSeq();
        entry.visit = visit;
        entry.nbt = snapshot(be);
        entry.event = event;
        entry.origin = origin;
        return entry;
    }

    private static boolean hasOrigin(Key key) {
        for (Entry entry : STORE.entries()) {
            if (entry.origin && key(entry).equals(key)) return true;
        }
        return false;
    }

    public static void trackIfProcess(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!isProcess(be)) return;

        Key key = key(level, pos);
        tracked.add(key);
        if (!hasOrigin(key)) {
            Entry origin = createEntry(key, be, false, true, -1);
            origin.tick = 0;
            origin.seq = -1;
            STORE.entries().add(origin);
            STORE.markDirty();
        }
    }

    public static void recordEvent(ServerLevel level, BlockPos pos) {
        recordEvent(level, pos, -1);
    }

    public static void recordEvent(ServerLevel level, BlockPos pos, int visit) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!isProcess(be)) return;

        Key key = key(level, pos);
        tracked.add(key);
        if (!hasOrigin(key)) {
            Entry origin = createEntry(key, be, false, true, -1);
            origin.tick = 0;
            origin.seq = -1;
            STORE.entries().add(origin);
        }

        addSnapshot(key, be, true, visit);
    }

    private static void addSnapshot(Key key, BlockEntity be, boolean event, int visit) {
        String nbt = snapshot(be);
        Entry latest = null;
        int count = 0;
        for (Entry entry : STORE.entries()) {
            if (!key(entry).equals(key) || entry.origin) continue;
            count++;
            if (latest == null || entry.tick > latest.tick
                    || (entry.tick == latest.tick && entry.seq > latest.seq)) {
                latest = entry;
            }
        }

        if (!event && latest != null && latest.nbt.equals(nbt)) return;

        Entry entry = createEntry(key, be, event, false, visit);
        STORE.entries().add(entry);

        if (count >= MAX_SNAPS) {
            List<Entry> history = new ArrayList<>();
            for (Entry candidate : STORE.entries()) {
                if (key(candidate).equals(key) && !candidate.origin) history.add(candidate);
            }
            history.sort(Comparator.comparingLong((Entry e) -> e.tick).thenComparingLong(e -> e.seq));
            int remove = history.size() - MAX_SNAPS;
            if (remove > 0) STORE.entries().removeAll(history.subList(0, remove));
        }

        STORE.markDirty();
    }

    private static void snapshotAll() {
        for (Key key : new ArrayList<>(tracked)) {
            ServerLevel level = levelOf(key);
            if (level == null) continue;
            BlockPos pos = BlockPos.of(key.pos());
            if (!level.isLoaded(pos)) continue;
            BlockEntity be = level.getBlockEntity(pos);
            if (!isProcess(be)) continue;

            BlockState state = level.getBlockState(pos);
            if (be instanceof AbstractFurnaceBlockEntity
                    && state.hasProperty(AbstractFurnaceBlock.LIT)
                    && !state.getValue(AbstractFurnaceBlock.LIT)) {
                boolean hasSnapshot = false;
                for (Entry entry : STORE.entries()) {
                    if (key(entry).equals(key) && !entry.origin) {
                        hasSnapshot = true;
                        break;
                    }
                }
                if (!hasSnapshot) continue;
            }

            addSnapshot(key, be, false, -1);
        }
    }

    public static void pruneTracked() {
        tracked.removeIf(key -> {
            ServerLevel level = levelOf(key);
            if (level == null) return true;
            BlockPos pos = BlockPos.of(key.pos());
            if (!level.isLoaded(pos)) return false;
            return !isProcess(level.getBlockEntity(pos));
        });
    }

    public static void snapshotOrigins(Collection<ServerPlayer> players) {
        final int radius = 8;
        for (ServerPlayer player : players) {
            ServerLevel level = player.serverLevel();
            ChunkPos center = player.chunkPosition();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(center.x + dx, center.z + dz);
                    if (chunk == null) continue;
                    for (BlockPos pos : chunk.getBlockEntities().keySet()) {
                        trackIfProcess(level, pos);
                    }
                }
            }
        }
    }

    public static void tick() {
        List<Entry> deferred = new ArrayList<>();
        STORE.tick(entry -> {
            if (!entry.event) return;

            Key key = key(entry);
            ServerLevel level = levelOf(key);
            if (level == null || !level.isLoaded(BlockPos.of(key.pos()))) {
                deferred.add(entry);
                return;
            }

            BlockEntity be = beAt(level, key);
            if (!isProcess(be)) return;

            BlockPos pos = BlockPos.of(key.pos());
            restore(be, entry.nbt);
            tickBlockEntity(level, pos, level.getBlockState(pos), be);
        });
        STORE.upcoming().addAll(deferred);

        if (!pendingSim.isEmpty()) {
            int budget = SIM_BUDGET_PER_TICK;
            Set<Key> touched = new HashSet<>();
            fastSimulating = true;
            try {
                Iterator<Map.Entry<Key, Long>> it = pendingSim.entrySet().iterator();
                while (it.hasNext() && budget > 0) {
                    Map.Entry<Key, Long> en = it.next();
                    ServerLevel level = levelOf(en.getKey());
                    if (level == null) {
                        it.remove();
                        continue;
                    }
                    BlockPos pos = BlockPos.of(en.getKey().pos());
                    if (!level.isLoaded(pos)) continue;
                    BlockEntity be = level.getBlockEntity(pos);
                    if (!isProcess(be)) {
                        it.remove();
                        continue;
                    }

                    long remaining = en.getValue();
                    int step = (int) Math.min(remaining, budget);
                    for (int i = 0; i < step; i++) {
                        BlockEntity current = level.getBlockEntity(pos);
                        if (!isProcess(current)) break;
                        tickBlockEntity(level, pos, level.getBlockState(pos), current);
                    }
                    touched.add(en.getKey());
                    remaining -= step;
                    budget -= step;
                    if (remaining <= 0) it.remove();
                    else en.setValue(remaining);
                }
            } finally {
                fastSimulating = false;
            }

            for (Key key : touched) {
                ServerLevel level = levelOf(key);
                if (level == null) continue;
                BlockPos pos = BlockPos.of(key.pos());
                if (!level.isLoaded(pos)) continue;
                BlockEntity be = level.getBlockEntity(pos);
                if (be != null) syncBlockState(be);
                BlockState state = level.getBlockState(pos);
                level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
            }
        }

        if (!tracked.isEmpty() && pendingSim.isEmpty() && TimeTravel.timelineTick % 20 == 0) {
            snapshotAll();
        }
        if (!tracked.isEmpty() && TimeTravel.timelineTick % 1200 == 0) {
            pruneTracked();
        }
    }

    public static void beforeJump() {
        snapshotAll();
    }

    public static void afterJump(long from, long to) {
        for (Key key : new ArrayList<>(tracked)) {
            ServerLevel level = levelOf(key);
            if (level == null) continue;
            BlockEntity be = beAt(level, key);
            if (!isProcess(be)) continue;

            if (to > from) {
                Entry best = bestEvent(key, from, to);
                if (best != null) {
                    restore(be, best.nbt);
                    long delta = to - best.tick;
                    if (delta > 0) pendingSim.put(key, delta);
                    else pendingSim.remove(key);
                } else {
                    pendingSim.merge(key, to - from, Long::sum);
                }
            } else {
                pendingSim.remove(key);
                Entry best = bestSnapshot(key, to);
                if (best == null) best = bestOrigin(key);
                if (best != null) {
                    restore(be, best.nbt);
                    long delta = to - best.tick;
                    if (delta > 0) pendingSim.put(key, delta);
                }
            }
        }
        rebuildUpcoming();
    }

    private static Entry bestSnapshot(Key key, long tick) {
        Entry best = null;
        for (Entry entry : STORE.entries()) {
            if (!key(entry).equals(key) || entry.tick > tick) continue;
            if (best == null || entry.tick > best.tick
                    || (entry.tick == best.tick && entry.seq > best.seq)) best = entry;
        }
        return best;
    }

    private static Entry bestOrigin(Key key) {
        Entry best = null;
        for (Entry entry : STORE.entries()) {
            if (!entry.origin || !key(entry).equals(key)) continue;
            if (best == null || entry.tick > best.tick) best = entry;
        }
        return best;
    }

    private static Entry bestEvent(Key key, long from, long to) {
        Entry best = null;
        for (Entry entry : STORE.entries()) {
            if (!entry.event || !key(entry).equals(key) || entry.tick <= from || entry.tick > to) continue;
            if (best == null || entry.tick > best.tick
                    || (entry.tick == best.tick && entry.seq > best.seq)) best = entry;
        }
        return best;
    }

    private static void restore(BlockEntity be, String nbt) {
        try {
            CompoundTag tag = TagParser.parseTag(nbt);
            be.loadWithComponents(tag, TimeTravel.server.registryAccess());
            be.setChanged();
            syncBlockState(be);
        } catch (Exception e) {
            TimeTravel.TIMELINE_LOGGER.error("Failed to restore block entity state", e);
        }
    }

    private static void syncBlockState(BlockEntity be) {
        if (!(be.getLevel() instanceof ServerLevel level)) return;
        if (!(be instanceof AbstractFurnaceBlockEntity)) return;

        BlockPos pos = be.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!state.hasProperty(AbstractFurnaceBlock.LIT)) return;

        CompoundTag tag = be.saveWithoutMetadata(level.registryAccess());
        boolean lit = tag.getShort("BurnTime") > 0;
        if (state.getValue(AbstractFurnaceBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(AbstractFurnaceBlock.LIT, lit), Block.UPDATE_ALL);
        }
    }

    public static void rebuildUpcoming() {
        STORE.upcoming().clear();
        for (Entry entry : STORE.entries()) {
            if (entry.event && entry.tick > TimeTravel.timelineTick) STORE.upcoming().add(entry);
        }
    }

    public static void eraseVisits(Set<Integer> visitIds) {
        if (visitIds == null || visitIds.isEmpty()) return;
        int before = STORE.entries().size();
        STORE.entries().removeIf(entry -> !entry.origin && visitIds.contains(entry.visit));
        if (STORE.entries().size() == before) return;

        rebuildTracked();
        STORE.markDirty();
        rebuildUpcoming();
    }

    private static void rebuildTracked() {
        tracked.clear();
        for (Entry entry : STORE.entries()) tracked.add(key(entry));
    }

    public static void clear() {
        tracked.clear();
        pendingSim.clear();
        STORE.clear();
    }

    public static void load() {
        STORE.load();
        pendingSim.clear();
        rebuildTracked();
        rebuildUpcoming();
    }

    public static void save() {
        STORE.save();
    }

    public static void saveIfDirty() {
        STORE.saveIfDirty();
    }

    public static void onJump(long from, long to) {
        afterJump(from, to);
    }
}

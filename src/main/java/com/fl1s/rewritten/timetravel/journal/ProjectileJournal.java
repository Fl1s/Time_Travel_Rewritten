package com.fl1s.rewritten.timetravel.journal;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.compat.ironsspells.IrSpellsCompat;
import com.fl1s.rewritten.timetravel.data.Clones;
import com.fl1s.rewritten.timetravel.data.Levels;
import com.fl1s.rewritten.timetravel.data.PlayerData;
import com.fl1s.rewritten.timetravel.data.ReplayState;
import com.fl1s.rewritten.timetravel.entity.EntityJournal;
import com.google.gson.reflect.TypeToken;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ProjectileJournal {
    private ProjectileJournal() {
    }

    public static final int KIND_SPAWN = 0;
    public static final int KIND_END = 2;
    public static final int KIND_LAND = 3;

    public static final class Entry {
        public long tick;
        public long seq;
        public int visit;
        public int kind;
        public UUID uuid;
        public String dim;
        public String nbt;
        public double x, y, z;
        public double vx, vy, vz;
        public float yRot, xRot;
    }

    private static final Journal<Entry> STORE = new Journal<>("timetravel_rewritten/projectiles.json", new TypeToken<ArrayList<Entry>>() {
    }.getType(), e -> e.tick, e -> e.seq, e -> e.visit);

    private static final Set<UUID> tracked = new HashSet<>();
    private static final Map<UUID, String> airborne = new HashMap<>();
    private static final Set<UUID> replayedIds = new HashSet<>();
    private static boolean silentDiscard = false;

    private static void removeLive(String dim, UUID uuid) {
        ServerLevel level = TimeTravel.server.getLevel(Levels.key(dim));
        if (level == null) return;
        Entity existing = level.getEntity(uuid);
        if (existing == null || existing.isRemoved()) return;
        silentDiscard = true;
        try {
            existing.discard();
        } finally {
            silentDiscard = false;
        }
    }

    private static boolean skip(Entity e) {
        if (e instanceof ThrownEnderpearl) return true;
        if (e instanceof FishingHook) return true;
        if (e instanceof FireworkRocketEntity) return true;
        if (Clones.isVisualOnly(e)) return true;
        if (IrSpellsCompat.isUntracked(e)) return true;
        return false;
    }

    private static Entry createEntry(ServerLevel level, Entity entity, int kind, int visit) {
        CompoundTag tag = new CompoundTag();
        if (!entity.save(tag)) return null;

        Entry e = new Entry();
        e.tick = TimeTravel.timelineTick;
        e.seq = STORE.nextSeq();
        e.visit = visit;
        e.kind = kind;
        e.uuid = entity.getUUID();
        e.dim = level.dimension().location().toString();
        e.nbt = tag.toString();
        e.x = entity.getX();
        e.y = entity.getY();
        e.z = entity.getZ();
        Vec3 v = entity.getDeltaMovement();
        e.vx = v.x;
        e.vy = v.y;
        e.vz = v.z;
        e.yRot = entity.getYRot();
        e.xRot = entity.getXRot();
        return e;
    }

    public static void onSpawn(ServerLevel level, Entity entity) {
        if (!TimeTravel.isLooping || ReplayState.SUPPRESS) return;
        if (!(entity instanceof Projectile)) return;
        if (entity.getTags().contains(EntityJournal.TAG)) return;
        if (skip(entity)) return;
        if (Clones.is(entity)) return;
        if (tracked.contains(entity.getUUID())) return;

        PlayerData pd = BlockJournal.nearestRecorder(level, entity.blockPosition());
        if (pd == null || pd.getCurrentVisit() == null) return;

        Entry e = createEntry(level, entity, KIND_SPAWN, pd.getCurrentVisit().id);
        if (e == null) return;

        STORE.entries().add(e);
        tracked.add(e.uuid);
        if (entity instanceof AbstractArrow) {
            airborne.put(e.uuid, e.dim);
        }
        STORE.markDirty();
    }

    public static void onRemoved(Entity entity) {
        if (!TimeTravel.isLooping || !(entity instanceof Projectile)) return;
        if (silentDiscard) return;
        if (entity.getTags().contains(EntityJournal.TAG)) return;
        if (skip(entity)) return;
        if (!tracked.contains(entity.getUUID())) return;
        if (!(entity.level() instanceof ServerLevel level)) return;

        Entry e = new Entry();
        e.tick = TimeTravel.timelineTick;
        e.seq = STORE.nextSeq();
        e.visit = -1;
        e.kind = KIND_END;
        e.uuid = entity.getUUID();
        e.dim = level.dimension().location().toString();
        STORE.entries().add(e);
        tracked.remove(entity.getUUID());
        airborne.remove(entity.getUUID());
        STORE.markDirty();
    }

    private static void checkLandings() {
        if (airborne.isEmpty() || TimeTravel.server == null) return;
        Iterator<Map.Entry<UUID, String>> it = airborne.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, String> item = it.next();
            ServerLevel level = TimeTravel.server.getLevel(Levels.key(item.getValue()));
            if (level == null) {
                it.remove();
                continue;
            }
            Entity entity = level.getEntity(item.getKey());
            if (entity == null || entity.isRemoved()) {
                it.remove();
                continue;
            }
            if (entity instanceof AbstractArrow arrow && arrow.inGround) {
                Entry land = createEntry(level, arrow, KIND_LAND, -1);
                if (land != null) {
                    STORE.entries().add(land);
                    STORE.markDirty();
                }
                it.remove();
            }
        }
    }

    public static void tick() {
        if (!TimeTravel.isLooping || TimeTravel.server == null) return;
        checkLandings();
        STORE.tick(ProjectileJournal::handleDue);
    }

    public static boolean isPuppeted(Entity e) {
        return false;
    }

    private static void handleDue(Entry e) {
        if (e.kind == KIND_SPAWN) spawnProjectile(e, TimeTravel.timelineTick, false);
    }

    private static void spawnProjectile(Entry entry, long now, boolean alreadyLanded) {
        if (replayedIds.contains(entry.uuid)) return;
        try {
            ServerLevel level = TimeTravel.server.getLevel(Levels.key(entry.dim));
            if (level == null) return;
            removeLive(entry.dim, entry.uuid);

            CompoundTag tag = TagParser.parseTag(entry.nbt);
            if (!alreadyLanded) {
                tag.putBoolean("inGround", false);
            }
            Entity created = EntityType.loadEntityRecursive(tag, level, entity -> entity);
            if (created == null) return;

            created.setUUID(entry.uuid);
            created.moveTo(entry.x, entry.y, entry.z, entry.yRot, entry.xRot);
            created.setDeltaMovement(entry.vx, entry.vy, entry.vz);
            created.setNoGravity(false);
            created.addTag(EntityJournal.TAG);

            if (!level.addFreshEntity(created)) return;
            replayedIds.add(entry.uuid);

            if (!alreadyLanded) {
                long elapsed = Math.min(now - entry.tick, 200);
                for (int i = 0; i < elapsed && !created.isRemoved(); i++) {
                    if (created instanceof AbstractArrow arrow && arrow.inGround) break;
                    created.tick();
                }
            }
        } catch (Exception ex) {
            TimeTravel.TIMELINE_LOGGER.error("[TT-PROJ] start failed {}", entry.uuid, ex);
        }
    }

    private static void discardReplayed() {
        if (TimeTravel.server == null || replayedIds.isEmpty()) return;
        for (ServerLevel level : TimeTravel.server.getAllLevels()) {
            for (UUID id : replayedIds) {
                Entity existing = level.getEntity(id);
                if (existing != null && !existing.isRemoved()) {
                    silentDiscard = true;
                    try {
                        existing.discard();
                    } finally {
                        silentDiscard = false;
                    }
                }
            }
        }
        replayedIds.clear();
    }

    public static void onJump(long from, long to) {
        if (TimeTravel.server == null) return;
        discardReplayed();

        long now = TimeTravel.timelineTick;
        Map<UUID, Entry> lastSpawn = new HashMap<>();
        Map<UUID, Entry> lastLand = new HashMap<>();
        Map<UUID, Entry> lastEnd = new HashMap<>();
        for (Entry e : STORE.entries()) {
            if (e.kind == KIND_SPAWN) lastSpawn.merge(e.uuid, e, (a, b) -> a.tick >= b.tick ? a : b);
            else if (e.kind == KIND_LAND) lastLand.merge(e.uuid, e, (a, b) -> a.tick >= b.tick ? a : b);
            else if (e.kind == KIND_END) lastEnd.merge(e.uuid, e, (a, b) -> a.tick >= b.tick ? a : b);
        }
        for (Map.Entry<UUID, Entry> en : lastSpawn.entrySet()) {
            Entry spawn = en.getValue();
            if (spawn.tick > now) {
                removeLive(spawn.dim, spawn.uuid);
                continue;
            }
            Entry end = lastEnd.get(en.getKey());
            if (end != null && end.tick <= now) continue;

            Entry land = lastLand.get(en.getKey());
            if (land != null && land.tick <= now) {
                spawnProjectile(land, now, true);
            } else {
                spawnProjectile(spawn, now, false);
            }
        }
        STORE.rebuildUpcoming();
    }

    public static void rebuildUpcoming() {
        STORE.rebuildUpcoming();
    }

    public static void eraseVisits(Set<Integer> visitIds) {
        STORE.eraseVisits(visitIds);
        discardReplayed();
        rebuildTracked();
    }

    private static void rebuildTracked() {
        tracked.clear();
        airborne.clear();
        for (Entry e : STORE.entries()) {
            if (e.kind == KIND_SPAWN) {
                tracked.add(e.uuid);
                airborne.put(e.uuid, e.dim);
            } else if (e.kind == KIND_LAND) {
                airborne.remove(e.uuid);
            } else if (e.kind == KIND_END) {
                tracked.remove(e.uuid);
                airborne.remove(e.uuid);
            }
        }
    }

    public static void load() {
        STORE.load();
        rebuildTracked();
    }

    public static void save() {
        STORE.save();
    }

    public static void saveIfDirty() {
        STORE.saveIfDirty();
    }

    public static void clear() {
        discardReplayed();
        tracked.clear();
        airborne.clear();
        STORE.clear();
    }
}

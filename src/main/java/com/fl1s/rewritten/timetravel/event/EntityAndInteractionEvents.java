package com.fl1s.rewritten.timetravel.event;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.clone.CloneTracks;
import com.fl1s.rewritten.timetravel.data.Clones;
import com.fl1s.rewritten.timetravel.entity.ClonePearlExt;
import com.fl1s.rewritten.timetravel.entity.EntityJournal;
import com.fl1s.rewritten.timetravel.entity.EntityStateJournal;
import com.fl1s.rewritten.timetravel.journal.ItemFlowJournal;
import com.fl1s.rewritten.timetravel.journal.ProjectileJournal;
import com.fl1s.rewritten.timetravel.journal.TrackedEntityJournal;
import com.fl1s.rewritten.timetravel.journal.mob.MobJournal;
import com.fl1s.rewritten.timetravel.journal.mob.MobSpawnJournal;
import com.fl1s.rewritten.timetravel.journal.mob.MobStateJournal;
import com.fl1s.rewritten.timetravel.util.DoomedFeedback;
import com.fl1s.rewritten.timetravel.vehicle.VehicleJournal;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = TimeTravel.MOD_ID)
public final class EntityAndInteractionEvents {

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && Clones.is(hit.getEntity())) {
            if (event.getProjectile() instanceof ClonePearlExt pearl && pearl.tt$isClone()) {
                event.setCanceled(true);
            } else if (event.getProjectile().getTags().contains(EntityJournal.TAG)) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onArmorStandEquip(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ArmorStand stand) {
            EntityStateJournal.beforeChange(stand);
            EntityStateJournal.onChanged(stand);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!TimeTravel.isLooping || !(target instanceof LivingEntity)) return;
        if (!(event.getEntity() instanceof ServerPlayer sp) || !TimeTravel.isRealPlayer(sp)) return;

        long now = TimeTravel.timelineTick;
        boolean reserved = CloneTracks.isReservedByClone(target.getUUID(), now);
        boolean future = target instanceof Mob mob && MobStateJournal.hasFutureChange(mob.getUUID(), now);
        if (!reserved && !future) return;

        if (target.level() instanceof ServerLevel sl) {
            if (reserved) DoomedFeedback.tryShowSaddle(sp, sl);
            else DoomedFeedback.tryShowPet(sp, sl);
        }
        event.setCancellationResult(InteractionResult.FAIL);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        Entity self = event.getEntity();
        Entity.RemovalReason reason = self.getRemovalReason();
        if (reason == null) return;

        if (self instanceof ItemEntity item && !self.level().isClientSide() && reason == Entity.RemovalReason.KILLED) {
            ItemFlowJournal.recordDestroy(item);
        }

        try {
            EntityStateJournal.onRemoved(self, reason);
            VehicleJournal.onRemoved(self, reason);
            MobSpawnJournal.onRemoved(self, reason);
            if (reason.shouldDestroy()) {
                ProjectileJournal.onRemoved(self);
                TrackedEntityJournal.onRemoved(self);
                if (self instanceof FishingHook hook) CloneTracks.onHookRemoved(hook);
            }
            if (TimeTravel.DEBUG && self instanceof ClonePearlExt pearl && pearl.tt$isClone()) {
                TimeTravel.TIMELINE_LOGGER.info("[TT-PEARL] removed reason={} age={} pos={}", reason, self.tickCount, self.position(), new Throwable("pearl removal"));
            }
        } catch (Throwable t) {
            TimeTravel.TIMELINE_LOGGER.error("Entity removal hook failed", t);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel self)) return;
        Entity entity = event.getEntity();

        boolean blocked = false;
        try {
            blocked = EntityJournal.shouldBlock(entity);
        } catch (Throwable t) {
            TimeTravel.TIMELINE_LOGGER.error("Entity block check failed", t);
        }
        if (blocked) {
            event.setCanceled(true);
            return;
        }

        if (entity instanceof ThrownEnderpearl pearl && pearl.getOwner() instanceof ServerPlayer owner) {
            try {
                if (Clones.is(owner)) ((ClonePearlExt) pearl).tt$markClone();
                else CloneTracks.onPearlThrown(owner);
            } catch (Throwable t) {
                TimeTravel.TIMELINE_LOGGER.error("Journal 'pearls' failed on entity spawn", t);
            }
        }
        if (entity instanceof FishingHook hook) {
            try {
                CloneTracks.onHookSpawned(hook);
            } catch (Throwable t) {
                TimeTravel.TIMELINE_LOGGER.error("Journal 'fishing' failed on entity spawn", t);
            }
        }
        try {
            EntityJournal.onSpawn(self, entity);
        } catch (Throwable t) {
            TimeTravel.TIMELINE_LOGGER.error("EntityJournal.onSpawn failed", t);
        }
        try {
            ProjectileJournal.onSpawn(self, entity);
        } catch (Throwable t) {
            TimeTravel.TIMELINE_LOGGER.error("ProjectileJournal.onSpawn failed", t);
        }
        try {
            TrackedEntityJournal.onSpawn(self, entity);
        } catch (Throwable t) {
            TimeTravel.TIMELINE_LOGGER.error("TrackedEntityJournal.onSpawn failed", t);
        }
        try {
            MobJournal.onEntitySpawn(self, entity);
        } catch (Throwable t) {
            TimeTravel.TIMELINE_LOGGER.error("MobJournal.onEntitySpawn failed", t);
        }
        try {
            ItemFlowJournal.onEntitySpawn(self, entity);
        } catch (Throwable t) {
            TimeTravel.TIMELINE_LOGGER.error("ItemFlowJournal.onEntitySpawn failed", t);
        }
        try {
            VehicleJournal.onEntitySpawn(self, entity);
        } catch (Throwable t) {
            TimeTravel.TIMELINE_LOGGER.error("VehicleJournal.onEntitySpawn failed", t);
        }
        try {
            EntityStateJournal.onSpawn(self, entity);
        } catch (Throwable t) {
            TimeTravel.TIMELINE_LOGGER.error("EntityStateJournal.onSpawn failed", t);
        }
    }
}

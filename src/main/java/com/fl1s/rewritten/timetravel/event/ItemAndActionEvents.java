package com.fl1s.rewritten.timetravel.event;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.clone.CloneTracks;
import com.fl1s.rewritten.timetravel.data.Clones;
import com.fl1s.rewritten.timetravel.journal.ItemFlowJournal;
import com.fl1s.rewritten.timetravel.util.DoomedFeedback;
import com.fl1s.rewritten.timetravel.vehicle.VehicleJournal;
import com.fl1s.rewritten.timetravel.vehicle.VehicleSpawnJournal;
import com.fl1s.rewritten.timetravel.vehicle.VehicleTrailJournal;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@EventBusSubscriber(modid = TimeTravel.MOD_ID)
public final class ItemAndActionEvents {
    private static final Map<UUID, Integer> pickupCounts = new ConcurrentHashMap<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemPickupPre(ItemEntityPickupEvent.Pre event) {
        if (event.canPickup().isFalse()) return;
        ItemEntity item = event.getItemEntity();
        if (item.level().isClientSide()) return;
        pickupCounts.put(item.getUUID(), item.getItem().getCount());
    }

    @SubscribeEvent
    public static void onItemPickupPost(ItemEntityPickupEvent.Post event) {
        ItemEntity item = event.getItemEntity();
        if (item.level().isClientSide()) return;
        Integer before = pickupCounts.remove(item.getUUID());
        if (before == null) return;

        ItemStack stack = item.getItem();
        int taken = item.isRemoved() ? before : before - stack.getCount();
        if (taken > 0) {
            ItemFlowJournal.recordPickup(item, event.getPlayer(), stack.copyWithCount(taken));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDropsStart(LivingDropsEvent event) {
        LivingEntity self = event.getEntity();
        if (ItemFlowJournal.isSuppressDrop()) {
            event.getDrops().clear();
            event.setCanceled(true);
            return;
        }
        ItemFlowJournal.beginDeathCapture(self);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onLivingDropsEnd(LivingDropsEvent event) {
        if (!ItemFlowJournal.isSuppressDrop()) {
            ItemFlowJournal.endDeathCapture();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUseTotem(LivingUseTotemEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            CloneTracks.onTotem(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        Entity target = event.getTarget();

        if (TimeTravel.isLooping && VehicleJournal.isTracked(target)) {
            if (Clones.is(sp)) {
                VehicleJournal.cosmeticHit(target);
                event.setCanceled(true);
                return;
            }
            long now = TimeTravel.timelineTick;
            if (VehicleSpawnJournal.isProtected(target.getUUID(), now) || VehicleTrailJournal.hasFutureSamples(target.getUUID(), now)) {
                if (target.level() instanceof ServerLevel sl) DoomedFeedback.tryShowVehicle(sp, sl);
                event.setCanceled(true);
                return;
            }
        }
        CloneTracks.onAttack(sp, target);
    }
}

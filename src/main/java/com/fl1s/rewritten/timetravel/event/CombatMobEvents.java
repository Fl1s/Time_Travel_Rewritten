package com.fl1s.rewritten.timetravel.event;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.clone.CloneFx;
import com.fl1s.rewritten.timetravel.data.Clones;
import com.fl1s.rewritten.timetravel.entity.EntityJournal;
import com.fl1s.rewritten.timetravel.journal.ProjectileJournal;
import com.fl1s.rewritten.timetravel.journal.TrackedEntityJournal;
import com.fl1s.rewritten.timetravel.mob.MobBinding;
import com.fl1s.rewritten.timetravel.journal.mob.MobJournal;
import com.fl1s.rewritten.timetravel.journal.mob.MobSpawnJournal;
import com.fl1s.rewritten.timetravel.journal.mob.MobTrailJournal;
import com.fl1s.rewritten.timetravel.net.payload.HurtFlashPayload;
import com.fl1s.rewritten.timetravel.net.TimelineNet;
import com.fl1s.rewritten.timetravel.util.DoomedFeedback;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.ArrayList;

@EventBusSubscriber(modid = TimeTravel.MOD_ID)
public final class CombatMobEvents {

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity self = event.getEntity();
        DamageSource source = event.getSource();
        float amount = event.getAmount();

        if (TimeTravel.isLooping && self instanceof ServerPlayer sp && Clones.is(sp)) {
            if (TimeTravel.isCloneShielded(sp)) {
                sp.clearFire();
                sp.setAirSupply(sp.getMaxAirSupply());
                event.setCanceled(true);
                return;
            }
            if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.FALL)
                    || source.is(DamageTypes.FLY_INTO_WALL) || source.is(DamageTypes.CRAMMING)) {
                event.setCanceled(true);
                return;
            }
        }

        if (cloneBlocks(self, source)) {
            event.setCanceled(true);
            return;
        }

        if (MobJournal.isApplying()) return;

        if (source.is(DamageTypes.ON_FIRE) && self instanceof Mob m && MobTrailJournal.isPuppeted(m)) {
            event.setCanceled(true);
            return;
        }

        if (!(self instanceof ServerPlayer) && (isPuppetAttacker(source.getEntity()) || isPuppetAttacker(source.getDirectEntity()))) {
            if (self.level() instanceof ServerLevel sl) {
                self.hurtDuration = 10;
                self.hurtTime = 10;
                flashNearby(self, sl);
                sl.broadcastEntityEvent(self, (byte) 2);
            }
            event.setCanceled(true);
            return;
        }

        if (self instanceof Mob om && source.getEntity() != null && Clones.is(source.getEntity()) && MobSpawnJournal.isOutOfTime(om.getUUID()) && !MobTrailJournal.isPuppeted(om)) {
            event.setCanceled(true);
            return;
        }

        if (self instanceof ServerPlayer sp && Clones.is(sp) && MobJournal.isDoomed(source.getEntity())) {
            self.level().broadcastEntityEvent(self, (byte) 2);
            event.setCanceled(true);
            return;
        }

        float modified = applyCloneCrit(self, source, amount);

        boolean doomed = MobJournal.isDoomed(self);
        boolean replayPuppet = self instanceof Mob mob && MobTrailJournal.isReplaying() && MobTrailJournal.isPuppeted(mob);

        if (doomed || replayPuppet) {
            Entity attacker = source.getEntity();
            Entity direct = source.getDirectEntity();
            boolean replayShot = direct != null && direct != attacker && direct.getTags().contains(EntityJournal.TAG);

            if (self.getHealth() - modified <= 1.0f && !replayShot && attacker instanceof ServerPlayer sp && !Clones.is(sp) && self.level() instanceof ServerLevel sl) {
                DoomedFeedback.tryShow(sp, sl, doomed);
            }

            float cur = self.getHealth();
            modified = cur <= 1.0f ? 0.0f : Math.min(modified, cur - 1.0f);
        }

        event.setAmount(modified);

        Entity attacker = source.getEntity();
        Entity direct = source.getDirectEntity();
        boolean replayShot = direct != null && direct != attacker && direct.getTags().contains(EntityJournal.TAG);
        if (self instanceof Mob mob && !replayShot) {
            MobBinding.onHurt(mob, attacker);
        }
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        LivingEntity self = event.getEntity();
        if (!MobTrailJournal.isBoss(self) || self.level().isClientSide()) return;
        if (!MobTrailJournal.isReplaying()) return;

        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer sp) || Clones.is(sp)) return;

        Entity direct = source.getDirectEntity();
        if (direct != null && direct.getTags().contains(EntityJournal.TAG)) return;

        float lost = event.getNewDamage();
        if (lost > 0.0f) {
            MobTrailJournal.rewriteHealth(self.getUUID(), TimeTravel.timelineTick, lost);
        }
    }

    @SubscribeEvent
    public static void onMobChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Mob mob && event.getNewAboutToBeSetTarget() != null) {
            if (!MobBinding.allows(mob, event.getNewAboutToBeSetTarget())) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onMobTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) return;

        LivingEntity target = mob.getTarget();
        if (target != null && !MobBinding.allows(mob, target)) {
            mob.setTarget(null);
        }

        if (mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
            mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).ifPresent(t -> {
                if (!MobBinding.allows(mob, t)) {
                    mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
                }
            });
        }
    }

    private static boolean isPuppetAttacker(Entity e) {
        if (e == null) return false;
        if (Clones.is(e)) return true;
        if (e instanceof Mob mob && MobTrailJournal.isPuppeted(mob)) return true;
        if (TrackedEntityJournal.isPuppeted(e)) return true;
        return ProjectileJournal.isPuppeted(e);
    }

    private static void flashNearby(LivingEntity mob, ServerLevel level) {
        HurtFlashPayload payload = new HurtFlashPayload(mob.getId(), 10);
        for (ServerPlayer p : new ArrayList<>(level.players())) {
            if (Clones.is(p)) continue;
            if (p.distanceToSqr(mob) > 64.0 * 64.0) continue;
            TimelineNet.sendToPlayer(p, payload);
        }
    }

    private static float applyCloneCrit(LivingEntity victim, DamageSource src, float amount) {
        Entity a = src.getEntity();
        if (a == null || src.getDirectEntity() != a || a == victim) return amount;
        if (!(a instanceof ServerPlayer sp) || !Clones.is(a)) return amount;
        if (!src.is(DamageTypes.PLAYER_ATTACK) || sp.isSprinting()) return amount;
        if (a.fallDistance > 0.0f && !a.onGround()) return amount;
        CloneFx fx = TimeTravel.fxOf(a);
        if (fx == null || !fx.falling()) return amount;

        if (victim.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY(0.5), victim.getZ(), 10, 0.3, 0.3, 0.3, 0.2);
            sl.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        return amount * 1.5f;
    }

    private static boolean cloneBlocks(LivingEntity self, DamageSource source) {
        if (!(self instanceof ServerPlayer) || !Clones.is(self)) return false;
        if (!self.isUsingItem()) return false;
        ItemStack use = self.getUseItem();
        boolean shield = use.is(Items.SHIELD) || self.getOffhandItem().is(Items.SHIELD) || self.getMainHandItem().is(Items.SHIELD);
        if (!shield) return false;
        if (source.is(DamageTypeTags.BYPASSES_SHIELD)) return false;

        Vec3 from = source.getSourcePosition();
        if (from == null) return false;
        Vec3 toSrc = self.position().vectorTo(from);
        toSrc = new Vec3(toSrc.x, 0.0, toSrc.z).normalize();
        Vec3 view = self.getViewVector(1.0f);
        view = new Vec3(view.x, 0.0, view.z).normalize();
        if (toSrc.dot(view) <= 0.0) return false;
        self.level().broadcastEntityEvent(self, (byte) 29);
        self.level().playSound(null, self.getX(), self.getY(), self.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0f, 0.8f + self.level().random.nextFloat() * 0.4f);
        if (source.getDirectEntity() instanceof AbstractArrow arrow) arrow.discard();
        return true;
    }
}
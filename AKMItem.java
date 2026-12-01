package dev.andriy.akm.item;

import java.util.Optional;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Simple automatic AKM. The server performs the hit test and applies damage,
 * so it also works correctly in multiplayer when the mod is installed on both sides.
 */
public class AKMItem extends Item {
    private static final float DAMAGE = 7.0F;       // 7 health points = 3.5 hearts
    private static final double RANGE = 60.0D;      // blocks
    private static final int FIRE_INTERVAL = 3;     // one shot every 3 game ticks
    private static final int USE_DURATION = 72_000;

    public AKMItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        // Fire immediately on the server when right mouse is first pressed.
        if (!level.isClientSide) {
            fireShot(level, player);
        }

        // Keep using while the right mouse button is held; onUseTick handles automatic fire.
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return USE_DURATION;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide || !(user instanceof Player player)) {
            return;
        }

        if (remainingUseDuration % FIRE_INTERVAL == 0) {
            fireShot(level, player);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.akm.damage"));
        tooltip.add(Component.translatable("tooltip.akm.range"));
        tooltip.add(Component.translatable("tooltip.akm.fire_mode"));
        super.appendHoverText(stack, level, tooltip, flag);
    }

    private static void fireShot(Level level, Player shooter) {
        Vec3 start = shooter.getEyePosition();
        Vec3 direction = shooter.getLookAngle();
        Vec3 end = start.add(direction.scale(RANGE));

        // A block stops the shot. The entity test is only allowed up to that point.
        BlockHitResult blockHit = level.clip(new ClipContext(
                start,
                end,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                shooter
        ));

        double maxDistanceSqr = blockHit.getType() == HitResult.Type.MISS
                ? RANGE * RANGE
                : start.distanceToSqr(blockHit.getLocation());

        AABB searchBox = shooter.getBoundingBox()
                .expandTowards(direction.scale(RANGE))
                .inflate(1.0D);

        LivingEntity closestTarget = null;
        double closestDistanceSqr = maxDistanceSqr;

        for (Entity entity : level.getEntities(shooter, searchBox,
                candidate -> candidate instanceof LivingEntity && candidate.isAlive() && !candidate.isSpectator())) {
            if (!(entity instanceof LivingEntity target) || target == shooter) {
                continue;
            }

            Optional<Vec3> intersection = target.getBoundingBox().inflate(0.3D).clip(start, end);
            if (intersection.isEmpty()) {
                continue;
            }

            double distanceSqr = start.distanceToSqr(intersection.get());
            if (distanceSqr <= closestDistanceSqr) {
                closestDistanceSqr = distanceSqr;
                closestTarget = target;
            }
        }

        if (closestTarget != null) {
            DamageSource damageSource = shooter.damageSources().playerAttack(shooter);
            boolean damaged = closestTarget.hurt(damageSource, DAMAGE);
            if (damaged && level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(
                        ParticleTypes.DAMAGE_INDICATOR,
                        closestTarget.getX(),
                        closestTarget.getY() + closestTarget.getBbHeight() * 0.55D,
                        closestTarget.getZ(),
                        5,
                        0.18D, 0.18D, 0.18D,
                        0.08D
                );
            }
        }

        // Vanilla crossbow report gives the shot an audible gunshot-like sound without extra assets.
        level.playSound(
                null,
                shooter.getX(), shooter.getY(), shooter.getZ(),
                SoundEvents.CROSSBOW_SHOOT,
                SoundSource.PLAYERS,
                0.75F,
                0.80F
        );

        if (level instanceof ServerLevel serverLevel) {
            Vec3 muzzle = start.add(direction.scale(0.55D));
            serverLevel.sendParticles(
                    ParticleTypes.SMOKE,
                    muzzle.x, muzzle.y, muzzle.z,
                    2,
                    0.025D, 0.025D, 0.025D,
                    0.005D
            );
        }
    }
}

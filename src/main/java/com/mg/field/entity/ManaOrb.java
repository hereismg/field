package com.mg.field.entity;

import com.mg.field.config.FieldParams;
import com.mg.field.registry.FieldEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/**
 * 魔杖发射的光球：直线飞行，碰到方块或生物后爆炸。
 *
 * <p>爆炸半径来自数据包 {@code orb.explosionRadius}；使用原版爆炸，
 * 因此会同时对生物造成伤害并破坏方块。</p>
 */
public class ManaOrb extends ThrowableItemProjectile {

    /** 最长存活 tick，避免飞出世界。 */
    private static final int MAX_LIFETIME = 200;

    public ManaOrb(EntityType<? extends ManaOrb> type, Level level) {
        super(type, level);
    }

    public ManaOrb(Level level, LivingEntity owner) {
        super(FieldEntities.MANA_ORB.get(), owner, level, new ItemStack(Items.FIRE_CHARGE));
    }

    @Override
    protected Item getDefaultItem() {
        return Items.FIRE_CHARGE;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            level().addParticle(ParticleTypes.END_ROD, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
            return;
        }
        if (tickCount > MAX_LIFETIME) {
            discard();
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (level().isClientSide()) {
            return;
        }
        explode();
    }

    private void explode() {
        if (level() instanceof ServerLevel server) {
            float radius = (float) FieldParams.orb.explosionRadius();
            server.explode(this, getX(), getY(), getZ(), radius,
                    Level.ExplosionInteraction.BLOCK);
        }
        discard();
    }
}

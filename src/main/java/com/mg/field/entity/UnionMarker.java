package com.mg.field.entity;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 客户端本地的“并集触发标记”。
 *
 * <p>它本身不画任何模型，只做一件事：作为 {@link com.mg.field.client.visual.UnionMarkerRenderer}
 * 的载体，让渲染器每帧被提取一次。客户端会把它加到 {@code ClientLevel} 的实体列表里，
 * 服务端完全不知道它的存在。</p>
 */
public class UnionMarker extends Entity {

    public UnionMarker(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // 没有需要同步的数据
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        // 客户端本地实体，不存档
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        // 客户端本地实体，不存档
    }

    @Override
    public boolean shouldRender(double x, double y, double z) {
        return true;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }
}

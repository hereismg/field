package com.mg.field.client;

import net.minecraft.client.renderer.entity.state.SulfurCubeRenderState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 铁球渲染状态：在硫方怪的渲染状态上多带一份轨迹快照。
 *
 * <p>{@link IronBallRenderer} 的 {@code submit} 里拿不到实体，只有渲染状态，
 * 所以轨迹必须在 {@code extractRenderState} 阶段就拷进这里。</p>
 */
public class IronBallRenderState extends SulfurCubeRenderState {

    /** 世界坐标的轨迹点（旧 → 新）。空列表表示不画光带。 */
    public List<Vec3> trail = List.of();
}

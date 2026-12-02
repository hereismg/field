package com.mg.field.client.demo;

import com.mg.field.registry.FieldItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/**
 * 用引擎的 item 模型系统把 JSON 模型画到世界里。
 *
 * <p>{@code entityCutout} 本身只是一份"绘制状态"，它不认识 JSON。复杂模型要先被
 * bake 成四边形——这正是 {@link ItemStackRenderState} 干的事：它按物品的模型定义
 * （{@code assets/field/items/mana_wand.json} → {@code models/item/mana_wand.json}）
 * 把 elements、UV、材质层、display 变换全部烘好，再交给 collector。</p>
 *
 * <p>注意每层自带 RenderType（cutout 类物品就是 entityCutout 那一套），由模型系统挑，
 * 不需要我们手填六个顶点属性——那正是 {@code submitCustomGeometry} 才需要的低级工作。</p>
 */
public final class WandModelDemo {

    /** 关掉就不画。 */
    public static final boolean ENABLED = true;

    /** 挂在球上方多远。 */
    private static final float OFFSET_Y = 1.0f;
    /** 整体缩放（模型 display 变换之后还会再乘这个）。 */
    private static final float SCALE = 2.5f;
    /** 自转一圈的毫秒数。 */
    private static final float SPIN_PERIOD_MS = 6000.0f;

    /** 复用同一个物品栈与渲染状态，避免每帧 new。 */
    private static ItemStack stack;
    private static final ItemStackRenderState ITEM_STATE = new ItemStackRenderState();

    private WandModelDemo() {
    }

    public static void submit(SubmitNodeCollector collector, PoseStack poseStack, CameraRenderState camera) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        if (stack == null) {
            stack = new ItemStack(FieldItems.MANA_WAND.get());
        }

        // 按当前资源把模型解析成可提交的图层；换资源包后这里会自动刷新
        minecraft.getItemModelResolver()
                .updateForNonLiving(ITEM_STATE, stack, ItemDisplayContext.GROUND, minecraft.player);
        if (ITEM_STATE.isEmpty()) {
            return;
        }

        float spin = (Util.getMillis() % (long) SPIN_PERIOD_MS) / SPIN_PERIOD_MS * 360.0f;

        poseStack.pushPose();
        poseStack.translate(0.0f, OFFSET_Y, 0.0f);
        // 先转成面向相机，再在屏幕平面内自转
        poseStack.rotate(new Quaternionf(camera.orientation));
        poseStack.rotateDegrees(Axis.ZP, spin);
        poseStack.scale(SCALE, SCALE, SCALE);

        ITEM_STATE.submit(poseStack, collector,
                LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);

        poseStack.popPose();
    }
}

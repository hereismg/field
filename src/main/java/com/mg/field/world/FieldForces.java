package com.mg.field.world;

import com.mg.field.FieldMod;
import com.mg.field.config.FieldParams;
import com.mg.field.core.Vec3f;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 把场作用到玩家身上。
 *
 * <p>每 tick 采一次脚下的 A，按 {@code config.gain} 换算成速度增量，
 * 用 {@code addDeltaMovement} 叠进玩家已有的速度里（不是直接 set，
 * 否则会把玩家的输入吃掉）。</p>
 *
 * <p>玩家移动是客户端权威的，所以真正让本地玩家被拽动的是
 * {@code client.ClientFieldForces}；这里处理服务端的 {@link ServerPlayer}，
 * 保证服务端看到的动量一致（摔落、碰撞、其它生物交互都用得上）。</p>
 */
@Mod.EventBusSubscriber(modid = FieldMod.MODID)
public final class FieldForces {

    private static final net.minecraft.world.entity.EquipmentSlot[] ARMOR_SLOTS = {
            net.minecraft.world.entity.EquipmentSlot.HEAD,
            net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS,
            net.minecraft.world.entity.EquipmentSlot.FEET
    };

    private FieldForces() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        Player player = event.player();
        if (!(player instanceof ServerPlayer)) {
            return;
        }
        apply(player);
    }

    /** 按当前采样到的场给实体加速。 */
    public static void apply(Player player) {
        if (player.isSpectator() || player.isPassenger()) {
            return;
        }
        if (!isWearingIron(player)) {
            return;
        }
        Vec3f a = FieldSampler.vectorAt(player.level(), player.getX(), player.getY(), player.getZ());
        if (a.isZero()) {
            return;
        }
        double gain = FieldParams.field.gain();
        player.addDeltaMovement(new Vec3(a.x() * gain, a.y() * gain, a.z() * gain));
    }

    /** 只有身上穿了铁质装备的玩家才会被场影响。 */
    private static boolean isWearingIron(Player player) {
        for (net.minecraft.world.entity.EquipmentSlot slot : ARMOR_SLOTS) {
            net.minecraft.world.item.ItemStack stack = player.getItemBySlot(slot);
            if (stack.is(net.minecraft.world.item.Items.IRON_HELMET)
                    || stack.is(net.minecraft.world.item.Items.IRON_CHESTPLATE)
                    || stack.is(net.minecraft.world.item.Items.IRON_LEGGINGS)
                    || stack.is(net.minecraft.world.item.Items.IRON_BOOTS)) {
                return true;
            }
        }
        return false;
    }
}

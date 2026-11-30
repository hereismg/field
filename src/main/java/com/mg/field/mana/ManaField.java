package com.mg.field.mana;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * 魔力场对外接口：读某个方块的值、按区域消耗。
 *
 * <p>基础值来自 {@link ManaNoise}（纯计算），消耗量来自 {@link ManaOverrides}（存档）。
 * 注意：{@link #get} 会访问存档数据，目前只在服务端主线程调用。</p>
 */
public final class ManaField {

    public static final int MIN = -128;
    public static final int MAX = 127;

    private ManaField() {
    }

    /** 方块中心处的魔力值（基础值 + 消耗差量）。 */
    public static int get(ServerLevel level, BlockPos pos) {
        return get(level, pos, ManaOverrides.get(level));
    }

    /** 批量读取时复用同一个差量表，避免反复查存档。 */
    public static int get(ServerLevel level, BlockPos pos, ManaOverrides overrides) {
        int base = ManaNoise.base(level.getSeed(), pos.getX(), pos.getY(), pos.getZ());
        int delta = overrides.delta(pos);
        return Mth.clamp(base + delta, MIN, MAX);
    }

    /** 区域内的魔力总和。 */
    public static int total(ServerLevel level, BlockPos center, int radius) {
        int sum = 0;
        for (BlockPos pos : cube(center, radius)) {
            sum += get(level, pos);
        }
        return sum;
    }

    /** 区域内所有格子的最小值。 */
    public static int minimum(ServerLevel level, BlockPos center, int radius) {
        int min = Integer.MAX_VALUE;
        for (BlockPos pos : cube(center, radius)) {
            min = Math.min(min, get(level, pos));
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    /**
     * 消耗区域内的魔力：每格扣 {@code amount}。
     *
     * <p>可用性按<b>区域总和</b>判定：总和 &lt;= 0 时无法施法；否则逐格扣除，
     * 允许个别格子变成负值（它们本来就是负的，这正是魔力场的地貌）。</p>
     *
     * @return 是否成功；区域魔力枯竭时整体不消耗
     */
    public static boolean consumeArea(ServerLevel level, BlockPos center, int radius, int amount) {
        List<BlockPos> positions = new ArrayList<>();
        int sum = 0;
        for (BlockPos pos : cube(center, radius)) {
            sum += get(level, pos);
            positions.add(pos.immutable());
        }
        // 只要区域内还有可抽取的空间就能施法：
        // 全部格子都压到 MIN 时才真正枯竭。
        if (sum <= positions.size() * (long) MIN) {
            return false;
        }
        ManaOverrides overrides = ManaOverrides.get(level);
        for (BlockPos pos : positions) {
            overrides.addDelta(pos, -amount);
        }
        return true;
    }

    /** 以 center 为中心、半径 radius 的立方体里的所有方块位置。 */
    public static Iterable<BlockPos> cube(BlockPos center, int radius) {
        return BlockPos.betweenClosed(
                center.offset(-radius, -radius, -radius),
                center.offset(radius, radius, radius));
    }
}

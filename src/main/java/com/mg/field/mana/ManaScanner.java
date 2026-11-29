package com.mg.field.mana;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 魔力场的极值扫描：找出给定立方体内的局部极大值（峰）与极小值（谷）。
 *
 * <p>离散网格上"峰"的定义：值不小于 6 个邻居（六邻域），且至少有一个方向邻居更小；
 * 平局时按坐标字典序决定，保证同一处只报一次。</p>
 */
public final class ManaScanner {

    /** 一个极值点。 */
    public record Extremum(BlockPos pos, int value, boolean peak) {
    }

    private ManaScanner() {
    }

    /**
     * @param radius  扫描半径（格）
     * @param maxEach 峰、谷各自最多返回多少个
     */
    public static List<Extremum> scan(ServerLevel level, BlockPos center, int radius, int maxEach) {
        BlockPos min = center.offset(-radius - 1, -radius - 1, -radius - 1);
        BlockPos max = center.offset(radius + 1, radius + 1, radius + 1);

        // 先把整块区域（含 1 格外扩边）采样一次，后面查表即可
        ManaOverrides overrides = ManaOverrides.get(level);
        Map<Long, Integer> values = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            values.put(pos.asLong(), ManaField.get(level, pos, overrides));
        }

        List<Extremum> peaks = new ArrayList<>();
        List<Extremum> valleys = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius),
                center.offset(radius, radius, radius))) {
            long key = pos.asLong();
            int value = values.getOrDefault(key, 0);

            boolean peak = true;
            boolean valley = true;
            for (Direction dir : Direction.values()) {
                int neighbour = values.getOrDefault(pos.relative(dir).asLong(), value);
                if (neighbour > value || (neighbour == value && isTieLoser(pos, pos.relative(dir)))) {
                    peak = false;
                }
                if (neighbour < value || (neighbour == value && isTieLoser(pos, pos.relative(dir)))) {
                    valley = false;
                }
            }
            if (peak) {
                peaks.add(new Extremum(pos.immutable(), value, true));
            } else if (valley) {
                valleys.add(new Extremum(pos.immutable(), value, false));
            }
        }

        peaks.sort(Comparator.comparingInt(Extremum::value).reversed());
        valleys.sort(Comparator.comparingInt(Extremum::value));

        List<Extremum> result = new ArrayList<>();
        result.addAll(peaks.subList(0, Math.min(maxEach, peaks.size())));
        result.addAll(valleys.subList(0, Math.min(maxEach, valleys.size())));
        return result;
    }

    /** 平局时：坐标更大的一方算"输"，保证平台区只在一端报极值。 */
    private static boolean isTieLoser(BlockPos self, BlockPos other) {
        return self.compareTo(other) > 0;
    }
}

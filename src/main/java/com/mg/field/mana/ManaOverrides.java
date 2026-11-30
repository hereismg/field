package com.mg.field.mana;

import com.mg.field.FieldMod;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 魔力场的"消耗差量"。
 *
 * <p>基础值由种子计算、不存储；这里只记录被行为改动过的方块，
 * 所以正常探索几乎不产生数据量。</p>
 */
public final class ManaOverrides extends SavedData {

    /** 一个被改动过的方块：位置 + 累计差量。 */
    public record Entry(long pos, int delta) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("pos").forGetter(Entry::pos),
                Codec.INT.fieldOf("delta").forGetter(Entry::delta)
        ).apply(instance, Entry::new));
    }

    private static final Codec<ManaOverrides> CODEC = Codec.list(Entry.CODEC)
            .xmap(ManaOverrides::new, ManaOverrides::toEntries);

    public static final SavedDataType<ManaOverrides> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(FieldMod.MODID, "mana_overrides"),
            ManaOverrides::new,
            CODEC,
            DataFixTypes.SAVED_DATA_MAP_DATA);

    private final Map<Long, Integer> deltas = new HashMap<>();

    public ManaOverrides() {
    }

    private ManaOverrides(List<Entry> entries) {
        for (Entry entry : entries) {
            if (entry.delta() != 0) {
                deltas.put(entry.pos(), entry.delta());
            }
        }
    }

    private List<Entry> toEntries() {
        List<Entry> list = new ArrayList<>(deltas.size());
        deltas.forEach((pos, delta) -> list.add(new Entry(pos, delta)));
        return list;
    }

    public int delta(BlockPos pos) {
        return deltas.getOrDefault(pos.asLong(), 0);
    }

    /** 给某个方块叠加差量；累计为 0 时删除条目。 */
    public void addDelta(BlockPos pos, int amount) {
        long key = pos.asLong();
        int value = deltas.getOrDefault(key, 0) + amount;
        if (value == 0) {
            deltas.remove(key);
        } else {
            deltas.put(key, value);
        }
        setDirty();
    }

    /**
     * 复制某个立方体范围内的差量，供后台线程只读使用。
     *
     * <p>SavedData 的 Map 不是线程安全的，worker 线程必须用这份快照。</p>
     */
    public Map<Long, Integer> snapshot(int cx, int cy, int cz, int radius) {
        Map<Long, Integer> copy = new HashMap<>();
        int limit = radius + 1;
        for (Map.Entry<Long, Integer> entry : deltas.entrySet()) {
            BlockPos pos = BlockPos.of(entry.getKey());
            if (Math.abs(pos.getX() - cx) <= limit
                    && Math.abs(pos.getY() - cy) <= limit
                    && Math.abs(pos.getZ() - cz) <= limit) {
                copy.put(entry.getKey(), entry.getValue());
            }
        }
        return copy;
    }

    public static ManaOverrides get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }
}

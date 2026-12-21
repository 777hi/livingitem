package com.qiqi.li.living.transfer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.components.LivingComponents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 活漏斗过滤链数据（不可变）。
 *
 * <p>记录黑名单 / 白名单，以及各自按 ID / NBT 复合 / Tag 三种匹配模式与对应槽位；经 {@link #of} / {@link #set}
 * 读写，由 {@code HopperFilterBuilder} 每 tick 从容器布局与物品重建（不落盘）。</p>
 */
public final class FilterData {

    private final List<String> blacklist;
    private final List<String> whitelist;
    private final List<Integer> blacklistSlots;
    private final List<Integer> whitelistSlots;
    private final List<String> blComposites;
    private final List<String> wlComposites;
    private final List<String> blTags;
    private final List<String> wlTags;
    private final List<Integer> blTagSlots;
    private final List<Integer> wlTagSlots;

    private volatile Compiled compiled;

    public static final FilterData EMPTY = new FilterData(
        List.of(), List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(),
        List.of(), List.of()
    );

    public static final Codec<FilterData> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(
            Codec.STRING.listOf().fieldOf("blacklist").forGetter(FilterData::blacklist),
            Codec.STRING.listOf().fieldOf("whitelist").forGetter(FilterData::whitelist),
            Codec.INT.listOf().fieldOf("blacklist_slots").forGetter(FilterData::blacklistSlots),
            Codec.INT.listOf().fieldOf("whitelist_slots").forGetter(FilterData::whitelistSlots),
            Codec.STRING.listOf().fieldOf("bl_composites").forGetter(FilterData::blComposites),
            Codec.STRING.listOf().fieldOf("wl_composites").forGetter(FilterData::wlComposites),
            Codec.STRING.listOf().fieldOf("bl_tags").forGetter(FilterData::blTags),
            Codec.STRING.listOf().fieldOf("wl_tags").forGetter(FilterData::wlTags),
            Codec.INT.listOf().fieldOf("bl_tag_slots").forGetter(FilterData::blTagSlots),
            Codec.INT.listOf().fieldOf("wl_tag_slots").forGetter(FilterData::wlTagSlots)
        ).apply(instance, FilterData::new)
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, FilterData> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public FilterData decode(RegistryFriendlyByteBuf buf) {
            return new FilterData(
                readStringList(buf), readStringList(buf),
                readIntList(buf), readIntList(buf),
                readStringList(buf), readStringList(buf),
                readStringList(buf), readStringList(buf),
                readIntList(buf), readIntList(buf)
            );
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, FilterData data) {
            writeStringList(buf, data.blacklist); writeStringList(buf, data.whitelist);
            writeIntList(buf, data.blacklistSlots); writeIntList(buf, data.whitelistSlots);
            writeStringList(buf, data.blComposites); writeStringList(buf, data.wlComposites);
            writeStringList(buf, data.blTags); writeStringList(buf, data.wlTags);
            writeIntList(buf, data.blTagSlots); writeIntList(buf, data.wlTagSlots);
        }
    };

    public FilterData(
            List<String> blacklist,
            List<String> whitelist,
            List<Integer> blacklistSlots,
            List<Integer> whitelistSlots,
            List<String> blComposites,
            List<String> wlComposites,
            List<String> blTags,
            List<String> wlTags,
            List<Integer> blTagSlots,
            List<Integer> wlTagSlots) {
        this.blacklist = Collections.unmodifiableList(new ArrayList<>(blacklist));
        this.whitelist = Collections.unmodifiableList(new ArrayList<>(whitelist));
        this.blacklistSlots = Collections.unmodifiableList(new ArrayList<>(blacklistSlots));
        this.whitelistSlots = Collections.unmodifiableList(new ArrayList<>(whitelistSlots));
        this.blComposites = Collections.unmodifiableList(new ArrayList<>(blComposites));
        this.wlComposites = Collections.unmodifiableList(new ArrayList<>(wlComposites));
        this.blTags = Collections.unmodifiableList(new ArrayList<>(blTags));
        this.wlTags = Collections.unmodifiableList(new ArrayList<>(wlTags));
        this.blTagSlots = Collections.unmodifiableList(new ArrayList<>(blTagSlots));
        this.wlTagSlots = Collections.unmodifiableList(new ArrayList<>(wlTagSlots));
    }

    public List<String> blacklist() { return blacklist; }
    public List<String> whitelist() { return whitelist; }
    public List<Integer> blacklistSlots() { return blacklistSlots; }
    public List<Integer> whitelistSlots() { return whitelistSlots; }
    public List<String> blComposites() { return blComposites; }
    public List<String> wlComposites() { return wlComposites; }
    public List<String> blTags() { return blTags; }
    public List<String> wlTags() { return wlTags; }
    public List<Integer> blTagSlots() { return blTagSlots; }
    public List<Integer> wlTagSlots() { return wlTagSlots; }

    /** 懒编译的只读匹配视图；同实例只构造一次。 */
    public Compiled compiled() {
        Compiled c = compiled;
        if (c == null) {
            c = new Compiled(this);
            compiled = c;
        }
        return c;
    }

    /** 是否存在任何实际匹配规则（仅槽位列表非空不算）。 */
    public boolean hasAnyRules() {
        return compiled().hasAnyRules();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FilterData other)) return false;
        return blacklist.equals(other.blacklist)
            && whitelist.equals(other.whitelist)
            && blacklistSlots.equals(other.blacklistSlots)
            && whitelistSlots.equals(other.whitelistSlots)
            && blComposites.equals(other.blComposites)
            && wlComposites.equals(other.wlComposites)
            && blTags.equals(other.blTags)
            && wlTags.equals(other.wlTags)
            && blTagSlots.equals(other.blTagSlots)
            && wlTagSlots.equals(other.wlTagSlots);
    }

    @Override
    public int hashCode() {
        return Objects.hash(blacklist, whitelist, blacklistSlots, whitelistSlots,
            blComposites, wlComposites, blTags, wlTags, blTagSlots, wlTagSlots);
    }

    @Override
    public String toString() {
        return "FilterData[blacklist=" + blacklist + ", whitelist=" + whitelist
            + ", blacklistSlots=" + blacklistSlots + ", whitelistSlots=" + whitelistSlots
            + ", blComposites=" + blComposites + ", wlComposites=" + wlComposites
            + ", blTags=" + blTags + ", wlTags=" + wlTags
            + ", blTagSlots=" + blTagSlots + ", wlTagSlots=" + wlTagSlots + "]";
    }

    private static List<String> readStringList(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        List<String> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) list.add(buf.readUtf());
        return list;
    }

    private static void writeStringList(RegistryFriendlyByteBuf buf, List<String> list) {
        buf.writeVarInt(list.size());
        for (String s : list) buf.writeUtf(s);
    }

    private static List<Integer> readIntList(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        List<Integer> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) list.add(buf.readVarInt());
        return list;
    }

    private static void writeIntList(RegistryFriendlyByteBuf buf, List<Integer> list) {
        buf.writeVarInt(list.size());
        for (int i : list) buf.writeVarInt(i);
    }

    /** 读取：缺失返回默认值。（A1 迁移：原 LivingItemManager.getHopperFilter） */
    public static FilterData of(ItemStack stack) {
        return LivingItemManager.getData(stack, LivingComponents.LIVING_HOPPER_FILTER.value(), FilterData.EMPTY);
    }

    /** 写入：等于默认值时移除组件，节省 NBT。（A1 迁移：原 LivingItemManager.setHopperFilter） */
    public static void set(ItemStack stack, FilterData filter) {
        if (filter == null || filter.equals(FilterData.EMPTY)) {
            stack.remove(LivingComponents.LIVING_HOPPER_FILTER.value());
        } else {
            stack.set(LivingComponents.LIVING_HOPPER_FILTER.value(), filter);
        }
    }

    /**
     * 过滤规则的一次性编译视图。
     *
     * <p>规则列表与 TagKey 在快照构建后不再变化；匹配阶段只读此视图，避免每次
     * {@code allows} 重建集合、重复解析 Tag 或对纯 ID 规则计算组件哈希。</p>
     */
    public static final class Compiled {

        private final Set<String> blacklist;
        private final Set<String> whitelist;
        private final Set<String> blComposites;
        private final Set<String> wlComposites;
        private final Set<String> blTags;
        private final Set<String> wlTags;
        private final Set<String> blCompositeItemIds;
        private final Set<String> wlCompositeItemIds;
        private final List<TagKey<Item>> blTagKeys;
        private final List<TagKey<Item>> wlTagKeys;
        private final boolean hasWhitelistRules;
        private final boolean hasAnyRules;

        private Compiled(FilterData data) {
            this.blacklist = immutableSet(data.blacklist);
            this.whitelist = immutableSet(data.whitelist);
            this.blComposites = immutableSet(data.blComposites);
            this.wlComposites = immutableSet(data.wlComposites);
            this.blTags = immutableSet(data.blTags);
            this.wlTags = immutableSet(data.wlTags);
            this.blCompositeItemIds = compositeItemIds(blComposites);
            this.wlCompositeItemIds = compositeItemIds(wlComposites);
            this.blTagKeys = compileTagKeys(data.blTags);
            this.wlTagKeys = compileTagKeys(data.wlTags);
            this.hasWhitelistRules = !whitelist.isEmpty() || !wlComposites.isEmpty() || !wlTags.isEmpty();
            this.hasAnyRules = !blacklist.isEmpty() || !blComposites.isEmpty() || !blTags.isEmpty()
                || hasWhitelistRules;
        }

        private static Set<String> immutableSet(List<String> values) {
            return Collections.unmodifiableSet(new HashSet<>(values));
        }

        private static Set<String> compositeItemIds(Set<String> composites) {
            if (composites.isEmpty()) return Collections.emptySet();
            Set<String> ids = new HashSet<>();
            for (String composite : composites) {
                int at = composite.indexOf('@');
                if (at > 0) ids.add(composite.substring(0, at));
            }
            return Collections.unmodifiableSet(ids);
        }

        private static List<TagKey<Item>> compileTagKeys(List<String> tags) {
            if (tags.isEmpty()) return List.of();
            List<TagKey<Item>> keys = new ArrayList<>(tags.size());
            for (String tag : tags) {
                try {
                    keys.add(TagKey.create(BuiltInRegistries.ITEM.key(), ResourceLocation.parse(tag)));
                } catch (Exception ignored) {
                }
            }
            return List.copyOf(keys);
        }

        public boolean hasWhitelistRules() { return hasWhitelistRules; }
        public boolean hasAnyRules() { return hasAnyRules; }
        public boolean hasComposites() { return !blComposites.isEmpty() || !wlComposites.isEmpty(); }

        public Set<String> blacklist() { return blacklist; }
        public Set<String> whitelist() { return whitelist; }
        public Set<String> blComposites() { return blComposites; }
        public Set<String> wlComposites() { return wlComposites; }
        public Set<String> blTags() { return blTags; }
        public Set<String> wlTags() { return wlTags; }

        public Set<String> ids(boolean whitelistSide) {
            return whitelistSide ? whitelist : blacklist;
        }

        public Set<String> composites(boolean whitelistSide) {
            return whitelistSide ? wlComposites : blComposites;
        }

        public boolean hasNbtEntriesForId(boolean whitelistSide, String itemId) {
            return (whitelistSide ? wlCompositeItemIds : blCompositeItemIds).contains(itemId);
        }

        public boolean matchesAnyTag(boolean whitelistSide, ItemStack item) {
            List<TagKey<Item>> keys = whitelistSide ? wlTagKeys : blTagKeys;
            if (keys.isEmpty()) return false;
            Holder<Item> holder = BuiltInRegistries.ITEM.wrapAsHolder(item.getItem());
            for (TagKey<Item> key : keys) {
                if (holder.is(key)) return true;
            }
            return false;
        }

        public boolean matchesAnyTagForItemId(boolean whitelistSide, String itemId) {
            List<TagKey<Item>> keys = whitelistSide ? wlTagKeys : blTagKeys;
            if (keys.isEmpty()) return false;
            try {
                ResourceLocation rl = ResourceLocation.parse(itemId);
                Item item = BuiltInRegistries.ITEM.get(rl);
                Holder<Item> holder = BuiltInRegistries.ITEM.wrapAsHolder(item);
                for (TagKey<Item> key : keys) {
                    if (holder.is(key)) return true;
                }
            } catch (Exception ignored) {
            }
            return false;
        }
    }
}
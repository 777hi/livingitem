package com.qiqi.li.living.container;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.qiqi.li.living.util.DoubleChestPositions;
import com.qiqi.li.living.util.FailureThrottle;
import com.qiqi.li.living.util.StaticCacheRegistry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.items.IItemHandler;

/** 按需方块容器的登记与派发。所有访问均在服务端；不获取区块票据。 */
public final class OnDemandBlockContainers {
    private static final UUID NO_HOST_ID = new UUID(0L, 0L);
    private static OnDemandBlockContainers instance;

    static {
        StaticCacheRegistry.onServerStop(server -> {
            if (instance != null) instance.clear();
        });
    }

    /** 位置用于查找，登记 ID 用于拒绝同位置的新宿主。 */
    public record Member(BlockPos pos, UUID id) {
        public static final Codec<Member> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(Member::pos),
            UUIDUtil.CODEC.fieldOf("id").forGetter(Member::id)
        ).apply(instance, Member::new));

        public Member {
            pos = pos.immutable();
        }
    }

    /** 只落盘常驻或已确认有工作的逻辑宿主；第一成员是规范锚点。 */
    public record Registration(List<Member> members, boolean pinned, boolean working) {
        public static final Codec<Registration> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Member.CODEC.listOf().fieldOf("members").forGetter(Registration::members),
            Codec.BOOL.optionalFieldOf("pinned", false).forGetter(Registration::pinned),
            Codec.BOOL.optionalFieldOf("working", false).forGetter(Registration::working)
        ).apply(instance, Registration::new));

        public Registration {
            members = List.copyOf(members);
        }
    }

    public record PinState(UUID token, boolean pinned, boolean canPin) {}

    private record Binding(WeakReference<LevelChunk> chunk, WeakReference<BlockEntity> host) {}

    private static final class Entry {
        final List<Member> members;
        final List<BlockPos> positions;
        boolean pinned;
        boolean working;
        int viewers;
        List<Binding> bindings = List.of();

        Entry(Registration registration) {
            members = registration.members();
            positions = members.stream().map(Member::pos).toList();
            pinned = registration.pinned();
            working = registration.working();
        }

        BlockPos anchor() {
            return positions.getFirst();
        }

        Registration registration() {
            return new Registration(members, pinned, working);
        }
    }

    private record Bucket(LevelChunk chunk, Map<BlockPos, Entry> entries) {}

    private static final class WorldEntries {
        final Map<ChunkPos, Bucket> loaded = new HashMap<>();
        final Set<ChunkPos> pendingRestores = new HashSet<>();
        final Map<ChunkPos, List<Registration>> pendingProbes = new HashMap<>();
    }

    private record View(ServerLevel level, AbstractContainerMenu menu, UUID token, Bucket bucket, Entry entry) {}

    private final Map<ResourceKey<Level>, WorldEntries> worlds = new HashMap<>();
    private final Map<UUID, View> views = new HashMap<>();

    private final Supplier<AttachmentType<UUID>> hostIds;
    private final Supplier<AttachmentType<List<Registration>>> registrations;

    OnDemandBlockContainers(Supplier<AttachmentType<UUID>> hostIds,
                           Supplier<AttachmentType<List<Registration>>> registrations) {
        this.hostIds = hostIds;
        this.registrations = registrations;
    }

    public static void bind(Supplier<AttachmentType<UUID>> hostIds,
                            Supplier<AttachmentType<List<Registration>>> registrations) {
        instance = new OnDemandBlockContainers(hostIds, registrations);
    }

    public static OnDemandBlockContainers getInstance() {
        return Objects.requireNonNull(instance, "On-demand attachments are not bound");
    }

    void clear() {
        views.clear();
        worlds.clear();
    }

    /** 只读区块自有的登记索引；加载事件中不查询世界、BE 或能力。 */
    public void onChunkLoad(ServerLevel level, ChunkAccess chunk) {
        ChunkPos pos = chunk.getPos();
        ResourceKey<Level> dimension = level.dimension();
        WorldEntries state = worlds.get(dimension);
        if (stored(chunk).isEmpty() && (state == null || !state.pendingProbes.containsKey(pos))) return;
        worlds.computeIfAbsent(dimension, key -> new WorldEntries()).pendingRestores.add(pos);
    }

    public void onChunkUnload(ServerLevel level, ChunkAccess chunk) {
        WorldEntries state = worlds.get(level.dimension());
        if (state == null) return;
        ChunkPos pos = chunk.getPos();
        state.pendingRestores.remove(pos);
        Bucket bucket = state.loaded.get(pos);
        if (bucket == null || bucket.chunk() != chunk) return;
        state.loaded.remove(pos);
        views.values().removeIf(view -> view.bucket() == bucket);

        // 无落盘记录的查看／关箱复检，可以等本次开服期间的下一次加载。
        List<Registration> probes = bucket.entries().values().stream()
            .filter(entry -> !entry.pinned && !entry.working).map(Entry::registration).toList();
        if (!probes.isEmpty()) state.pendingProbes.put(pos, probes);
    }

    public void onLevelUnload(ServerLevel level) {
        worlds.remove(level.dimension());
        views.values().removeIf(view -> view.level() == level);
    }

    public void open(ServerPlayer player, AbstractContainerMenu menu) {
        if (menu == null || player.containerMenu != menu) return;
        ServerLevel level = player.serverLevel();
        UUID playerId = player.getUUID();
        close(player, null);
        try {
            var resolved = ContainerContexts.resolveDemandMenu(player, menu, false);
            if (resolved == null || !isOpening(player, menu, level, playerId)) return;
            List<BlockEntity> hosts = resolved.blockEntities();
            BlockPos anchor = hosts.getFirst().getBlockPos();
            LevelChunk chunk = chunkNow(level, new ChunkPos(anchor));
            if (chunk == null) return;
            WorldEntries state = worlds.computeIfAbsent(level.dimension(), key -> new WorldEntries());
            Bucket bucket = restore(state, chunk);
            Entry previous = bucket.entries().get(anchor);
            Entry entry = previous;
            if (previous == null || !matches(level, previous, hosts)) {
                List<Member> members = new ArrayList<>(hosts.size());
                for (BlockEntity host : hosts) {
                    if (!isOpening(player, menu, level, playerId)) return;
                    Member member = enrollMember(host);
                    if (member == null) return;
                    members.add(member);
                }
                if (!isOpening(player, menu, level, playerId)) return;
                var confirmed = ContainerContexts.resolveDemandMenu(player, menu, false);
                if (confirmed == null || !sameHosts(hosts, confirmed.blockEntities())) return;
                entry = new Entry(new Registration(members, false, false));
                if (!entry.anchor().equals(anchor) || !matches(level, entry, hosts)) return;
                rememberBindings(level, entry, hosts);
            }
            if (!isCurrentBucket(level, bucket) || bucket.entries().get(anchor) != previous
                    || !isOpening(player, menu, level, playerId)) return;
            if (entry != previous) {
                if (previous != null) discard(bucket, previous);
                bucket.entries().put(anchor, entry);
            }
            entry.viewers++;
            views.put(playerId, new View(level, menu, UUID.randomUUID(), bucket, entry));
        } catch (RuntimeException e) {
            FailureThrottle.report("on_demand_menu|" + playerId, e);
        }
    }

    private boolean isOpening(ServerPlayer player, AbstractContainerMenu menu, ServerLevel level, UUID playerId) {
        return player.containerMenu == menu && player.serverLevel() == level && !views.containsKey(playerId);
    }

    private static boolean sameHosts(List<BlockEntity> expected, List<BlockEntity> current) {
        if (expected.size() != current.size()) return false;
        for (int i = 0; i < expected.size(); i++) {
            if (expected.get(i) != current.get(i)) return false;
        }
        return true;
    }

    public void close(ServerPlayer player, @Nullable AbstractContainerMenu menu) {
        View view = views.get(player.getUUID());
        if (view == null || (menu != null && view.menu() != menu)) return;
        views.remove(player.getUUID());
        // 最后一次放入可能与关箱同拍；由下一次成功处理决定是否退出。
        view.entry().viewers--;
    }

    public static boolean hasPinSession(ServerPlayer player, int menuId) {
        return getInstance().currentPinView(player, menuId) != null;
    }

    @Nullable
    public static PinState queryPin(ServerPlayer player, int menuId) {
        return getInstance().handlePin(player, menuId, null, false);
    }

    @Nullable
    public static PinState setPin(ServerPlayer player, int menuId, UUID token, boolean pinned) {
        return getInstance().handlePin(player, menuId, token, pinned);
    }

    @Nullable
    private View currentPinView(ServerPlayer player, int menuId) {
        View view = views.get(player.getUUID());
        return view != null && view.menu() == player.containerMenu && view.menu().containerId == menuId
                && view.level() == player.serverLevel() ? view : null;
    }

    @Nullable
    PinState handlePin(ServerPlayer player, int menuId, @Nullable UUID token, boolean pinned) {
        UUID playerId = player.getUUID();
        View view = currentPinView(player, menuId);
        if (view == null || (token != null && !view.token().equals(token))) return null;
        try {
            var resolved = ContainerContexts.resolveDemandMenu(player, view.menu());
            if (resolved == null || !matches(view.level(), view.entry(), resolved.blockEntities())
                    || currentPinView(player, menuId) != view || !isCurrent(view.level(), view.bucket(), view.entry())) return null;
            Entry entry = view.entry();
            if (token != null && resolved.mayPin() && entry.pinned != pinned) {
                entry.pinned = pinned;
                save(view.bucket(), entry);
            }
            return new PinState(view.token(), entry.pinned, resolved.mayPin());
        } catch (RuntimeException e) {
            FailureThrottle.report("on_demand_menu|" + playerId, e);
            return null;
        }
    }

    /** 仅遍历登记桶。能力回调可能卸载区块或重建条目，提交结果前需再次确认。 */
    public void tick(ServerLevel level, IdentityHashMap<IItemHandler, Boolean> processedHandlers,
                     Set<String> processedKeys) {
        WorldEntries state = worlds.get(level.dimension());
        if (state == null) return;
        for (ChunkPos pos : List.copyOf(state.pendingRestores)) {
            LevelChunk chunk = chunkNow(level, pos);
            if (chunk != null) restore(state, chunk);
        }
        for (Bucket bucket : List.copyOf(state.loaded.values())) {
            for (Entry entry : List.copyOf(bucket.entries().values())) {
                if (!isCurrent(level, bucket, entry)) continue;
                try {
                    tickEntry(level, bucket, entry, processedHandlers, processedKeys);
                } catch (RuntimeException e) {
                    FailureThrottle.report(level.dimension().location() + "|" + entry.anchor().toShortString(), e);
                }
            }
            if (bucket.entries().isEmpty()) state.loaded.remove(bucket.chunk().getPos(), bucket);
        }
    }

    private void tickEntry(ServerLevel level, Bucket bucket, Entry entry,
                           IdentityHashMap<IItemHandler, Boolean> processedHandlers, Set<String> processedKeys) {
        BlockPos tickPos = null;
        for (BlockPos pos : entry.positions) {
            if (level.getChunkSource().isPositionTicking(new ChunkPos(pos).toLong())) {
                tickPos = pos;
                break;
            }
        }
        if (tickPos == null) return;

        List<BlockEntity> hosts = new ArrayList<>(entry.members.size());
        for (BlockPos pos : entry.positions) {
            var memberPos = new ChunkPos(pos);
            LevelChunk chunk = chunkNow(level, memberPos);
            if (chunk == null) return;
            BlockEntity host = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
            if (host == null && !level.getChunkSource().isPositionTicking(memberPos.toLong())) return;
            hosts.add(host);
        }
        List<BlockPos> halves = DoubleChestPositions.find(level, tickPos);
        boolean sameShape = halves.isEmpty() ? entry.positions.size() == 1 : entry.positions.equals(halves);
        if (!isCurrent(level, bucket, entry)) return;
        if (!sameShape || !matches(level, entry, hosts)) {
            discard(bucket, entry);
            return;
        }
        rememberBindings(level, entry, hosts);
        for (BlockEntity host : hosts) {
            if (host instanceof RandomizableContainer rc && rc.getLootTable() != null) return;
        }
        if (!isCurrent(level, bucket, entry)) return;

        var result = ContainerLivingItemHandler.processRegisteredAt(level, tickPos, hosts, processedHandlers, processedKeys);
        if (result == ContainerLivingItemHandler.WorkResult.UNCONFIRMED || !isCurrent(level, bucket, entry)) return;
        boolean working = result == ContainerLivingItemHandler.WorkResult.WORKING;
        if (entry.working != working) {
            entry.working = working;
            save(bucket, entry);
        }
        if (!working && !entry.pinned && entry.viewers == 0) bucket.entries().remove(entry.anchor(), entry);
    }

    private boolean isCurrent(ServerLevel level, Bucket bucket, Entry entry) {
        return isCurrentBucket(level, bucket) && bucket.entries().get(entry.anchor()) == entry;
    }

    private boolean isCurrentBucket(ServerLevel level, Bucket bucket) {
        WorldEntries state = worlds.get(level.dimension());
        return state != null && state.loaded.get(bucket.chunk().getPos()) == bucket
            && chunkNow(level, bucket.chunk().getPos()) == bucket.chunk();
    }

    private void discard(Bucket bucket, Entry entry) {
        if (!bucket.entries().remove(entry.anchor(), entry)) return;
        views.values().removeIf(view -> view.entry() == entry);
        writeRegistration(bucket.chunk(), entry.anchor(), null);
    }

    @Nullable
    private Member enrollMember(BlockEntity host) {
        AttachmentType<UUID> type = hostIds.get();
        UUID id = host.getExistingDataOrNull(type);
        if (id == null) {
            // 先安装 UUID，再通知邻居；重入查看必须读到同一个身份。
            id = host.getData(type);
            host.setChanged();
        }
        return NO_HOST_ID.equals(id) ? null : new Member(host.getBlockPos(), id);
    }

    private boolean matches(ServerLevel level, Entry entry, List<BlockEntity> hosts) {
        if (hosts.size() != entry.members.size()) return false;
        for (int i = 0; i < hosts.size(); i++) {
            BlockEntity host = hosts.get(i);
            Member member = entry.members.get(i);
            if (host == null || host.isRemoved() || host.getLevel() != level || !host.getBlockPos().equals(member.pos())
                    || !member.id().equals(host.getExistingDataOrNull(hostIds.get()))) return false;
            if (!entry.bindings.isEmpty()) {
                Binding binding = entry.bindings.get(i);
                if (binding.chunk().get() == chunkNow(level, new ChunkPos(member.pos())) && binding.host().get() != host) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void rememberBindings(ServerLevel level, Entry entry, List<BlockEntity> hosts) {
        for (int i = 0; i < hosts.size(); i++) {
            if (entry.bindings.isEmpty() || entry.bindings.get(i).host().get() != hosts.get(i)) {
                entry.bindings = hosts.stream().map(host -> new Binding(
                    new WeakReference<>(chunkNow(level, new ChunkPos(host.getBlockPos()))), new WeakReference<>(host))).toList();
                return;
            }
        }
    }

    private Bucket restore(WorldEntries state, LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        state.pendingRestores.remove(pos);
        Bucket current = state.loaded.get(pos);
        if (current != null && current.chunk() == chunk) return current;
        Bucket bucket = new Bucket(chunk, new HashMap<>());
        var probes = state.pendingProbes.remove(pos);
        for (Registration registration : stored(chunk)) addRecord(bucket, registration);
        if (probes != null) for (Registration registration : probes) addRecord(bucket, registration);
        state.loaded.put(pos, bucket);
        return bucket;
    }

    private static void addRecord(Bucket bucket, Registration registration) {
        var members = registration.members();
        if (members.isEmpty() || members.size() > 2) return;
        BlockPos anchor = members.getFirst().pos();
        if (!new ChunkPos(anchor).equals(bucket.chunk().getPos())) return;
        bucket.entries().putIfAbsent(anchor, new Entry(registration));
    }

    private void save(Bucket bucket, Entry entry) {
        writeRegistration(bucket.chunk(), entry.anchor(), entry.working || entry.pinned ? entry.registration() : null);
    }

    private void writeRegistration(LevelChunk chunk, BlockPos anchor, @Nullable Registration registration) {
        List<Registration> previous = stored(chunk);
        List<Registration> updated = new ArrayList<>(previous);
        updated.removeIf(candidate -> !candidate.members().isEmpty() && candidate.members().getFirst().pos().equals(anchor));
        if (registration != null) updated.add(registration);
        if (updated.equals(previous)) return;
        if (updated.isEmpty()) {
            chunk.removeData(registrations.get());
        } else {
            chunk.setData(registrations.get(), List.copyOf(updated));
        }
    }

    private List<Registration> stored(ChunkAccess chunk) {
        var records = chunk.getExistingDataOrNull(registrations.get());
        return records == null ? List.of() : records;
    }

    @Nullable
    private static LevelChunk chunkNow(ServerLevel level, ChunkPos pos) {
        return level.getChunkSource().getChunkNow(pos.x, pos.z);
    }
}

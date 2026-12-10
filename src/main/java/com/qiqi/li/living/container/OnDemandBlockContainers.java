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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/** 按需方块容器的登记与派发。所有访问均在服务端；不获取区块票据。 */
public final class OnDemandBlockContainers {
    private static final UUID NO_HOST_ID = new UUID(0L, 0L);
    /** 连续失败上限；达到后停试，保留仍有效 / 仍有工作 / 仍 pin 的登记。 */
    private static final int MAX_FAILURES = 8;
    /** 每次失败后的等待 tick（第 8 次失败后停试，故只有 7 个间隔）。 */
    private static final long[] BACKOFF_TICKS = {4L, 8L, 16L, 32L, 64L, 64L, 64L};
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
    public record Registration(List<Member> members, boolean passiveScan, boolean working) {
        public static final Codec<Registration> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Member.CODEC.listOf().fieldOf("members").forGetter(Registration::members),
            // ⚠️ 存档键沿用 "pinned"（旧名），不随字段改名：老存档里的登记要能继续读出来。
            Codec.BOOL.optionalFieldOf("pinned", false).forGetter(Registration::passiveScan),
            Codec.BOOL.optionalFieldOf("working", false).forGetter(Registration::working)
        ).apply(instance, Registration::new));

        public Registration {
            members = List.copyOf(members);
        }
    }

    private record Binding(WeakReference<LevelChunk> chunk, WeakReference<BlockEntity> host) {}

    private static final class Entry {
        final List<Member> members;
        final List<BlockPos> positions;
        boolean passiveScan;
        boolean working;
        int viewers;
        List<Binding> bindings = List.of();
        /** 连续失败次数与下次尝试 tick：只在内存，卸载重建后从零开始。 */
        int failures;
        long nextAttemptTick;
        /** 复位代次：查看变化 / 重绑 / 成功 / pin 切换都会递增，用来丢弃过期的派发结果。 */
        long generation;

        Entry(Registration registration) {
            members = registration.members();
            positions = members.stream().map(Member::pos).toList();
            passiveScan = registration.passiveScan();
            working = registration.working();
        }

        BlockPos anchor() {
            return positions.getFirst();
        }

        Registration registration() {
            return new Registration(members, passiveScan, working);
        }

        void resetFailures() {
            failures = 0;
            nextAttemptTick = 0L;
            generation++;
        }

        void recordFailure(long gameTime) {
            failures++;
            nextAttemptTick = failures >= MAX_FAILURES
                ? Long.MAX_VALUE : gameTime + BACKOFF_TICKS[failures - 1];
        }

        boolean coolingDown(long gameTime) {
            return nextAttemptTick > gameTime;
        }

        boolean stopped() {
            return nextAttemptTick == Long.MAX_VALUE;
        }
    }

    private record Bucket(LevelChunk chunk, Map<BlockPos, Entry> entries) {}

    private static final class WorldEntries {
        final Map<ChunkPos, Bucket> loaded = new HashMap<>();
        final Set<ChunkPos> pendingRestores = new HashSet<>();
        final Map<ChunkPos, List<Registration>> pendingProbes = new HashMap<>();
    }

    private record View(ServerLevel level, AbstractContainerMenu menu, Bucket bucket, Entry entry) {}

    private final Map<ResourceKey<Level>, WorldEntries> worlds = new HashMap<>();
    private final Map<UUID, View> views = new HashMap<>();
    /** 快捷键 toggle 的限频：玩家 → 上次成功处理的 gameTime。 */
    private final Map<UUID, Long> lastPassiveScanAt = new HashMap<>();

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

    /** 当前维度已加载的按需登记条目数（含退避 / 停试；不含待恢复 / 未加载探针）。命令诊断用。 */
    static int loadedEntryCount(ServerLevel level) {
        if (instance == null) return 0;
        WorldEntries state = instance.worlds.get(level.dimension());
        if (state == null) return 0;
        int count = 0;
        for (Bucket bucket : state.loaded.values()) {
            count += bucket.entries().size();
        }
        return count;
    }

    void clear() {
        views.clear();
        worlds.clear();
        lastPassiveScanAt.clear();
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
            .filter(entry -> !entry.passiveScan && !entry.working).map(Entry::registration).toList();
        if (!probes.isEmpty()) state.pendingProbes.put(pos, probes);
    }

    public void onLevelUnload(ServerLevel level) {
        worlds.remove(level.dimension());
        views.values().removeIf(view -> view.level() == level);
    }

    public void open(ServerPlayer player, AbstractContainerMenu menu) {
        if (menu == null || player.containerMenu != menu) return;
        if (player.isSpectator()) return;   // 旁观只读：不登记、不写宿主 UUID
        ServerLevel level = player.serverLevel();
        UUID playerId = player.getUUID();
        close(player, null);
        try {
            var resolved = ContainerContexts.resolveDemandMenu(player, menu);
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
                var confirmed = ContainerContexts.resolveDemandMenu(player, menu);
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
            entry.resetFailures();
            views.put(playerId, new View(level, menu, bucket, entry));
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
        view.entry().resetFailures();
    }

    /**
     * 快捷键入口：用服务端准心射线捕获方块容器，切换「被动扫描」。
     *
     * <p>客户端只发请求、不发坐标；射线、能力面、交互距离全部在服务端判定。</p>
     */
    public static void togglePassiveScanLookedAt(ServerPlayer player) {
        getInstance().togglePassiveScanLookedAtInternal(player);
    }

    private void togglePassiveScanLookedAtInternal(ServerPlayer player) {
        if (player.isSpectator()) {
            message(player, "message.livingitem.passive_scan.not_allowed");
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        Long last = lastPassiveScanAt.get(player.getUUID());
        if (last != null && now - last < 5) return;   // 连按限频
        lastPassiveScanAt.put(player.getUUID(), now);

        BlockHitResult hit = lookedAtBlock(player);
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
            message(player, "message.livingitem.passive_scan.none");
            return;
        }
        BlockPos pos = hit.getBlockPos();
        if (level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) == null) {
            message(player, "message.livingitem.passive_scan.not_container");
            return;
        }
        if (!player.canInteractWithBlock(pos, 1.0) || !level.mayInteract(player, pos)) {
            message(player, "message.livingitem.passive_scan.not_allowed");
            return;
        }
        Boolean passiveScan = togglePassiveScanAt(level, pos);
        if (passiveScan == null) {
            message(player, "message.livingitem.passive_scan.not_container");
            return;
        }
        player.displayClientMessage(Component.translatable(
            passiveScan ? "message.livingitem.passive_scan.on" : "message.livingitem.passive_scan.off",
            level.getBlockState(pos).getBlock().getName()), true);
    }

    /** 服务端准心射线；null = 射线未命中方块。 */
    @Nullable
    public static BlockHitResult lookedAtBlock(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
        return player.serverLevel().clip(new ClipContext(eye, end,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }

    /** 准心方块是否处于被动扫描；无登记 / 未加载 / 非容器均返回 false。只读，不写附件。 */
    public static boolean isLookingAtPassiveScan(ServerPlayer player) {
        return getInstance().isLookingAtPassiveScanInternal(player);
    }

    /** 包级可见供单测直接驱动，避免静态实例与测试实例不一致。 */
    boolean isLookingAtPassiveScanInternal(ServerPlayer player) {
        BlockHitResult hit = lookedAtBlock(player);
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) return false;
        BlockPos hitPos = hit.getBlockPos();
        ServerLevel level = player.serverLevel();
        if (!level.hasChunkAt(hitPos)
                || level.getCapability(Capabilities.ItemHandler.BLOCK, hitPos, null) == null) return false;
        List<BlockPos> halves = DoubleChestPositions.find(level, hitPos);
        BlockPos anchor = halves.isEmpty() ? hitPos : halves.getFirst();
        if (!level.hasChunkAt(anchor)) return false;
        LevelChunk chunk = chunkNow(level, new ChunkPos(anchor));
        if (chunk == null) return false;
        WorldEntries state = worlds.get(level.dimension());
        if (state == null) return false;
        Bucket bucket = state.loaded.get(chunk.getPos());
        Entry entry = bucket == null ? null : bucket.entries().get(anchor);
        return entry != null && entry.passiveScan;
    }

    /**
     * 切换一个方块容器的被动扫描；返回新状态，无法作为方块容器登记时返回 {@code null}。
     *
     * <p>包级可见供单测直接驱动（射线本身靠游戏内验证）。</p>
     */
    @Nullable
    Boolean togglePassiveScanAt(ServerLevel level, BlockPos hitPos) {
        List<BlockPos> halves = DoubleChestPositions.find(level, hitPos);
        List<BlockPos> positions = halves.isEmpty() ? List.of(hitPos) : halves;
        List<BlockEntity> hosts = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            if (!level.hasChunkAt(pos)) return null;   // 不强加载区块
            BlockEntity host = level.getBlockEntity(pos);
            if (host == null || host.isRemoved() || host.getLevel() != level) return null;
            if (level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) == null) return null;
            hosts.add(host);
        }
        BlockPos anchor = positions.getFirst();
        LevelChunk chunk = chunkNow(level, new ChunkPos(anchor));
        if (chunk == null) return null;
        WorldEntries state = worlds.computeIfAbsent(level.dimension(), key -> new WorldEntries());
        Bucket bucket = restore(state, chunk);
        Entry entry = bucket.entries().get(anchor);
        if (entry == null || !matches(level, entry, hosts)) {
            if (entry != null) discard(bucket, entry);
            List<Member> members = new ArrayList<>(hosts.size());
            for (BlockEntity host : hosts) {
                Member member = enrollMember(host);
                if (member == null) return null;
                members.add(member);
            }
            entry = new Entry(new Registration(members, true, false));
            rememberBindings(level, entry, hosts);
            bucket.entries().put(anchor, entry);
            save(bucket, entry);
            return true;
        }
        entry.passiveScan = !entry.passiveScan;
        entry.resetFailures();
        save(bucket, entry);
        if (!entry.passiveScan && !entry.working && entry.viewers == 0) {
            bucket.entries().remove(anchor, entry);
            writeRegistration(chunk, anchor, null);
        }
        return entry.passiveScan;
    }

    private static void message(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(key), true);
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
        boolean rebound = rememberBindings(level, entry, hosts);
        for (BlockEntity host : hosts) {
            if (host instanceof RandomizableContainer rc && rc.getLootTable() != null) return;
        }
        if (!isCurrent(level, bucket, entry)) return;

        long gameTime = level.getGameTime();
        if (rebound) entry.resetFailures();
        // 冷却 / 停试：只做了上面的轻量身份校验，不查能力、不读槽。
        if (entry.coolingDown(gameTime)) return;

        long generation = entry.generation;
        ContainerLivingItemHandler.WorkResult result;
        try {
            result = ContainerLivingItemHandler.processRegisteredAt(level, tickPos, hosts, processedHandlers, processedKeys);
        } catch (RuntimeException e) {
            FailureThrottle.report("on_demand|" + tickPos.toShortString(), e);
            result = ContainerLivingItemHandler.WorkResult.FAILED;
        }
        // 派发期间可能发生查看 / 重绑 / pin 变化：过期结果不能覆盖复位。
        if (!isCurrent(level, bucket, entry) || entry.generation != generation) return;

        switch (result) {
            case WORKING -> {
                entry.resetFailures();
                updateWorking(bucket, entry, true);
            }
            case SETTLED -> {
                entry.resetFailures();
                updateWorking(bucket, entry, false);
                if (!entry.working && !entry.passiveScan && entry.viewers == 0) {
                    bucket.entries().remove(entry.anchor(), entry);
                }
            }
            case RECHECK -> entry.resetFailures();
            case UNCONFIRMED -> {
                // 正常跳过 / 本拍过期：不计失败、不清零、不写 working、不退场。
            }
            case UNAVAILABLE, FAILED -> {
                entry.recordFailure(gameTime);
                // 停试后无人查看、没有已确认工作、也没 pin ⇒ 不再保留这条无效登记。
                if (entry.stopped() && !entry.passiveScan && !entry.working && entry.viewers == 0) {
                    discard(bucket, entry);
                }
            }
        }
    }

    private void updateWorking(Bucket bucket, Entry entry, boolean working) {
        if (entry.working != working) {
            entry.working = working;
            save(bucket, entry);
        }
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

    /** @return 是否发生了重新绑定（宿主实例换了 / 首次绑定）。 */
    private static boolean rememberBindings(ServerLevel level, Entry entry, List<BlockEntity> hosts) {
        for (int i = 0; i < hosts.size(); i++) {
            if (entry.bindings.isEmpty() || entry.bindings.get(i).host().get() != hosts.get(i)) {
                entry.bindings = hosts.stream().map(host -> new Binding(
                    new WeakReference<>(chunkNow(level, new ChunkPos(host.getBlockPos()))), new WeakReference<>(host))).toList();
                return true;
            }
        }
        return false;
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
        writeRegistration(bucket.chunk(), entry.anchor(), entry.working || entry.passiveScan ? entry.registration() : null);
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

package com.qiqi.li.living.domain.tnt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import com.mojang.datafixers.util.Pair;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.config.GameplayConfig;
import com.qiqi.li.living.container.PendingBlockEntityAccess;
import com.qiqi.li.living.perf.PerfMetrics;
import com.qiqi.li.living.util.FailureThrottle;
import it.unimi.dsi.fastutil.shorts.ShortOpenHashSet;
import it.unimi.dsi.fastutil.shorts.ShortSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import com.qiqi.li.living.container.ContainerContext;

/*
 * ╔══════════════════════════════════════════════════════════════╗
 * ║                    活TNT爆炸组件                            ║
 * ║              ExplosionComponent 全景图                      ║
 * ╠══════════════════════════════════════════════════════════════╣
 * ║                                                            ║
 * ║  整个文件只做一件事：让容器里的活TNT爆炸。                    ║
 * ║                                                            ║
 * ║  ┌─────────────┐                                           ║
 * ║  │ 1. 引信倒计时 │  tick() 每帧检查，倒计时归零才爆炸        ║
 * ║  └──────┬──────┘                                           ║
 * ║         ▼                                                  ║
 * ║  ┌─────────────┐                                           ║
 * ║  │ 2. 点燃入口   │  ignite() 统计TNT数量、算半径、清空物品   ║
 * ║  └──────┬──────┘                                           ║
 * ║         ▼                                                  ║
 * ║  ┌──────────────────────────────┐                          ║
 * ║  │ 3. 立即部分（本 tick 做完）    │  声光 + 实体伤害          ║
 * ║  └──────┬───────────────────────┘                          ║
 * ║         ▼                                                  ║
 * ║  ┌──────────────────────────────┐                          ║
 * ║  │ 4. 方块破坏 → 交给待炸账本     │  ExplosionLedger.schedule ║
 * ║  │    · 已加载区块 → 分帧应用     │  每 tick 32 个区块        ║
 * ║  │    · 未加载区块 → 等它自然加载 │  原版"世界只在观测处演化" ║
 * ║  └──────────────────────────────┘                          ║
 * ║                                                            ║
 * ║  ⚠️ 为什么破坏不在这里做完：                                  ║
 * ║  爆炸半径 = 4.0 × √TNT数，64 个 TNT 就跨 5×5 区块、           ║
 * ║  3456 个达 31×31 = 961 区块。其中一部分可能未加载 ——          ║
 * ║  当场去读会走 getChunk(requireChunk=true) ⇒ 强制加载          ║
 * ║  （单次 289 区块足迹 + 主线程阻塞 + 票据钉住）；              ║
 * ║  直接跳过又会让爆炸语义残缺。所以：按区块分帧 + 账本补齐。     ║
 * ║  详见 docs/system-design/living-item-infrastructure.md §3.2.2 ║
 * ║                                                            ║
 * ║  三种模式的区别只在"怎么破坏一个区块"：                       ║
 * ║  - NORMAL      当量 ≤ tnt.normal_max_tnt：逐个 setBlock，有掉落物  ║
 * ║  - HIGH_YIELD  ≤ tnt.high_yield_max_tnt：直接改 Section 数据，无掉落物 ║
 * ║  - SUPER       大于两项分界：整区块清空                        ║
 * ║                                                            ║
 * ║  ⚠️ 后两种直接改 Section 数据 ⇒ **绕过原版的方块变更回调**，   ║
 * ║  光照引擎不会自己更新 ⇒ 必须补 refreshLightAfterBulkEdit()。  ║
 * ║  （否则炸完坑里一片漆黑 —— 天光/方块光都还是炸之前的值）      ║
 * ║                                                            ║
 * ╚══════════════════════════════════════════════════════════════╝
 */

/**
 * 活 TNT 的爆炸组件 —— 容器里活 TNT 爆炸的唯一入口。
 *
 * <p>生命周期四段：引信倒计时（{@code tick()}）→ 点燃（{@link #ignite}，统计 TNT 数、算半径、清空物品、
 * 造成声光与实体伤害）→ 方块破坏交给 {@link ExplosionLedger} 按区块分帧推进（已加载区块每 tick 32 个，
 * 未加载区块等其自然加载，避免 {@code getChunk} 强制加载）。</p>
 *
 * <p>按 TNT 数量分三档破坏策略：{@code NORMAL}（当量 ≤ {@code tnt.normal_max_tnt}，逐个 {@code setBlock}，有掉落物）、
 * {@code HIGH_YIELD}（≤ {@code tnt.high_yield_max_tnt} 直接改 Section 数据，无掉落物）、
 * {@code SUPER}（超过两项分界，整区块清空）；后两档绕过原版方块变更回调，必须由
 * {@code refreshLightAfterBulkEdit} 补光照。</p>
 */
public class ExplosionComponent {

    public static final String ID = "explosion";

    /** 生产路径的基础半径；tooltip 遥测也用它算直径，保证与 ignite 同一份。 */
    static final float DEFAULT_BASE_RADIUS = 4.0f;
    private static final boolean DEFAULT_VANILLA_DROPS = true;

    /** 引信公式基数 = 原版 TNT 引信（{@code PrimedTnt.DEFAULT_FUSE_TIME}）。 */
    static final int BASE_FUSE_TICKS = 80;

    /** 引信公式系数：{@code fuse = 80 + 20·(√N − 1)}，N=1 时严格等于原版 80 tick。 */
    private static final double FUSE_SQRT_COEFFICIENT = 20.0;

    /**
     * 当量 → 破坏模式。**ignite 与 tooltip 遥测共用**，禁止另写一份判定。
     *
     * <p>分界来自 {@code tnt.normal_max_tnt} / {@code tnt.high_yield_max_tnt}（含上限值）；
     * 非法配置已在 {@link GameplayConfig} 加载时回退默认值。</p>
     *
     * @param totalTntCount 容器内活 TNT 总堆叠数
     */
    static ExplosionParams.Mode modeFor(long totalTntCount) {
        if (totalTntCount <= GameplayConfig.tntNormalMaxTnt()) return ExplosionParams.Mode.NORMAL;
        return totalTntCount <= GameplayConfig.tntHighYieldMaxTnt()
            ? ExplosionParams.Mode.HIGH_YIELD
            : ExplosionParams.Mode.SUPER;
    }

    /**
     * 当量是否超过最大爆炸当量上限（严格大于才超限；上限 0 = 不限）。
     * **ignite 与 tooltip 遥测共用**，保证「是否不炸」的提示与服务端判定同源。
     */
    static boolean exceedsExplosionLimit(long totalTntCount) {
        long limit = GameplayConfig.tntMaxExplosionTnt();
        return limit > 0L && totalTntCount > limit;
    }

    /**
     * 当量 → 爆炸半径（格）。**ignite 与 tooltip 的「爆炸直径」共用**。
     *
     * <p>{@code radius = baseRadius × √N}：与引信公式的 √N 同阶，等待时长与破坏范围同步增长。</p>
     *
     * @param totalTntCount 容器内活 TNT 总堆叠数
     * @param baseRadius    基础半径（生产路径恒为 {@link #DEFAULT_BASE_RADIUS}）
     */
    static double radiusFor(long totalTntCount, float baseRadius) {
        if (totalTntCount <= 0L) return 0.0;
        return baseRadius * Math.sqrt((double) totalTntCount);
    }

    /**
     * 当量 → 引信时长（tick）。**点火与 tooltip 的「预计引信」共用**。
     *
     * <p>{@code N=1} 时取 0 增量 ⇒ 严格等于原版 80 tick。无玩法上限，唯一约束是 int 装得下：
     * 用 double 计算再钳位，避免 {@code (int) Math.sqrt(N)} 先溢出。</p>
     *
     * <p>⚠️ {@code n ≤ 1} 一律返回 80：{@code √0 - 1} 会外推出 60，比原版还短 ——
     * 那是误用（调用方应保证 n &gt; 0），钳位只为不产生更短的反直觉结果。</p>
     *
     * @param totalTntCount 容器内活 TNT 总堆叠数（应 &gt; 0）
     */
    static int fuseTicksFor(long totalTntCount) {
        if (totalTntCount <= 1L) return BASE_FUSE_TICKS;
        double raw = BASE_FUSE_TICKS
            + FUSE_SQRT_COEFFICIENT * (Math.sqrt((double) totalTntCount) - 1.0);
        return raw >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) raw;
    }

    private static final Heightmap.Types[] RUNTIME_HEIGHTMAPS = {
        Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR,
        Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES
    };

    private ExplosionComponent() {}

    public static boolean startFuseOnStack(ItemStack tntStack) {
        return startFuseOnStack(tntStack, BASE_FUSE_TICKS);
    }

    /**
     * 按已知引信时长点火（打火石路径用）。
     *
     * <p>已点燃不重置 —— 与无参版同一守卫。</p>
     *
     * @param fuseDuration 引信时长（tick）；调用方按当量算出，见 {@link #fuseTicksFor}
     */
    public static boolean startFuseOnStack(ItemStack tntStack, int fuseDuration) {
        LivingTntData data = LivingTntData.of(tntStack);
        ExplosionData explosion = data.explosion();
        if (!explosion.ignited()) {
            explosion = explosion.ignite(fuseDuration);
            LivingTntData.set(tntStack, data.withExplosion(explosion));
        }
        return true;
    }

    public static boolean ignite(ContainerContext containerCtx, Level level) {
        return ignite(containerCtx, level, DEFAULT_BASE_RADIUS, DEFAULT_VANILLA_DROPS);
    }

    /** 容器内活 TNT 总数（long：槽数 × maxCount 实际不可回绕；供单测钉溢出）。 */
    static long countLivingTnt(ContainerContext containerCtx) {
        long total = 0;
        int containerSize = containerCtx.getSize();
        for (int i = 0; i < containerSize; i++) {
            ItemStack stack = containerCtx.getItem(i);
            if (!stack.isEmpty() && stack.is(Items.TNT) && LivingItemManager.isLivingItem(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 清空容器内全部活 TNT（计数成功后调用 —— 顺序不能反，见 ignite 内注释）。 */
    static void clearLivingTnt(ContainerContext containerCtx) {
        int containerSize = containerCtx.getSize();
        for (int i = 0; i < containerSize; i++) {
            ItemStack stack = containerCtx.getItem(i);
            if (!stack.isEmpty() && stack.is(Items.TNT) && LivingItemManager.isLivingItem(stack)) {
                containerCtx.setItem(i, ItemStack.EMPTY);
            }
        }
    }

    /**
     * 点燃：统计 TNT → 算半径 → 选模式 → 立即部分（声光 / 实体伤害）→ 方块破坏交给账本。
     *
     * <p>本方法<b>不读任何方块</b> —— 爆炸范围可能跨未加载区块，读它会强制加载。
     * 方块破坏由 {@link ExplosionLedger} 按区块分帧推进（已加载的）或等区块自然加载（未加载的）。</p>
     */
    public static boolean ignite(ContainerContext containerCtx, Level level, float baseRadius, boolean vanillaDrops) {
        // 分类统一走 ContainerAnchor（2026-10-23 普查：此处原是与另外三处重复的一份三选一）
        //
        // ⭐ 取「自己的锚点，没有就用**宿主**的」—— 这是唯一启用宿主继承的功能。
        // 为什么只有它：「物品在箱子里，就在箱子那里」是物理事实，而**爆炸点**用它是
        // 修复（本来就该炸）；工具/水车/信标用它会变成加强玩法（自动挖矿 / 随身发电 / 随身光环），
        // 那些必须逐个拍板，所以框架默认不把宿主锚点当自己的（见 ContainerContext#getHostAnchor）。
        // 自己的锚点优先；物品形态（活背包）借宿主锚点 —— **玩法开关，默认开**。
        // 关掉时没有可炸的位置 ⇒ 返回 false ⇒ 由调用方熄灭引信（见 LivingTntFunction）。
        com.qiqi.li.living.container.ContainerAnchor anchor = containerCtx.getAnchor();
        if (anchor == null && com.qiqi.li.living.config.GameplayConfig.tntUsesHostAnchor()) {
            anchor = containerCtx.getHostAnchor();
        }
        Vec3 center;

        if (anchor instanceof com.qiqi.li.living.container.ContainerAnchor.AtBlock block) {
            BlockPos pos = block.pos();
            center = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        } else if (anchor instanceof com.qiqi.li.living.container.ContainerAnchor.AtPlayer at) {
            center = at.player().position();
        } else if (anchor instanceof com.qiqi.li.living.container.ContainerAnchor.AtEntity entityAnchor) {
            // 船 / 矿车 / 掉落物：炸在实体位置（"炸在原地"）。碰撞箱中心留待有需要时再细化。
            center = entityAnchor.entity().position();
        } else {
            // 真没有锚点（物品形态且宿主未知 —— 只可能出现在 GUI 反查路径构造的 ctx，
            // 它不进 tick）。返回 false ⇒ 调用方**熄灭**引信（reset），不留待爆态。
            return false;
        }

        // ⚠️ 先统计后清空（2026-10-27 审查 P2-1，TODO 挂账 S1）：计数与清空曾在同一循环，
        // int 求和回绕成负 ⇒ 早退时物品已全部清空 ⇒ TNT 凭空消失、零爆炸、零日志（I-C6）。
        // long 上限 = 槽数 × maxCount，实际不可回绕；<=0 哨兵留给防御路径并留痕。
        long totalTntCount = countLivingTnt(containerCtx);
        if (totalTntCount <= 0) {
            com.qiqi.li.logging.ModLog.CONTAINER.warn(
                "[活TNT] TNT 计数异常（应为正数），放弃爆炸且保留物品：count={}", totalTntCount);
            return false;
        }
        if (!(level instanceof ServerLevel serverLevel)) return false;

        // 超过最大爆炸当量上限：在爆炸瞬间拦截，走调用方现有熄灭路径并保留全部物品。
        // 不做点火入口预检（用户 2026-12-30 定案）：红石常亮时下一 tick 会重新点火。
        if (exceedsExplosionLimit(totalTntCount)) {
            FailureThrottle.warn("warn.tnt.over_limit",
                "[活TNT] 当量超过最大爆炸当量上限，取消爆炸且保留物品：count={}, max={}",
                totalTntCount, GameplayConfig.tntMaxExplosionTnt());
            return false;
        }

        double radius = radiusFor(totalTntCount, baseRadius);
        ExplosionParams.Mode mode = modeFor(totalTntCount);
        ExplosionParams params;
        try {
            params = new ExplosionParams(center.x, center.y, center.z, radius, mode, vanillaDrops);
            if (!mode.usesEpochLedger()) params.validateBitmapLayout();
        } catch (IllegalArgumentException | ArithmeticException ex) {
            com.qiqi.li.logging.ModLog.CONTAINER.warn(
                "[活TNT] 爆炸参数不可用，放弃爆炸且保留物品：radius={}，原因={}", radius, ex.getMessage());
            return false;
        }
        clearLivingTnt(containerCtx);

        com.qiqi.li.logging.ModLog.CONTAINER.info(
            "爆炸触发: TNT数量={}, radius={}, 位置=({},{},{}), 模式={}, 掉落模式={}",
            totalTntCount, String.format("%.1f", radius), center.x, center.y, center.z,
            mode, vanillaDrops ? "原版衰减" : "100%掉落");

        // ── 立即部分：声光 + 实体伤害（都不碰方块）──
        playExplosionEffects(serverLevel, center, radius);
        applyExplosionDamage(serverLevel, center.x, center.y, center.z, radius);

        // ── 方块破坏：登记进账本，按区块分帧执行 ──
        if (!ExplosionLedger.schedule(serverLevel, params) && !mode.usesEpochLedger()) {
            // 普通档保持已加载部分降级；SUPER 降级由账本按同一预算执行。
            applyToLoadedChunks(serverLevel, params);
        }
        return true;
    }

    /**
     * 降级路径：只处理**当前已加载**的受影响区块（账本满时使用）。
     *
     * <p>与账本的差别只有一处：未加载区块不是"等它自然加载时补上"，而是**直接放弃**。
     * 用 {@code getChunkNow} 而非 {@code getChunk} —— 降级不等于可以强制加载区块。</p>
     */
    private static void applyToLoadedChunks(ServerLevel level, ExplosionParams params) {
        for (int bit = 0; bit < params.chunkCount(); bit++) {
            ChunkPos cp = params.chunkAt(bit);
            if (!params.affects(cp)) continue;
            LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x, cp.z);
            if (chunk == null) continue;
            applyToChunk(level, params, chunk);
        }
    }

    /** 爆炸瞬间的声光 —— 立即播放，让玩家先感知到爆炸，破坏随后分帧出现。 */
    private static void playExplosionEffects(ServerLevel level, Vec3 center, double radius) {
        float volume = (float) Math.min(4.0D, radius);
        level.playSound(null, center.x, center.y, center.z,
            SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, volume,
            (1.0f + (level.random.nextFloat() - level.random.nextFloat()) * 0.2f) * 0.7f);

        if (radius >= 2.0F) {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        } else {
            level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        }
    }

    // ══════════════════════════════════════════════
    //  实体伤害（三模式共用，爆炸瞬间立即生效）
    // ══════════════════════════════════════════════
    //   1. 在爆炸半径范围内搜索所有实体
    //   2. 离爆炸中心越近，伤害越高
    //   3. 顺便给实体一个击退效果
    //
    // 伤害公式（和原版一样）：
    //   impact = 1 - (距离 / 半径)
    //   damage = (impact² + impact)/2 × 7 × 半径 + 1

    static void applyExplosionDamage(ServerLevel level, double centerX, double centerY,
                                              double centerZ, double radius) {
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof ItemEntity) continue;

            double dx = entity.getX() - centerX;
            double dy = entity.getY() - centerY;
            double dz = entity.getZ() - centerZ;
            double dist = Math.hypot(Math.hypot(dx, dz), dy);
            if (!Double.isFinite(dist) || dist > radius) continue;

            double impact = 1.0 - dist / radius;
            double rawDamage = (impact * impact + impact) / 2.0 * 7.0 * radius + 1.0;
            float damage = rawDamage >= Float.MAX_VALUE || !Double.isFinite(rawDamage)
                ? Float.MAX_VALUE : (float) rawDamage;

            if (damage > 0 && entity instanceof LivingEntity living) {
                // ⚠️ 无归因爆炸（2026-10-27 审查 P3）：曾传 (entity, entity) —— causedBy 是
                // 受害者本人 ⇒ 死亡消息 / killed_by_entity 类战利品条件把爆炸记在受害者头上。
                // ignite 链路没有 igniter 概念，先传 null（原版语义允许）消除错误归因。
                DamageSource explosionSource = level.damageSources().explosion(null, null);
                living.hurt(explosionSource, damage);
            }

            if (dist > 0.0) {
                double knockback = impact * 2.0;
                entity.setDeltaMovement(
                    entity.getDeltaMovement().add(
                        dx / dist * knockback,
                        dy / dist * knockback + 0.5 * impact,
                        dz / dist * knockback
                    )
                );
            }
        }
    }

    // ══════════════════════════════════════════════
    //  逐区块应用 —— 破坏的唯一入口
    // ══════════════════════════════════════════════
    //
    // 立即阶段（账本 flush）与延迟阶段（区块自然加载后）都走这里，
    // 保证「同一场爆炸，无论区块什么时候加载，破坏结果一致」。
    // 三档差异收敛为「破坏策略 + 统一 raw 收尾」：策略只改本区块并返回改动摘要，
    // raw 写之后必须恢复的不变量（高度图 / 同步 / 光照）由 finishRawChunkEdit 一处执行。

    /** 逐格判据 —— 只回答"这一格炸不炸"，不做收集与写入。 */
    @FunctionalInterface
    private interface BlockRule {
        boolean destroys(ServerLevel level, ExplosionParams p, BlockPos pos, BlockState state,
                         FluidState fluid, double dist, double distSq, float effectiveResistance);
    }

    /** 破坏策略 —— 三档各一个实例；NORMAL 返回 {@link ChunkEdit#NONE}（原版回调已自行收尾）。 */
    @FunctionalInterface
    private interface ChunkDestruction {
        ChunkEdit destroy(ServerLevel level, ExplosionParams params, LevelChunk chunk);
    }

    /**
     * raw 写改动摘要。策略只报告"改了什么"，收尾由 {@link #finishRawChunkEdit} 统一执行。
     *
     * <p>{@link #NONE} 是哨兵实例（按引用比较）：表示不需要 raw 收尾，不要另建等价空对象。</p>
     *
     * @param contentChanged              方块内容是否被改动（决定是否发包与刷光）
     * @param pendingBlockEntitiesCleared 删除的 packed 方块实体 NBT 条数（SUPER 元数据指标）
     * @param changedColumns              HIGH_YIELD 实际删除的列（{@code x + z*16}）；无逐列修复时为 null
     * @param resetAllHeightmaps          SUPER 四图整体清零；否则按 {@code changedColumns} 逐列修复
     * @param removedLightSources         被炸掉的发光方块，供光照刷新显式减光
     * @param recordSuperStats            是否计入 SUPER 三态统计（仅 SUPER）
     */
    record ChunkEdit(boolean contentChanged, int pendingBlockEntitiesCleared,
                     boolean[] changedColumns, boolean resetAllHeightmaps,
                     List<BlockPos> removedLightSources, boolean recordSuperStats) {

        static final ChunkEdit NONE =
            new ChunkEdit(false, 0, null, false, List.of(), false);

        static ChunkEdit columns(boolean[] changedColumns, List<BlockPos> removedLightSources) {
            return new ChunkEdit(true, 0, changedColumns, false, removedLightSources, false);
        }

        /** SUPER：整区块清空；仍记录被炸掉的发光方块，供光照引擎显式减光。 */
        static ChunkEdit wholeChunk(boolean contentChanged, int pendingBlockEntitiesCleared,
                                    List<BlockPos> removedLightSources) {
            return new ChunkEdit(contentChanged, pendingBlockEntitiesCleared, null, true,
                removedLightSources, true);
        }
    }

    /**
     * 把这次爆炸作用于**指定区块**（调用方必须保证该区块已加载）。
     *
     * <p>包级可见：这是"破坏的唯一入口"，只应由 {@link ExplosionLedger} 调用
     * （通过 {@code ChunkApplier} seam）。不公开是为了让"绕过账本直接破坏"在编译期就做不到。</p>
     *
     * @param level  服务端世界
     * @param params 爆炸参数（含模式）
     * @param chunk  已加载的目标区块
     */
    static void applyToChunk(ServerLevel level, ExplosionParams params, LevelChunk chunk) {
        ChunkEdit edit = policyFor(params.mode()).destroy(level, params, chunk);
        if (edit != ChunkEdit.NONE) finishRawChunkEdit(level, chunk, edit);
    }

    private static ChunkDestruction policyFor(ExplosionParams.Mode mode) {
        return switch (mode) {
            case NORMAL -> ExplosionComponent::applyNormalToChunk;
            case HIGH_YIELD -> ExplosionComponent::applyHighYieldToChunk;
            case SUPER -> (level, params, chunk) -> deleteChunkContent(level, chunk);
        };
    }

    /**
     * raw 写后的统一收尾：高度图修复 → SUPER 三态统计 → no-op 判定 → 标脏与整区块包 → 光照刷新。
     *
     * <p>⚠️ 高度图修复必须早于发包；仅高度图/元数据变化仍要发包（跳过光照）；
     * 三态全无变化时不标脏、不发包、不刷光。</p>
     */
    private static void finishRawChunkEdit(ServerLevel level, LevelChunk chunk, ChunkEdit edit) {
        boolean heightmapChanged = false;
        if (edit.resetAllHeightmaps()) {
            heightmapChanged = resetHeightmaps(chunk);
        } else if (edit.changedColumns() != null) {
            updateHeightmaps(chunk, edit.changedColumns());
        }

        if (edit.recordSuperStats()) {
            PerfMetrics.recordSuperExplosion(edit.contentChanged(), heightmapChanged,
                edit.pendingBlockEntitiesCleared());
        }

        boolean metadataChanged = edit.pendingBlockEntitiesCleared() > 0;
        if (!edit.contentChanged() && !heightmapChanged && !metadataChanged) return;

        chunk.setUnsaved(true);
        // ⚠️ 顺序：先发方块/渲染同步，再补光照。
        // 方块同步是**用户直接看得见**的那件事；整区块包带的是刷新前的旧光照，
        // 光照任务算完后由 refreshLightAfterBulkEdit 补发 ClientboundLightUpdatePacket，
        // 不依赖原版 sectionLightChanged 自动发包，也不让光照等待挡住方块同步。
        notifyChunkClients(level, chunk.getPos(), chunk);
        if (!edit.contentChanged()) return;

        // 方块内容改变后补光照；仅高度图/元数据修复不重复触发区块光照重算。
        refreshLightAfterBulkEdit(level, chunk, edit.removedLightSources());
    }

    /**
     * 遍历「球体 ∩ 指定区块」的所有方块位置。
     *
     * <p>只走球体在该 (x,z) 列上的 y 跨度（{@code |dy| ≤ √(r²−dx²−dz²)}），
     * <b>不扫整列</b> —— 否则半径 235 时每个区块要多扫十几万格空气。</p>
     *
     * <p>方块破坏沿用整数格球体；中心按原版 {@code floor} 取所在方块，确保正负坐标镜像。
     * 半径边界仍使用 {@code ceil(radius)}，不改变正坐标既有方块集合。</p>
     */
    static void forEachBlockInChunk(ServerLevel level, ExplosionParams p, ChunkPos cp,
                                            Consumer<BlockPos.MutableBlockPos> action) {
        int cx = p.voxelCenterX();
        int cy = p.voxelCenterY();
        int cz = p.voxelCenterZ();
        int rInt = (int) Math.ceil(p.radius());
        double r2 = p.radius() * p.radius();

        int minX = (int) Math.max(cp.getMinBlockX(), Math.max(Integer.MIN_VALUE, (long) cx - rInt));
        int maxX = (int) Math.min(cp.getMaxBlockX(), Math.min(Integer.MAX_VALUE, (long) cx + rInt));
        int minZ = (int) Math.max(cp.getMinBlockZ(), Math.max(Integer.MIN_VALUE, (long) cz - rInt));
        int maxZ = (int) Math.min(cp.getMaxBlockZ(), Math.min(Integer.MAX_VALUE, (long) cz + rInt));

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            double dx = x - cx;
            for (int z = minZ; z <= maxZ; z++) {
                double dz = z - cz;
                double col2 = r2 - dx * dx - dz * dz;
                if (col2 < 0) continue;
                int half = (int) Math.floor(Math.sqrt(col2));
                int minY = Math.max(level.getMinBuildHeight(), cy - half);
                int maxY = Math.min(level.getMaxBuildHeight() - 1, cy + half);
                for (int y = minY; y <= maxY; y++) {
                    pos.set(x, y, z);
                    action.accept(pos);
                }
            }
        }
    }

    /**
     * 遍历「球体 ∩ 指定区块」中非空气的方块，按 {@link BlockRule} 判定，命中的交给 {@code hit}。
     *
     * <p>共享的是方块/流体读取与抗性取 max 的样板；判据公式与随机数调用次序由各自规则
     * 原样持有，不得因共用扫描而改变。</p>
     */
    private static void scanBlocks(ServerLevel level, ExplosionParams p, ChunkPos cp,
                                   BlockRule rule, BiConsumer<BlockPos, BlockState> hit) {
        int cx = p.voxelCenterX();
        int cy = p.voxelCenterY();
        int cz = p.voxelCenterZ();

        forEachBlockInChunk(level, p, cp, pos -> {
            double dx = pos.getX() - cx;
            double dy = pos.getY() - cy;
            double dz = pos.getZ() - cz;
            double distSq = dx * dx + dy * dy + dz * dz;

            BlockState state = level.getBlockState(pos);
            if (state.isAir()) return;

            FluidState fluidState = level.getFluidState(pos);
            float blockResistance = state.getExplosionResistance(level, pos, null);
            float fluidResistance = fluidState.getExplosionResistance();
            float effectiveResistance = Math.max(blockResistance, fluidResistance);
            double dist = Math.sqrt(distSq);

            if (!rule.destroys(level, p, pos, state, fluidState, dist, distSq, effectiveResistance)) return;
            hit.accept(pos, state);
        });
    }

    // ──────────────────────────────────────────────
    //  普通模式（默认 ≤64 TNT，分界见 tnt.normal_max_tnt）：逐个 setBlock，有掉落物
    // ──────────────────────────────────────────────
    // 掉落物有两种模式（由 vanillaDrops 控制）：
    //
    // ┌──────────────────────────────────────────────────────────────┐
    // │ 原版模式 (vanillaDrops=true)                                 │
    // │  调用 BlockState.onExplosionHit()，走原版完整掉落链路：       │
    // │   ① canDropFromExplosion() → 是否允许被爆炸掉落              │
    // │   ② getDrops(lootParams)   → 战利品表（含爆炸衰减）           │
    // │   ③ spawnAfterBreak()      → 额外物品（如萤石碎片）          │
    // │   ④ onBlockExploded()      → 通知方块被炸，然后 setBlock     │
    // │   ⑤ 掉落物合并             → 相邻物品自动合并（最多16个）     │
    // ├──────────────────────────────────────────────────────────────┤
    // │ 100%模式 (vanillaDrops=false)                                │
    // │  调用 Block.dropResources()：每个被炸方块 100% 掉落自身       │
    // └──────────────────────────────────────────────────────────────┘

    /** NORMAL 判据：单格随机衰减半径 + 抗性单次阈值；公式与随机调用次序必须保持原样。 */
    private static final BlockRule NORMAL_RULE =
        (level, p, pos, state, fluid, dist, distSq, effectiveResistance) -> {
            if (dist > p.radius()) return false;
            if (effectiveResistance >= 100.0F) return false;

            float effectiveRadius = (float) (p.radius() * (0.7F + level.random.nextFloat() * 0.6F));
            if (dist > effectiveRadius && effectiveResistance > 0.0F) return false;
            return true;
        };

    private static ChunkEdit applyNormalToChunk(ServerLevel level, ExplosionParams p, LevelChunk chunk) {
        List<BlockPos> blocksToBlow = new ArrayList<>();

        scanBlocks(level, p, chunk.getPos(), NORMAL_RULE, (pos, state) -> blocksToBlow.add(pos.immutable()));

        if (blocksToBlow.isEmpty()) return ChunkEdit.NONE;
        if (p.vanillaDrops()) {
            destroyBlocksWithVanillaDrops(level, blocksToBlow, (float) p.radius());
        } else {
            destroyBlocksWithFullDrops(level, blocksToBlow);
        }
        return ChunkEdit.NONE;
    }

    /**
     * 原版掉落模式 —— 完全复刻原版 {@code Explosion.finalizeExplosion()} 的掉落逻辑。
     *
     * <p>虚构一个 {@link Explosion} 对象只为提供 radius 与 BlockInteraction
     * （{@code onExplosionHit} 需要它们来判断衰减概率）。</p>
     */
    private static void destroyBlocksWithVanillaDrops(Level level, List<BlockPos> blocksToBlow, float radius) {
        Explosion fakeExplosion = new Explosion(
            level, null, 0, 0, 0, radius, false, Explosion.BlockInteraction.DESTROY_WITH_DECAY
        );

        List<Pair<ItemStack, BlockPos>> drops = new ArrayList<>();

        // 打乱顺序，和原版一样（影响掉落物合并的优先级）
        net.minecraft.Util.shuffle(blocksToBlow, level.random);

        for (BlockPos pos : blocksToBlow) {
            BlockState state = level.getBlockState(pos);
            state.onExplosionHit(level, pos, fakeExplosion, (stack, dropPos) ->
                mergeOrAppendDrop(drops, stack, dropPos));
        }

        for (Pair<ItemStack, BlockPos> pair : drops) {
            Block.popResource(level, pair.getSecond(), pair.getFirst());
        }
    }

    // 原版 Explosion.addOrAppendStack 的复刻：尝试合并同类掉落物（最多16个一组）
    private static void mergeOrAppendDrop(List<Pair<ItemStack, BlockPos>> drops,
                                           ItemStack stack, BlockPos pos) {
        for (int i = 0; i < drops.size(); i++) {
            Pair<ItemStack, BlockPos> existing = drops.get(i);
            ItemStack existingStack = existing.getFirst();
            if (ItemEntity.areMergable(existingStack, stack)) {
                drops.set(i, Pair.of(ItemEntity.merge(existingStack, stack, 16), existing.getSecond()));
                if (stack.isEmpty()) return;
            }
        }
        drops.add(Pair.of(stack, pos));
    }

    /** 100% 掉落模式：每个被炸方块直接 dropResources，然后 setBlock 为空气。 */
    private static void destroyBlocksWithFullDrops(Level level, List<BlockPos> blocksToBlow) {
        Set<LevelChunk> dirtyChunks = new HashSet<>();

        for (BlockPos pos : blocksToBlow) {
            BlockState state = level.getBlockState(pos);
            Block.dropResources(state, (ServerLevel) level, pos, level.getBlockEntity(pos));
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            dirtyChunks.add(level.getChunkAt(pos));
        }

        for (LevelChunk chunk : dirtyChunks) {
            chunk.setUnsaved(true);
        }
    }

    // ══════════════════════════════════════════════
    //  大当量模式（默认 >64 TNT，分界见 tnt.high_yield_max_tnt）：直接改 Section 数据
    // ══════════════════════════════════════════════
    //
    // 为什么不用普通模式？TNT 太多时方块太多：1728 个 TNT 半径 166，
    // 球体约 1900 万方块，逐个 setBlock() 会卡死。
    //
    // 思路：跳过原版所有回调，直接修改区块底层数据。分两阶段（按区块执行）：
    //   阶段1-收集：遍历「球体 ∩ 本区块」，把该炸的方块按 Section 分组
    //   阶段2-修改：按 Section 批量改成空气 + 通知客户端
    //
    // ┌──────────────────────────────────────────────┐
    // │ 什么是 Section？                               │
    // │ Minecraft 世界按 16×16×16 的立方体存储方块，   │
    // │ 这个立方体叫 Section（区块段）。一个 Chunk 在  │
    // │ 垂直方向叠了多个 Section。                    │
    // │ ⚠️ Section 的世界 Y ≠ 数组索引：               │
    // │    index = sectionY - chunk.getMinSection()    │
    // └──────────────────────────────────────────────┘

    /** HIGH_YIELD 判据：距离衰减能量与抗性比大小；公式必须保持原样。 */
    private static final BlockRule HIGH_YIELD_RULE =
        (level, p, pos, state, fluid, dist, distSq, effectiveResistance) -> {
            double r2 = p.radius() * p.radius();
            if (distSq > r2) return false;

            float power = (float) (p.radius() * (1.0 - dist / p.radius()) * 2.0);
            return power > effectiveResistance;
        };

    private static ChunkEdit applyHighYieldToChunk(ServerLevel level, ExplosionParams p, LevelChunk chunk) {
        // ── 阶段1：收集（只扫本区块）──
        Map<SectionPos, ShortSet> sectionUpdates = new HashMap<>();
        // 被炸掉的"发光方块"（火把/萤石/岩浆…）：光照引擎需要显式给它们减光，
        // 因为下面的 propagateLightSources 只负责"增光"。此处顺手记录，零额外扫描成本。
        List<BlockPos> removedLightSources = new ArrayList<>();

        scanBlocks(level, p, chunk.getPos(), HIGH_YIELD_RULE, (pos, state) -> {
            if (state.getLightEmission(level, pos) > 0) {
                removedLightSources.add(pos.immutable());
            }

            SectionPos sectionPos = SectionPos.of(pos);
            short packedPos = (short) (SectionPos.sectionRelative(pos.getX())
                | (SectionPos.sectionRelative(pos.getZ()) << 4)
                | (SectionPos.sectionRelative(pos.getY()) << 8));
            sectionUpdates.computeIfAbsent(sectionPos, k -> new ShortOpenHashSet()).add(packedPos);
        });

        if (sectionUpdates.isEmpty()) return ChunkEdit.NONE;

        // ── 阶段2：批量修改（收尾由 finishRawChunkEdit 统一执行）──
        // setBlockState 只改内存中的方块数据，不触发任何回调/光照更新/客户端同步
        BlockState airState = Blocks.AIR.defaultBlockState();
        int minSection = chunk.getMinSection();
        int sectionCount = chunk.getSectionsCount();
        boolean[] changedColumns = new boolean[256];
        Set<BlockPos> blockEntityPositions = chunk.getBlockEntitiesPos();

        for (var entry : sectionUpdates.entrySet()) {
            SectionPos sectionPos = entry.getKey();
            int sectionIndex = sectionPos.y() - minSection;
            if (sectionIndex < 0 || sectionIndex >= sectionCount) continue;
            LevelChunkSection section = chunk.getSection(sectionIndex);
            if (section == null) continue;
            boolean mayHavePoi = section.maybeHas(PoiTypes::hasPoi);

            for (short packedPos : entry.getValue()) {
                int localX = packedPos & 0xF;
                int localZ = (packedPos >> 4) & 0xF;
                int localY = (packedPos >> 8) & 0xF;
                BlockPos bePos = new BlockPos(
                    sectionPos.minBlockX() + localX,
                    sectionPos.minBlockY() + localY,
                    sectionPos.minBlockZ() + localZ);

                if (blockEntityPositions.contains(bePos)) removeBlockEntityData(chunk, bePos);
                BlockState oldState = section.setBlockState(localX, localY, localZ, airState, false);
                if (mayHavePoi) removePoiIfNeeded(level, bePos, oldState, airState);
                changedColumns[localX + localZ * 16] = true;
            }
        }

        return ChunkEdit.columns(changedColumns, removedLightSources);
    }

    // ══════════════════════════════════════════════
    //  超级爆炸模式（默认 >3456 TNT，分界见 tnt.high_yield_max_tnt）：整区块清空
    // ══════════════════════════════════════════════
    //
    // 默认超过 54×64 个 TNT 时启用。半径可达 235 格（31×31 = 961 区块），
    // 一次性清除会卡死服务器 —— 由账本按区块分帧推进（每 tick 32 个区块），
    // 从爆炸中心向外扩散。

    /**
     * 清空整区块 —— 调用方保证 {@code chunk} 已加载（避免重复查一次区块）。
     *
     * <p>高度图重置、三态 no-op 判定、统计与发包/刷光由 {@link #finishRawChunkEdit} 统一执行。</p>
     */
    private static ChunkEdit deleteChunkContent(ServerLevel level, LevelChunk chunk) {
        ChunkPos chunkPos = chunk.getPos();
        BlockState airState = Blocks.AIR.defaultBlockState();
        Set<BlockPos> blockEntityPositions = chunk.getBlockEntitiesPos();
        boolean blockContentChanged = false;
        int pendingBlockEntitiesCleared = 0;

        for (BlockPos pos : blockEntityPositions) {
            BlockEntityRemoval removal = removeBlockEntityData(chunk, pos);
            if (removal.live()) blockContentChanged = true;
            if (removal.pending()) pendingBlockEntitiesCleared++;
        }

        LevelChunkSection[] sections = chunk.getSections();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<BlockPos> removedLightSources = new ArrayList<>();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) continue;
            blockContentChanged = true;
            boolean mayHavePoi = section.maybeHas(PoiTypes::hasPoi);
            // ⚠️ 空 section 不会自动丢弃邻接非空 section 的旧方块光，SUPER 也必须记录发光方块
            // ⚠️ 预筛只看 BlockPos.ZERO 的静态发光属性；坐标相关动态发光模组方块可能漏报，
            //    接受该取舍以免 SUPER 对每个非空气方块都增加一次发光查询
            boolean mayHaveLightSource = section.maybeHas(
                state -> state.getLightEmission(level, BlockPos.ZERO) > 0);
            int sectionMinY = SectionPos.sectionToBlockCoord(chunk.getMinSection() + i);
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        BlockState oldState = section.setBlockState(x, y, z, airState, false);
                        if (mayHavePoi || mayHaveLightSource) {
                            pos.set(chunkPos.getMinBlockX() + x, sectionMinY + y,
                                chunkPos.getMinBlockZ() + z);
                            if (mayHavePoi) removePoiIfNeeded(level, pos, oldState, airState);
                            if (mayHaveLightSource && oldState.getLightEmission(level, pos) > 0) {
                                removedLightSources.add(pos.immutable());
                            }
                        }
                    }
                }
            }
        }

        return ChunkEdit.wholeChunk(blockContentChanged, pendingBlockEntitiesCleared, removedLightSources);
    }

    private static void removePoiIfNeeded(ServerLevel level, BlockPos pos,
                                          BlockState oldState, BlockState newState) {
        if (PoiTypes.forState(oldState).isPresent()) {
            level.onBlockStateChange(pos, oldState, newState);
        }
    }

    record BlockEntityRemoval(boolean live, boolean pending) {
        boolean changed() {
            return live || pending;
        }
    }

    /** 清除 loaded 区块中的 live BE 与尚未实例化的 packed NBT；绝不调用 getBlockEntity。 */
    static BlockEntityRemoval removeBlockEntityData(LevelChunk chunk, BlockPos pos) {
        boolean live = chunk.getBlockEntities().containsKey(pos);
        boolean pending = ((PendingBlockEntityAccess) chunk).living_item$removePendingBlockEntity(pos);
        if (live) chunk.removeBlockEntity(pos);
        return new BlockEntityRemoval(live, pending);
    }

    /** 空区块的 packed 高度全为零；返回是否实际修正了任一运行时高度图。 */
    static boolean resetHeightmaps(LevelChunk chunk) {
        boolean changed = false;
        long[] empty = new long[chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE)
            .getRawData().length];
        for (Heightmap.Types type : RUNTIME_HEIGHTMAPS) {
            Heightmap heightmap = chunk.getOrCreateHeightmapUnprimed(type);
            boolean stale = false;
            for (long word : heightmap.getRawData()) {
                if (word != 0L) {
                    stale = true;
                    break;
                }
            }
            if (stale) {
                chunk.setHeightmap(type, empty);
                changed = true;
            }
        }
        return changed;
    }

    /** 批量删除后的列修复；仍满足各图判据的旧顶面不得降低。 */
    static void updateHeightmaps(LevelChunk chunk, boolean[] changedColumns) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Heightmap.Types type : RUNTIME_HEIGHTMAPS) {
            Heightmap heightmap = chunk.getOrCreateHeightmapUnprimed(type);
            for (int column = 0; column < 256; column++) {
                if (!changedColumns[column]) continue;
                int x = column & 15;
                int z = column >> 4;
                int oldTop = heightmap.getFirstAvailable(x, z) - 1;
                if (oldTop < chunk.getMinBuildHeight()) continue;
                if (!type.isOpaque().test(chunk.getBlockState(pos.set(x, oldTop, z)))) {
                    heightmap.update(x, oldTop, z, air);
                }
            }
        }
    }

    // ══════════════════════════════════════════════
    //  光照刷新 —— 批量改 Section 之后必须补
    // ══════════════════════════════════════════════
    //
    // 普通模式走 level.setBlock() → LevelChunk.setBlockState()，原版已做：
    //   ① section 空态变化 → updateSectionStatus
    //   ② 光照属性变化     → checkBlock
    // 大当量/超级模式直接改 LevelChunkSection，绕过了这两步，必须在这里补：
    //   ① initializeLightSources：重建天光柱高图（必须早于 ③）
    //   ② updateSectionStatus：逐 section 上报空态（传 section Y，不是索引）
    //   ③ propagateLightSources：天光按列重算 + 重新登记剩余方块光源
    //   ④ removedLightSources 逐个 checkBlock：把被炸掉的发光方块的旧光降下来
    //   ⑤ 等本区块光照任务完成，再补发全量光照包
    //
    // ⚠️ 不能依赖原版 sectionLightChanged → broadcastChanges 自动发光照包：
    // ③ 直接写 DataLayer 的天光只进 changedSections / visibleSectionData，
    // 不登记 sectionsAffectedByLightUpdates；且可见但非 ticking 的区块也不会写 filter 发包。
    // 所以 ⑤ 用 waitForPendingTasks 等本区块光照任务完成（visibleSectionData 已换新），
    // 回到主线程显式发送 ClientboundLightUpdatePacket。
    //
    // 参数 removedLightSources = 本次被炸掉的发光方块位置（SUPER 同样记录）。

    /**
     * 补算批量改方块后的光照；异步光照任务完成后补发全量光照包。
     *
     * <p>包级可见：留作可测性接缝（见 ExplosionComponentLightTest）。</p>
     */
    static void refreshLightAfterBulkEdit(ServerLevel level, LevelChunk chunk,
                                          List<BlockPos> removedLightSources) {
        ChunkPos chunkPos = chunk.getPos();
        LevelLightEngine lightEngine = level.getLightEngine();

        // ① 天光柱高图：按当前方块重建（原版 INITIALIZE_LIGHT 阶段同款调用）
        chunk.initializeLightSources();

        // ② section 空/非空状态（原版在 LevelChunk.setBlockState 里做同一件事）
        int minSection = chunk.getMinSection();
        for (int i = 0; i < chunk.getSectionsCount(); i++) {
            lightEngine.updateSectionStatus(
                SectionPos.of(chunkPos, minSection + i), chunk.getSection(i).hasOnlyAir());
        }

        // ③ 重算本区块光照（天光按列重算 + 重新登记方块光源）
        lightEngine.propagateLightSources(chunkPos);

        // ④ 被炸掉的发光方块：把残留的旧光降下来
        for (BlockPos pos : removedLightSources) {
            lightEngine.checkBlock(pos);
        }

        // ⑤ 光照任务完成后补发全量光照包；此时 visibleSectionData 已换入新数据
        if (lightEngine instanceof ThreadedLevelLightEngine threaded) {
            resyncClientLightWhenReady(level, chunkPos, threaded);
        }
    }

    /**
     * 等该区块已入队的光照任务全部跑完，再回主线程给追踪玩家补发全量光照包。
     *
     * <p>⚠️ 必须在 {@code waitForPendingTasks} 之后构造包：否则 {@code visibleSectionData}
     * 仍是旧光照；全量光照包也能覆盖可见但非 ticking 的区块。</p>
     */
    static void resyncClientLightWhenReady(ServerLevel level, ChunkPos chunkPos,
                                           ThreadedLevelLightEngine lightEngine) {
        MinecraftServer server = level.getServer();
        if (server == null) return;
        lightEngine.waitForPendingTasks(chunkPos.x, chunkPos.z).thenRun(() -> server.execute(() -> {
            if (!server.isRunning()) return;
            notifyChunkLightClients(level, chunkPos);
        }));
    }

    private static void notifyChunkLightClients(ServerLevel level, ChunkPos chunkPos) {
        var packet = new ClientboundLightUpdatePacket(chunkPos, level.getLightEngine(), null, null);
        for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(chunkPos, false)) {
            player.connection.send(packet);
        }
    }

    private static void notifyChunkClients(ServerLevel level, ChunkPos chunkPos, LevelChunk chunk) {
        var packet = new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);
        for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(chunkPos, false)) {
            player.connection.send(packet);
        }
    }
}

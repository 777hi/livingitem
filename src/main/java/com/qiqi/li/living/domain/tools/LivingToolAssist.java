package com.qiqi.li.living.domain.tools;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import javax.annotation.Nullable;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.logging.ModLog;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/**
 * 活工具<b>辅助玩家挖掘</b>（{@code A3} 支线）—— 背包里的活工具给玩家的挖掘"搭把手"。
 *
 * <h3>边界：记忆是「分工开关」</h3>
 * <ul>
 *   <li><b>有记忆</b> → 它<b>自己</b>干活（{@code L} 组记忆回放），<b>不</b>帮忙</li>
 *   <li><b>没记忆</b> → 它<b>帮玩家</b>挖（本类）</li>
 * </ul>
 *
 * <h3>⭐ 近乎零 mixin —— 只有「直读入口」这一处</h3>
 * 原设计里标着"唯一技术难点"的 {@code B1}（Mixin {@code ServerPlayerGameMode} 拿破坏进度）
 * <b>整个不需要</b>：原版每 tick 调 {@code getDigSpeed} / {@code hasCorrectToolForDrops}，
 * 这两个位置正好都有钩子，"玩家正在挖哪一格"它自己会告诉我们，中断 / 换目标天然被处理。
 *
 * <table>
 *   <tr><th>维度</th><th>钩子</th><th>做法</th></tr>
 *   <tr><td><b>加速</b></td><td>{@link PlayerEvent.BreakSpeed}</td>
 *       <td>{@code setNewSpeed(原速 + Σ 各活工具速度)}</td></tr>
 *   <tr><td><b>材质门槛</b>（事件入口）</td><td>{@link PlayerEvent.HarvestCheck}</td>
 *       <td>任意一把活工具挖得动 → {@code setCanHarvest(true)}</td></tr>
 *   <tr><td><b>材质门槛</b>（直读入口）</td>
 *       <td>{@code PlayerAssistHarvestMixin} —— <b>本类唯一的 mixin</b></td>
 *       <td>{@code Player#hasCorrectToolForDrops(BlockState)} 判 false 时再问一次
 *           {@link #hasBackpackToolFor}：该重载被 NeoForge 标 {@code @Deprecated} 且
 *           <b>不发事件</b>，事件钩子挂不上（2026-10-10 传送石碑掉落闸门零掉落）</td></tr>
 *   <tr><td><b>附魔归属</b></td><td>{@link BlockDropsEvent}</td>
 *       <td>用<b>槽位最靠前</b>那把活工具重算掉落与经验（{@code E6}，原始需求原文）</td></tr>
 *   <tr><td><b>耐久</b></td><td>同上</td>
 *       <td>每把出过力的都扣 1 点，耐久附魔由 {@code hurtAndBreak} 内部生效（{@code F}）</td></tr>
 * </table>
 *
 * <h3>定案（2026-09-20 用户拍板）</h3>
 * <ul>
 *   <li>仅在<b>玩家背包</b>生效；手持普通工具时<b>也帮</b>；旁观<b>跳过</b>
 *       （创造 2026-09-25 放开 —— 与辅助攻击对齐）</li>
 *   <li>多把速度<b>直接相加、不设上限</b> —— 用户口径：
 *       <i>"玩家背包槽位数量就已经是上限了"</i></li>
 *   <li>不需要距离限制（只作用于玩家当前目标，天然受限）</li>
 * </ul>
 *
 * <h3>⚠️ 不与玩家"抢手"</h3>
 * 主手那把会被跳过（它已经在原版的 {@code getDigSpeed} 里算过一次了，重复计算会翻倍）；
 * 掉落重算也只在<b>玩家自己的工具挖不动</b>时才接管 —— 玩家能挖就完全走原版，不干预。
 */
public final class LivingToolAssist {

    private LivingToolAssist() {
    }

    // ── ① 加速 ──────────────────────────────────────────────────────────────

    /**
     * 玩家破坏速度计算时触发（原版每 tick 一次）—— 把背包里活工具的速度<b>累加</b>上去。
     *
     * <p>两端共用 {@link #assistDigSpeed} 这一份纯函数（基础速度 + 效率等级²）——
     * 客户端算进度、服务端校验（{@code f1 >= 0.7F}），两端公式有任何分叉都会表现为
     * 「进度到一半清零 / 方块回弹」（水下 / 主人属性乘区曾经只作用在服务端 FakePlayer 上）。</p>
     */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (!isAssistable(event.getEntity())) {
            return;
        }
        Player player = event.getEntity();
        BlockState state = event.getState();

        List<CarriedLivingItems.Carried> helpers =
            assistTools(player, s -> s.getDestroySpeed(state) > 1.0F);
        float bonus = assistBonus(helpers, s -> assistDigSpeed(s, state));
        if (bonus > 0.0F) {
            event.setNewSpeed(event.getNewSpeed() + bonus);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            refreshOwnerNames(serverPlayer, helpers);
        }

        // 客户端记下"现在在挖哪一格"—— 模型的挖掘环据此转场。
        // 不需要网络同步：客户端本来就在跑同一套事件（见 LivingToolAssistState）。
        if (player.level().isClientSide && event.getPosition().isPresent()) {
            LivingToolAssistState.note(event.getPosition().get(),
                player.level().getGameTime(), event.getNewSpeed());
        }
    }

    // ── ② 材质门槛 ──────────────────────────────────────────────────────────

    /**
     * 「背包里是否有活工具挖得动这个方块」—— 材质门槛判据的<b>单一来源</b>。
     *
     * <p>⭐ <b>两条入口共用本方法</b>，不许各写一遍：</p>
     * <table>
     *   <tr><th>入口</th><th>谁会走</th><th>接入点</th></tr>
     *   <tr><td><b>事件</b>（位置敏感）</td>
     *       <td>原版 {@code canHarvestBlock} → {@code doPlayerHarvestCheck} 发事件；
     *           以及跟进了 NeoForge 的模组（{@code canHarvestBlock(level, pos, player)}）</td>
     *       <td>{@link #onHarvestCheck}</td></tr>
     *   <tr><td><b>直读</b>（只有 BlockState）</td>
     *       <td>模组直接调 {@code Player#hasCorrectToolForDrops(BlockState)} ——
     *           该重载被 NeoForge 标 {@code @Deprecated}（"use position sensitive version below"），
     *           <b>不发任何事件</b>。实例：传送石碑的掉落闸门
     *           （{@code WaystoneBlockBase#playerWillDestroy}，2026-10-10 实测石碑零掉落）</td>
     *       <td>{@code PlayerAssistHarvestMixin}</td></tr>
     * </table>
     *
     * <p>⚠️ 判据口径 = 「<b>背包（非主手槽）</b>里有无记忆的活工具挖得动」：
     * 主手那一格由原版自己算（{@link #assistTools} 显式跳过）；
     * <b>未活化的普通工具</b>与<b>有记忆的活工具</b>（主动模式，它自己干活、不借手）都不算。</p>
     *
     * @return true = 视同玩家"持有正确工具"
     */
    public static boolean hasBackpackToolFor(@Nullable Player player, BlockState state) {
        // 方块本来就不要求正确工具 ⇒ 原版恒放行，不必插手（也省一次背包扫描）
        if (!state.requiresCorrectToolForDrops() || !isAssistable(player)) {
            return false;
        }
        return !assistTools(player, s -> s.isCorrectToolForDrops(state)).isEmpty();
    }

    /**
     * 玩家判定"能否收获"时触发 —— 只要背包里有<b>任意一把</b>活工具挖得动，就放行。
     *
     * <p>注意这里<b>只改"能不能"</b>：掉什么由 ③ 接管。两者分工明确。</p>
     *
     * <p>判据本体在 {@link #hasBackpackToolFor} —— 与「直读入口」
     * （{@code PlayerAssistHarvestMixin}）<b>共用同一份实现</b>，见那里的入口表。</p>
     */
    @SubscribeEvent
    public static void onHarvestCheck(PlayerEvent.HarvestCheck event) {
        if (event.canHarvest() || !hasBackpackToolFor(event.getEntity(), event.getTargetBlock())) {
            return;
        }
        event.setCanHarvest(true);
    }

    // ── ③ 附魔归属 + ④ 耐久 ────────────────────────────────────────────────

    /**
     * 方块被破坏、掉落已算出但<b>还没进世界</b>时触发 —— 让活工具的附魔接管归属。
     *
     * <p><b>玩家优先</b>：玩家自己的工具挖得动就完全走原版、不干预（不抢玩家的手）。</p>
     *
     * <p>接管时按 {@code E6}（原始需求原文）取<b>槽位最靠前</b>的那把活工具，
     * 用它重算掉落与经验 —— 于是时运 / 精准采集自然归属到它。</p>
     */
    @SubscribeEvent
    public static void onBlockDrops(BlockDropsEvent event) {
        Entity breaker = event.getBreaker();
        if (!(breaker instanceof ServerPlayer player) || !isAssistable(player)) {
            return;
        }
        BlockState state = event.getState();

        // 玩家自己的工具挖得动 → 尊重原版
        if (player.getMainHandItem().isCorrectToolForDrops(state)) {
            return;
        }

        List<CarriedLivingItems.Carried> helpers =
            assistTools(player, s -> s.isCorrectToolForDrops(state));
        if (helpers.isEmpty()) {
            return;
        }

        ServerLevel level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockEntity blockEntity = event.getBlockEntity();

        // 用槽位最靠前的那把重算掉落与经验（E6）
        ItemStack owner = helpers.get(0).stack();
        List<ItemStack> recalc = Block.getDrops(state, level, pos, blockEntity, player, owner);

        // ⚠️ 重算为空 ⇒ **不动原掉落**并留痕（I-C6：降级不静默）。
        //    曾经无条件 clear() ⇒ 一旦重算拿不到东西（工具在背包里时 owner 不是手持物品，
        //    某些 loot 条件 / 模组钩子会判它不成立），方块就"挖了不掉落"（2026-10-27 真机，
        //    多把铲子速度变快后更容易撞上）。空结果没有任何理由覆盖掉原版已经算好的掉落。
        if (recalc.isEmpty()) {
            ModLog.CONTAINER.warn("[辅助] 重算掉落为空，保留原掉落：state={} owner={} helpers={}",
                state, owner.getItem(), helpers.size());
            return;
        }

        event.getDrops().clear();
        for (ItemStack drop : recalc) {
            event.getDrops().add(new ItemEntity(level,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, drop));
        }
        event.setDroppedExperience(EnchantmentHelper.processBlockExperience(level, owner,
            state.getExpDrop(level, pos, blockEntity, player, owner)));

        // F：每把出过力的都扣耐久。
        // ⭐ 走【原版标准入口】hurtAndBreak(amount, entity, slot)，而不是自己拼一个空 lambda。
        //    它内部依次做三件事，**全都是官方口径** —— 模组只要也守规矩就自动兼容：
        //      ① Item#damageItem(stack, amount, entity, onBroken)  ← NeoForge 钩子
        //         （模组的"不毁 / 永恒"类附魔就是在这儿把 amount 改成 0 的）
        //      ② EnchantmentHelper.processDurabilityChange(...)    ← 原版耐久附魔 + 数据驱动减免
        //      ③ entity.onEquippedItemBroken(item, slot)           ← 破毁时广播（损坏音效）
        //    ⚠️ 2026-09-21 修正：原来传的是空 lambda ⇒ 第 ③ 条被跳过，工具挖坏时没声音。
        //    📌 槽位取 MAINHAND：背包里的工具没有真正的装备位，主手是最接近的语义；
        //       且该回调只会广播实体事件（音效），不会误动属性 —— 已核源码，安全。
        for (CarriedLivingItems.Carried carried : helpers) {
            carried.stack().hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            // 容器里的工具拿到的是 handler 的栈，就地扣耐久不一定生效 ⇒ 必须写回
            CarriedLivingItems.writeBack(player, carried, carried.stack());
        }
    }

    // ── 内部 ────────────────────────────────────────────────────────────────

    /**
     * 能不能为这个玩家出力（旁观排除；创造 2026-09-25 放开）。
     *
     * <p>⭐ <b>两端都要放行</b> —— 尤其是<b>客户端</b>：原版
     * {@code ServerPlayerGameMode#tick} 里 {@code incrementDestroyProgress} 的返回值被<b>丢弃</b>，
     * 服务端<b>不会自己破坏方块</b>；真正触发破坏的是客户端算完进度后发来的
     * {@code STOP_DESTROY_BLOCK}。也就是说 ——
     * <b>破坏的节奏由客户端控制</b>。只加速服务端的话，客户端仍按原速等满时长才松手，
     * 表现为「门槛与附魔都生效（服务端判定），唯独加速没感觉」（2026-09-20 实测）。</p>
     */
    private static boolean isAssistable(@Nullable Player player) {
        // ⭐ 创造模式 2026-09-25 放开（用户定）：挖掘侧放开无副作用（加速对瞬间挖掘无影响，
        //    材质门槛 / 掉落归属照样生效），且与辅助攻击的放开对齐；旁观依旧排除。
        if (player == null || player.isSpectator()) {
            return false;
        }
        // FakePlayer 不是真实玩家；且它会再次触发本事件（self 递归）
        return !(player instanceof ServerPlayer serverPlayer) || !serverPlayer.isFakePlayer();
    }

    /**
     * 收集玩家<b>随身携带</b>的、可出力的活工具。
     *
     * <p>判据收在 {@link CarriedLivingItems}：「随身携带」= 物品栏顶层
     * <b>+ 已活化容器物品（活背包）的内容 + 玩家末影箱</b>（末影箱 2026-12-20 起按随身看：
     * 直存工具同物品栏顶层，里面的活背包同物品栏活背包）。原来这里直接遍历物品栏 ⇒ 背包里的工具
     * 不算"身上的工具"，被动模式在物品形态里完全不辅助（2026-10-27）。</p>
     *
     * <p>⚠️ <b>跳过主手那一格</b>：原版 {@code getDigSpeed} 已经把手持工具算进去了，
     * 再算一次会让"自己持有的活工具"速度翻倍。</p>
     *
     * <p>按<b>槽位号升序</b>遍历（{@code E2}），故返回列表的第一项就是"最靠前"的那把；
     * 容器内容的条目紧跟在其宿主槽位之后。</p>
     */
    private static List<CarriedLivingItems.Carried> assistTools(Player player,
                                                               Predicate<ItemStack> accept) {
        return CarriedLivingItems.of(player,
            stack -> LivingToolRecorder.isAssistTool(stack) && accept.test(stack), true);
    }

    /**
     * 速度分层（2026-10-27 用户定）：<b>物品栏顶层相加 + 背包里只取最高</b>。
     *
     * <p>理由：背包容量（27~120）远大于物品栏（36），若也相加就成"塞满铲子 = 倍速挂件"
     * ⇒ 背包是"便携工具架"，不是"物品栏扩容"。</p>
     *
     * <p>末影箱按随身看（2026-12-20）：直存工具 {@code fromContainer=false} 与物品栏顶层同权相加；
     * 末影箱里的活背包内容 {@code fromContainer=true} 仍只取最高（与物品栏里的活背包同口径）。</p>
     *
     * <p>包级可见供单测（分层口径是 2026-10-27 真机翻车的那一层，必须有回归钉住）。</p>
     */
    static float assistBonus(List<CarriedLivingItems.Carried> helpers,
                             ToDoubleFunction<ItemStack> speedOf) {
        float bonus = 0.0F;
        float bestInContainer = 0.0F;
        for (CarriedLivingItems.Carried carried : helpers) {
            float speed = (float) speedOf.applyAsDouble(carried.stack());
            if (carried.inContainer()) {
                bestInContainer = Math.max(bestInContainer, speed);
            } else {
                bonus += speed;
            }
        }
        return bonus + bestInContainer;
    }

    /**
     * 单件活工具对该方块的挖掘速度 —— <b>两端唯一公式</b>：基础速度 + 效率等级²
     * （原版同口径：仅 {@code > 1.0F} 时才叠加效率，{@code MINING_EFFICIENCY} 属性效果见 {@code L46}）。
     *
     * <p>⚠️ 只吃工具自身数据（物品 + 附魔），<b>不乘</b>主人的属性/药水/水下乘区 ——
     * 客户端拿不到与 FakePlayer 同源的那套全局乘区，一旦分端计算就会两端口径分叉；
     * 玩家自身的基础速度仍照常走原版 {@code Player#getDigSpeed} 的全部乘区。</p>
     */
    static float assistDigSpeed(ItemStack stack, BlockState state) {
        return assistDigSpeed(stack.getDestroySpeed(state), efficiencyBonus(stack));
    }

    /** 基础速度 + 效率加成的合成规则（原版仅在基础速度 {@code > 1.0F} 时叠加效率）。 */
    static float assistDigSpeed(float baseSpeed, float efficiencyBonus) {
        return baseSpeed > 1.0F ? baseSpeed + efficiencyBonus : baseSpeed;
    }

    /** 效率附魔的加成值 = <b>等级²</b>（{@code Enchantments.EFFICIENCY} 的原版效果，零注册表依赖）。 */
    static float efficiencyBonus(ItemStack stack) {
        int level = 0;
        for (var entry : stack.getEnchantments().entrySet()) {
            if (entry.getKey().is(Enchantments.EFFICIENCY)) {
                level = entry.getIntValue();
                break;
            }
        }
        return efficiencyBonus(level);
    }

    /** 效率等级 → 加成值（{@code LevelBasedValue.LevelsSquared}）。 */
    static float efficiencyBonus(int level) {
        return (float) (level * level);
    }

    /**
     * 服务端顺手刷新主人名字的显示缓存（{@link LivingToolOwnerName}）。
     *
     * <p>只在能找到在线主人时刷新；原先挂在 FakePlayer 速度路径上，现直接按 owner UUID 查玩家。</p>
     */
    private static void refreshOwnerNames(ServerPlayer player, List<CarriedLivingItems.Carried> helpers) {
        if (helpers.isEmpty()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        for (CarriedLivingItems.Carried carried : helpers) {
            UUID ownerId = LivingItemManager.getToolOwner(carried.stack());
            if (ownerId == null) {
                continue;
            }
            Player owner = level.getPlayerByUUID(ownerId);
            if (owner != null) {
                LivingToolOwnerName.refresh(carried.stack(), owner);
            }
        }
    }
}

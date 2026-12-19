package com.qiqi.li.living.domain.tools;
import com.qiqi.li.living.domain.tools.LivingToolProgress;
import com.qiqi.li.living.domain.tools.LivingToolAction;

import javax.annotation.Nullable;

import java.util.Set;
import java.util.UUID;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.util.FailureThrottle;
import com.qiqi.li.living.api.LivingMod;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.player.SweepAttackEvent;

/**
 * 活工具记忆回放（{@code L-d}）—— 把录下的「左键 / 右键操作」在宿主身上重放一遍。
 *
 * <h3>核心流程（挖掘记忆）</h3>
 * <pre>
 *   宿主位置 + 记忆 offset → 沿射线逐格扫描（跳过黑名单）→ 命中方块？
 *     ├─ 否            → 停（{@code L7}）
 *     ├─ 类型不匹配     → 停（{@code L8}）
 *     └─ 命中           → 推进进度（原版重算式 {@code L27}）
 *                          ≥ 1 → FakePlayer 破坏（{@code L6}）
 * </pre>
 *
 * <h3>为什么用 FakePlayer</h3>
 * 破坏速度 {@code BlockState#getDestroyProgress(Player, ...)} 依赖 Player，
 * 把活工具放进 FakePlayer 主手后，<b>效率附魔 / 材质门槛 / 掉落判定全部由原版自己算</b>，
 * 我们不需要复刻任何公式（{@code L24}）。
 *
 * <h3>重要：工具副本与写回</h3>
 * 破坏会扣耐久（{@code ItemStack#mineBlock}）。为了让容器触发<b>脏槽位同步</b>，
 * 这里给 FakePlayer 一份<b>副本</b>，破坏后由调用方写回容器
 * （{@code LivingToolFunction} 会比对是否变化再决定是否写回）。
 */
@EventBusSubscriber(modid = LivingMod.ID)
public final class LivingToolReplay {

    /**
     * 扫描长度上限（格）—— ⚠️ <b>性能护栏</b>。
     *
     * <p>逐格扫描是<b>热路径</b>（每 tick、每把工具都跑），循环次数 ≈ {@code 10 × 长度}；
     * 更糟的是每一步的 {@code getBlockState} 会<b>强制加载未加载的区块</b>（I/O）。
     * 故长度必须封顶 —— 防 NBT 被改，或模组放大 {@code blockInteractionRange}。</p>
     *
     * <p>取 32 是为了与渲染剔除、{@code LivingToolHostSync.RADIUS}、
     * {@code LivingToolPlayerSync.RADIUS} 全部对齐（见 {@code docs/idea.md} §2.7）。</p>
     */
    private static final double MAX_SCAN_LENGTH = 32.0;

    private LivingToolReplay() {
    }

    /**
     * 回放挖掘记忆（左键行为）。
     *
     * @param tool   活工具（不会被本方法修改）
     * @param ray    挖掘记忆；null = 无记忆
     * @param origin 射线起点（宿主位置：容器中心 / 玩家眼睛 / 掉落物位置）
     * @param level  服务端世界
     * @param now    世界轴时间 {@code level.getGameTime()}
     * @return 挖掘后的工具副本（可能耐久减少，甚至因 {@code F3} 损坏为空）；
     *         {@code null} 表示本次未发生破坏、无需写回
     */
    @Nullable
    public static ItemStack replayDig(ItemStack tool, @Nullable LivingToolMemory.RayMemory ray,
                                      Vec3 origin, Set<BlockPos> hostBlocks, ServerLevel level, long now) {
        // 上一 tick 的挖掘状态：任何「停止 / 换目标」的路径都要据此清理残留的破坏裂纹（L47）
        LivingToolProgress previous = LivingToolProgress.of(tool);

        // FakePlayer 提前取（走缓存）：清理裂纹需要它的实体 id ——
        // 客户端的破坏裂纹是按【实体 id】索引的，不是按方块位置
        LivingToolFakePlayer fake = LivingToolFakePlayerCache.get(level, LivingItemManager.getToolOwner(tool));

        if (ray == null) {
            stopDigging(tool, previous, level, fake);
            return null;
        }

        // 1) 沿记忆射线扫描（终点 = 宿主 + offset），命中第一个「非空气且不在黑名单」的方块
        Vec3 end = ray.endpointFrom(origin);
        BlockPos target = resolveDigTarget(ray, origin, hostBlocks, level);

        if (target == null) {
            // L7：路径上没有可挖的方块就停
            stopDigging(tool, previous, level, fake);
            return null;
        }

        BlockState state = level.getBlockState(target);

        if (!ray.matches(state.getBlock())) {
            // L4 / L8：蹲下记过类型但不匹配 → 停（去皮 / 耕地后天然停止正是靠这里）
            stopDigging(tool, previous, level, fake);
            return null;
        }

        // 2) 配置 FakePlayer（L26 / L28）—— 先配置才能算 perTick（进度是否过期要用它）
        fake.setPos(origin.x, origin.y, origin.z);
        fake.setOnGround(true);   // L28：不设会被原版判为"离地"→ 速度 /5
        ItemStack held = tool.copy();
        Player owner = fake.syncOwnerAttributes();   // 镜像主人属性（饰品增益）
        if (owner != null) {
            LivingToolOwnerName.refresh(tool, owner);   // 顺手刷新主人名字的显示缓存
        }
        fake.equipTool(held);   // L46：装入假玩家主手（属性由真链的装备刷新原生应用；
        //                        「代持 tick」两行已退役，见 LivingToolFakePlayer#driveWielderTick）

        // 3) 推进进度（原版重算式 L27）：挖不动（基岩 / 硬度 -1）直接停
        float perTick = state.getDestroyProgress(fake, level, target);
        if (perTick <= 0.0F) {
            stopDigging(tool, previous, level, fake);
            return null;
        }
        int digTicks = Math.max(1, (int) Math.ceil(1.0F / perTick));

        // 4) 进度：目标是新的就重置（L23）；跨未 tick 期间（离线 / 区块卸载）的旧进度也重置，
        //    否则 elapsed 虚高会第一拍直接满进度破坏。
        //    换目标 / 过期时旧目标上的裂纹要顺手清掉，否则会永久残留（L47）。
        boolean stale = previous != null && previous.isFor(target)
            && isStaleProgress(now - previous.startTick(), digTicks);
        boolean freshStart = previous == null || !previous.isFor(target) || stale;
        LivingToolProgress progress;
        if (freshStart) {
            if (previous != null) {
                level.destroyBlockProgress(fake.getId(), previous.target(), -1);
            }
            progress = new LivingToolProgress(target, now);
            LivingToolProgress.set(tool, progress);
        } else {
            progress = previous;
        }

        // 5) L36：首次命中时补上「挥击前置」—— 直接调 destroyBlock 会跳过这些，
        //    模组工具的自定义效果很多挂在上面
        if (freshStart) {
            // 逐格扫描没有 BlockHitResult，这里用射线方向反推受击面、用方块中心近似命中点
            // （只影响挥击特效与附魔回调的位置，不影响挖掘判定本身）
            Vec3 dir = end.subtract(origin);
            Direction face = dir.lengthSqr() < 1.0E-6
                ? Direction.UP
                : Direction.getNearest(-dir.x, -dir.y, -dir.z);

            if (CommonHooks.onLeftClickBlock(fake, target, face,
                    ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK).isCanceled()) {
                stopDigging(tool, progress, level, fake);
                return null;
            }
            state.attack(level, target, fake);
            EnchantmentHelper.onHitBlock(level, held, fake, fake, EquipmentSlot.MAINHAND,
                Vec3.atCenterOf(target), state,
                broken -> fake.onEquippedItemBroken(broken, EquipmentSlot.MAINHAND));

            // K 组动画：本次挖掘的【预计总 tick】—— 挖掘期间速度恒定，故只写这一次。
            // ⚠️ 两端都要写：held 在步骤 2 就 copy 了，只写 tool 的话写回槽位的那份没有。
            ToolComponents.setDigTicks(tool, digTicks);
            ToolComponents.setDigTicks(held, digTicks);
        }

        float total = perTick * (float) (now - progress.startTick() + 1);

        // 破坏裂纹（0-9 档）—— 服务端广播，客户端自动显示，也是动画节奏来源（K31=c）
        level.destroyBlockProgress(fake.getId(), target, (int) (total * 10.0F));

        if (total < 1.0F) {
            return null;   // 还没挖完，无需写回
        }

        // 6) 完成破坏（L6）—— 内部自动：BreakEvent → canHarvestBlock → mineBlock → 掉落
        //    ⚠️ 返回值必须接：保护类模组取消 BreakEvent / GameMasterBlock / 权限限制等会让它返回
        //    false 且不抛异常；当成成功会清掉进度，下一 tick 重来 ⇒ 进度反复走满又清零、方块永不破。
        boolean destroyed = fake.gameMode.destroyBlock(target);
        if (!destroyed) {
            FailureThrottle.warn("tool.dig.denied:" + target.toShortString(),
                "[活工具] 破坏被拒绝，停止本轮挖掘：tool={} target={}", tool.getItem(), target);
            stopDigging(tool, progress, level, fake);
            return null;
        }
        // 通知模组"挖完了"（与上面的 START / ABORT 配对）。
        // ⚠️ 同 stopDigging 的理由：原版这个事件由客户端包触发，服务端直调不会发。
        //    face 这里用 UP 近似 —— 它只是事件数据，不参与任何判定（挖掘本身早已完成）。
        CommonHooks.onLeftClickBlock(fake, target, Direction.UP,
            ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK);
        level.destroyBlockProgress(fake.getId(), target, -1);
        LivingToolProgress.set(tool, null);
        // ⚠️ held 是「写进度之后」才 copy 的副本，两边的进度必须一起清 ——
        //    否则写回槽位的是带残留进度的那份，下一 tick 会误判为「已经挖了很久」而瞬间破坏
        LivingToolProgress.set(held, null);

        return held;   // 调用方负责写回容器（可能已因 F3 损坏为空）
    }

    /**
     * 旧进度是否已「过期」—— 该方块按当前速度 {@code digTicks} 拍内应完成破坏；
     * 正常推进时进入 {@code replayDig} 的 {@code elapsed} 至多 {@code digTicks - 1}
     * （那一拍 total >= 1 并清进度），因此 {@code elapsed > digTicks} 说明中间缺了 tick
     * （玩家离线 / 区块卸载 / 容器未被扫描）。
     *
     * <p>不处理就会让 {@code total = perTick * (elapsed + 1)} 用停摆期间的时间直接拉满 ⇒ 回来瞬间破坏。
     * 负值（世界时间倒退等异常）同样按过期重置。</p>
     *
     * <p>⚠️ 边界取 {@code >} 而不是 {@code >=}：{@code digTicks = ceil(1/perTick)} 是 float 运算，
     * 极端值下 {@code perTick * digTicks} 可能因舍入略小于 1（上一拍未完成）⇒ 若 {@code elapsed == digTicks}
     * 判过期会把正常挖掘重置成死循环；留给这一拍直接结算（total 必 >= 1）。</p>
     */
    static boolean isStaleProgress(long elapsedTicks, int digTicks) {
        return elapsedTicks < 0 || elapsedTicks > digTicks;
    }

    /**
     * 停止挖掘 —— 清掉残留在旧目标上的破坏裂纹，并复位进度组件（{@code L47}）。
     *
     * <p>⚠️ <b>为什么必须自己清裂纹</b>：原版靠 {@code ServerPlayerGameMode#tick()} 里
     * 「正在挖但方块已变空气 → {@code destroyBlockProgress(-1)}」那一段收尾，
     * 而 <b>FakePlayer 的 {@code tick()} 是空实现</b>（tech 文档 §9.5）。
     * 少了这一步，只要工具挖到一半、方块被移除（玩家挖走 / 活塞推走 / 变成空气），
     * <b>破坏裂纹就会永久停在那个位置</b> —— 裂纹是 10 张固定纹理，
     * 客户端渲染时<b>并不检查</b>那个位置现在还是不是方块。</p>
     *
     * <p>本方法在 {@code replayDig} 的<b>每一条「停」的路径</b>上调用：
     * 无记忆 / 路径上没方块 / 类型不匹配 / 事件被取消 / 挖不动。</p>
     *
     * @param previous 上一 tick 的进度（据此定位要清理哪个位置）；{@code null} 表示本来就没在挖
     */
    private static void stopDigging(ItemStack tool, @Nullable LivingToolProgress previous,
                                    ServerLevel level, LivingToolFakePlayer fake) {
        if (previous != null) {
            level.destroyBlockProgress(fake.getId(), previous.target(), -1);
            // 通知模组"这次挖掘【中断】了"。
            // ⚠️ 原版是由客户端发 ABORT_DESTROY_BLOCK 包、服务端在包处理里触发该事件；
            //    而我们走的是"服务端直调"路径，那条【不会自己发】——
            //    只听 STOP/ABORT 做收尾的模组（进度条、统计、防作弊）会漏掉，故手动补齐。
            //    与 frashStart 那边的 START 成对（2026-09-21）。
            CommonHooks.onLeftClickBlock(fake, previous.target(), Direction.UP,
                ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK);
        }
        LivingToolProgress.set(tool, null);
    }

    /**
     * 射线检测，<b>跳过宿主自身的方块</b>。
     *
     * <p>为什么需要：容器形态下射线起点在容器方块内部，第一个命中的必然是容器自己，
     * 不跳过就会把"工具的家"挖掉。玩家形态（起点在眼睛，空气中）与掉落物形态
     * （起点在实体位置，不是方块）都不存在这个问题。</p>
     *
     * <p>大箱子占两格，故要能连续跳过多个位置；上限设 4 次防止意外死循环。</p>
     */
    /**
     * 回放交互记忆（右键行为）。
     *
     * <p><b>不节流</b>（{@code L45}）—— 曾按「每 N tick 至多一次」限流，
     * 但 {@code now % N == 0} 的取模对齐会让<b>首次交互最多等 0.5 秒</b>，手感很迟钝。
     * 改为每 tick 尝试，靠<b>天然终止</b>限速：原版 {@code ItemAbility}（去皮 / 耕地 / 铺路）
     * 都会<b>改变方块</b>，下一次扫描到的已不是同一个方块
     * （记住类型时 {@code matches} 直接失败，未记类型时 {@code useOn} 返回 PASS），于是自动停下。</p>
     *
     * <p>只调工具自身的 {@code ItemStack#useOn}（去皮 / 耕地 / 铺路等 {@code ItemAbility}），
     * <b>不</b>调方块的 {@code useItemOn} —— 避免活工具去开门、开箱子等（{@code L36} 聚焦"工具行为"）。</p>
     *
     * @return 交互后的工具副本；{@code null} 表示本次未发生交互、无需写回
     */
    @Nullable
    public static ItemStack replayUse(ItemStack tool, @Nullable LivingToolMemory.RayMemory ray,
                                      Vec3 origin, Set<BlockPos> blacklist, ServerLevel level) {
        if (ray == null) {
            return null;
        }

        Vec3 end = ray.endpointFrom(origin);
        BlockPos target = resolveUseTarget(ray, origin, blacklist, level);

        LivingToolFakePlayer fake = LivingToolFakePlayerCache.get(level, LivingItemManager.getToolOwner(tool));
        fake.setPos(origin.x, origin.y, origin.z);
        fake.setOnGround(true);
        ItemStack held = tool.copy();
        Player owner = fake.syncOwnerAttributes();   // 镜像主人属性（饰品增益）
        if (owner != null) {
            LivingToolOwnerName.refresh(tool, owner);   // 顺手刷新主人名字的显示缓存
        }
        fake.equipTool(held);   // L46：装入假玩家主手（属性由真链的装备刷新原生应用；
        //                        「代持 tick」两行已退役，见 LivingToolFakePlayer#driveWielderTick）

        // ⭐ 让 FakePlayer "看着"记忆射线的方向 —— 法杖 / 枪械几乎都读玩家视线。
        //    少了这一步，它们会朝默认朝向（或上一个工具的朝向）施放。
        faceTarget(fake, origin, end);

        if (target != null) {
            // ── 分支 A：右键【方块】（原版 ServerPlayerGameMode#useItemOn）──────
            BlockState state = level.getBlockState(target);
            if (!ray.matches(state.getBlock())) {
                return null;   // L4 / L8：类型不匹配即停（去皮后 Block 改变，天然停止）
            }

            Vec3 delta = end.subtract(origin);
            Direction face = delta.lengthSqr() < 1.0E-6
                ? Direction.UP
                : Direction.getNearest(-delta.x, -delta.y, -delta.z);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(target), face, target, false);

            // 让模组能拦截（与挖掘侧一致）
            if (CommonHooks.onRightClickBlock(fake, InteractionHand.MAIN_HAND, target, hit).isCanceled()) {
                return null;
            }

            UseOnContext context = new UseOnContext(fake, InteractionHand.MAIN_HAND, hit);
            if (!held.useOn(context).consumesAction()) {
                return null;
            }
        } else {
            // ── 分支 B：右键【空气 / 物品】（原版 ServerPlayerGameMode#useItem）──
            // ⭐ 其它模组的法杖类效果多挂在这一层（PlayerInteractEvent.RightClickItem）。
            //    原版流程：先 post 事件，未取消再 stack.use(...) —— 两步都补上（2026-09-22）。
            //    ⚠️ 这两个事件【互相独立】：右键方块走 A、右键空气走 B，原版就是这样二选一。
            InteractionResult cancelResult =
                CommonHooks.onItemRightClick(fake, InteractionHand.MAIN_HAND);
            if (cancelResult != null) {
                return null;   // 被模组取消
            }

            InteractionResultHolder<ItemStack> used =
                held.use(level, fake, InteractionHand.MAIN_HAND);
            if (!used.getResult().consumesAction()) {
                return null;
            }
            held = used.getObject();   // use 可能换掉栈（消耗 / 变身）
        }

        // K 组动画：交互是【瞬时】动作，没有像 LIVING_TOOL_PROGRESS 那样的持续状态可查，
        // 客户端也拿不到"交互在哪一格"（容器形态起点埋在方块里，clip 必然自命中），
        // 故由服务端把「tick + 目标格子」一并写下。
        // ⚠️ 两端都要写：held 是上面 copy 的副本，写回槽位用的是它。
        LivingToolAction action = new LivingToolAction(level.getGameTime(), target);
        LivingToolAction.set(tool, action);
        LivingToolAction.set(held, action);
        return held;
    }

    // ------------------------------------------------------------------
    // 攻击记忆回放（活武器 —— 见 {@code docs/idea.md} §1）
    // ------------------------------------------------------------------

    /**
     * 一次攻击回放的<b>结果状态</b> —— 调度层据此决定「接下来能不能去做别的事」。
     *
     * <p>⭐ <b>为什么不能只返回 {@code null}</b>：{@code null} 无法区分
     * 「射线上没有目标」与「有目标但在冷却」—— 而这两者的正确后续<b>完全不同</b>：
     * 前者可以转去挖方块，后者应该<b>专心等冷却</b>（否则会出现"边冷却边挖方块"）。</p>
     */
    public enum Outcome {
        /** 没有攻击记忆（本方法不该被调用）。 */
        NO_MEMORY,
        /** 射线上没有可攻击目标 ⇒ 调度层<b>可以</b>转去挖掘 / 交互。 */
        NO_TARGET,
        /** 有目标但冷却未满 ⇒ 调度层应<b>等待</b>，不要转去做别的。 */
        COOLING,
        /** 已出手。 */
        ATTACKED
    }

    /**
     * 攻击回放的返回值。
     *
     * @param tool    出手后的武器副本（用于写回槽位）；未出手时为 {@code null}
     * @param outcome 结果状态
     */
    public record AttackResult(@Nullable ItemStack tool, Outcome outcome) {

        /** 构造一个「未出手」的结果（避免每次 new 一个 ItemStack）。 */
        public static AttackResult none(Outcome outcome) {
            return new AttackResult(null, outcome);
        }
    }

    /**
     * 回放<b>攻击</b>记忆 —— 沿记忆射线找生物 → 摆朝向 → 推进冷却 → 出手。
     *
     * <p>⭐ <b>活武器不实现任何攻击逻辑</b>：这里只负责「代玩家出手」，
     * 打多少伤害、触发什么效果全由 {@code fake.attack(entity)} 走原版管线决定
     * （锋利 / 击退 / 火焰附加 / 暴击 / 耐久<b>自动生效</b>）；
     * 唯一的例外是<b>横扫被守卫整段关闭</b>（见 {@link #onSweepAttack}）——
     * 出手原点 = 载体位置，横扫必扫到载体自己。</p>
     *
     * <p>⭐ 攻击节奏为 <b>per-weapon</b>（2026-09-30 二次修正）：按【该武器自己】的
     * 上次攻击记录 + 攻速属性算缩放，经 setAttackStrengthScale 注入假玩家 ——
     * 共享假玩家服务多把武器时，不能让全体共用一个攻击时钟。
     * 受控 tick 驱动（{@link LivingToolFakePlayer#driveWielderTick}）继续承担
     * inventoryTick / 冷却 / 药效衰减 / 装备属性刷新。</p>
     *
     * @param weapon 活武器（不会被本方法修改）
     * @param attack 攻击记忆；{@code null} = 无记忆
     * @param origin 射线起点（宿主位置）
     * @return 结果（含状态）；{@code outcome == ATTACKED} 时 {@code tool} 才是写回用的副本
     */
    public static AttackResult replayAttack(ItemStack weapon,
                                            @Nullable LivingToolMemory.AttackMemory attack,
                                            Vec3 origin, Set<BlockPos> hostBlocks,
                                            ServerLevel level, long now) {
        if (attack == null) {
            return AttackResult.none(Outcome.NO_MEMORY);
        }

        Vec3 end = attack.endpointFrom(origin);
        Wielder wielder = prepareWielder(weapon, origin, level);
        // ⭐ 让 FakePlayer 看向目标 —— 与法杖/枪械同款需求，且影响击退方向
        faceTarget(wielder.fake(), origin, end);

        EntityHitResult hit = findAttackTarget(attack, origin, end, hostBlocks, wielder.fake(), level);
        if (hit == null) {
            return AttackResult.none(Outcome.NO_TARGET);   // 没怪 ⇒ 调度层可转去挖方块
        }
        return strikeTarget(wielder, weapon, hit.getEntity(), now);
    }

    /**
     * <b>直连出手段</b> —— 目标已知时的出手入口（辅助攻击：玩家刚亲手打中那只怪）。
     *
     * <p>⭐ <b>不造射线、不做隔墙检测</b>：自主模式沿射线找目标是为了「发现」怪；
     * 辅助模式的目标就是玩家那一刀打中的实体，可达性已被玩家亲手证明。
     * 若再沿「眼睛 → 包围盒中心」造一条射线复查，会在「怪掉坑里只露头」这类场景
     * 误判隔墙 —— 中心在坑沿之下，射线穿过坑沿方块 ⇒ 玩家打得到、辅助却不动
     * （2026-11-06 修，见 tech 文档 §9）。顺带修掉旧射线方案的怪癖：
     * 射线半路撞上更近的另一只怪时，会打到「射线上的怪」而非「玩家打中的怪」。</p>
     *
     * <p>仍保留 {@link #isAttackableByLivingWeapon} 过滤（玩家打自家宠物 / 盔甲架时辅助不上手）
     * 与 per-weapon 冷却闸门（辅助不无视冷却连打）。</p>
     *
     * @param target 玩家那一刀命中的实体（调用方保证非玩家 —— 事件来源已过虑）
     * @return 结果（含状态）；{@code outcome == ATTACKED} 时 {@code tool} 才是写回用的副本
     */
    public static AttackResult strikeKnownTarget(ItemStack weapon, Vec3 origin, Entity target,
                                                 ServerLevel level, long now) {
        if (!isAttackableByLivingWeapon(target, LivingItemManager.getToolOwner(weapon))) {
            return AttackResult.none(Outcome.NO_TARGET);
        }
        Wielder wielder = prepareWielder(weapon, origin, level);
        faceTarget(wielder.fake(), origin, target.getBoundingBox().getCenter());
        return strikeTarget(wielder, weapon, target, now);
    }

    /** 出手前的假玩家架设 —— 回放与直连共用；{@code held} 是写回槽位用的副本（已装入假玩家主手）。 */
    private record Wielder(LivingToolFakePlayer fake, ItemStack held) {
    }

    private static Wielder prepareWielder(ItemStack weapon, Vec3 origin, ServerLevel level) {
        LivingToolFakePlayer fake =
            LivingToolFakePlayerCache.get(level, LivingItemManager.getToolOwner(weapon));
        fake.driveWielderTick();   // 受控 tick：真链每 game tick 推进一次（按 game time 去重）
        fake.setPos(origin.x, origin.y, origin.z);
        fake.setOnGround(true);
        ItemStack held = weapon.copy();
        Player owner = fake.syncOwnerAttributes();   // 镜像主人属性（饰品增益 —— 攻击力/攻速/击退）
        if (owner != null) {
            LivingToolOwnerName.refresh(weapon, owner);   // 顺手刷新主人名字的显示缓存
        }
        fake.equipTool(held);   // 装入假玩家主手（属性由真链的装备刷新原生应用）
        // ⭐（原「代持 tick」两行已退役 2026-09-30）：inventoryTick / 冷却推进 /
        //    药效衰减 / 装备属性刷新全部由真链原生承担，见 LivingToolFakePlayer#driveWielderTick。
        return new Wielder(fake, held);
    }

    /**
     * 出手段 —— 回放与直连共用的<b>唯一出手路径</b>：冷却闸门 → 写动画记录 → {@code fake.attack}。
     *
     * <p>调用方必须已完成：目标过滤（自主模式由 {@code findAttackTarget} 的谓词做，
     * 直连入口自己判）与 {@link #faceTarget}。</p>
     */
    private static AttackResult strikeTarget(Wielder wielder, ItemStack weapon, Entity target, long now) {
        // ── 攻击冷却（per-weapon，2026-09-30 二次修正）────────────────────────
        //    节奏必须【每把武器一份】（按各自攻速独立出手），而原生 attackStrengthTicker
        //    长在共享假玩家身上（全体武器一个时钟）⇒ 门按【该武器自己】的上次攻击记录算，
        //    缩放经 setAttackStrengthScale 注入假玩家（见 LivingToolFakePlayer 的说明）。
        //    上次攻击记录写在 attack() 之前（见下），攻击分支必写回 ⇒ 记录不会丢。
        float cooldown = wielder.fake().getAttackCooldownTicks();
        LivingToolAction last = LivingToolAction.of(weapon);
        float scale = last == null ? 1.0F : (float) (now - last.tick()) / cooldown;
        wielder.fake().setAttackStrengthScale(scale);
        if (scale < 1.0F) {
            // 有目标但冷却未满 ⇒ 报告 COOLING：让调度层【等待】而不是转去挖方块
            return AttackResult.none(Outcome.COOLING);
        }

        // 记下本次出手的 tick（冷却计时起点）+ 顺带驱动客户端的"动作"动画。
        // 🔴 必须写在 fake.attack()【之前】（2026-09-29 修复"慢速武器高速连击"）：
        //    attack() 走的是【武器自己的代码】—— 模组武器常在 onLeftClickEntity 里
        //    自结伤害并返回 true ⇒ CommonHooks.onPlayerAttackTarget 返回 false ⇒
        //    Player#attack 第一行就提前返回；被事件取消 / 抛异常同理。
        //    写在 attack() 之后的记录就【永远执行不到】⇒ 下 tick last == null ⇒
        //    判成"没打过"立即再打 ⇒ 冷却闸门形同虚设，每 tick 一刀。
        //    📌 同一批武器的伴生症状"不扣耐久"是同一根源的【旁证】：自结伤害的武器
        //    不走原版 hurtEnemy ⇒ 不掉耐久 ⇒ 也因此不会被 writeBack 的 durability
        //    差异救回来。
        //
        // ⭐ target 写【目标生物的所在格】而不是 null —— 客户端据此两件事：
        //   ① 有记忆的：走"瞬现到目标位 + 缩放脉冲"（与活工具的交互动画同款）
        //   ② 无记忆的：把攻击环摆到目标处（见 LivingToolModelRenderer#renderAttackRing）
        //   ⇒ 取【包围盒中心】所在格（而非 blockPosition()）—— 后者是脚下方块，
        //     大型生物会让环沉到脚底。
        // ⚠️ 两端都要写：weapon 是容器里的实时栈（就地生效），held 是写回槽位用的副本。
        LivingToolAction action =
            new LivingToolAction(now, BlockPos.containing(target.getBoundingBox().getCenter()));
        LivingToolAction.set(weapon, action);
        LivingToolAction.set(wielder.held(), action);

        wielder.fake().attack(target);

        return new AttackResult(wielder.held(), Outcome.ATTACKED);
    }

    /**
     * 假玩家出手【不做横扫】—— 出手语义是「直连目标各打一刀」，溅射不在管线承诺内。
     *
     * <p>原版横扫会伤害目标包围盒外扩 1 格内的所有「非友军」生物
     * （{@code Player#attack} 的 sweep 段，过滤条件只有 {@code isAlliedTo}）。
     * {@link LivingToolFakePlayer#isAlliedTo} 已豁免所有玩家（2026-10-23 收口 ②），
     * 但结盟判定是<b>队伍制</b>，表达不了「这个非玩家实体是我的载体」——
     * 而出手原点 = 宿主位置（{@code prepareWielder} 把假玩家摆在载体眼睛），
     * 补刀时载体贴着目标 ⇒ <b>必在横扫框内</b>：女仆被自己背包武器的横扫打伤，
     * 主人的宠物 / 周围村民同理。</p>
     *
     * <p>⭐ 官方挂点 {@link SweepAttackEvent}：被扫伤害 / 扫击音效 / 横扫粒子是
     * 同一个 if 块，拦伤害事件拦不住后两者 ⇒ 只能在这里整段关。</p>
     *
     * <p>⚠️ 原版横扫条件被出手架设<b>恒满足</b>：{@code prepareWielder} 恒
     * {@code setOnGround(true)} + 冷却闸门保证满充能 + 剑类支持 {@code SWORD_SWEEP}
     * ⇒ 不关就是每刀必扫。重锤冲击（{@code MaceItem} 的落地 AoE）不走本事件，
     * 与玩家豁免同依赖 {@code isAlliedTo} ⇒ 载体仍会被重锤波及，属已知边界。</p>
     */
    @SubscribeEvent
    public static void onSweepAttack(SweepAttackEvent event) {
        if (event.getEntity() instanceof LivingToolFakePlayer) {
            event.setSweeping(false);
        }
    }

    /**
     * 沿攻击记忆射线找目标生物（{@code D2}：用官方 {@code ProjectileUtil}）。
     *
     * <p>⭐ <b>不能隔墙攻击</b>：先沿射线查有没有方块，方块比实体更近 ⇒ 放弃。
     * 否则会出现"隔着墙把后面的怪打死"（实体检测是不看方块的）。</p>
     *
     * <p>⭐ <b>能打什么</b>见 {@link #isAttackableByLivingWeapon} —— 那里显式收窄了目标
     * （非生物 / 玩家 / 盔甲架 / 主人的宠物一律不打）。</p>
     */
    @Nullable
    private static EntityHitResult findAttackTarget(LivingToolMemory.AttackMemory attack, Vec3 origin,
                                                    Vec3 end, Set<BlockPos> hostBlocks,
                                                    LivingToolFakePlayer fake, ServerLevel level) {
        Vec3 delta = end.subtract(origin);
        if (delta.lengthSqr() < 1.0E-6) {
            return null;
        }
        // 与录制端一致地截断扫描长度（防模组放大后扫出超远目标）
        double length = Math.min(delta.length(), MAX_SCAN_LENGTH);
        Vec3 to = origin.add(delta.normalize().scale(length));

        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
            level,
            fake,
            origin,
            to,
            fake.getBoundingBox().inflate(length),
            e -> isAttackableByLivingWeapon(e, fake.getUUID()));

        if (hit == null) {
            return null;
        }

        // 隔墙检测：射线上更近处有方块 ⇒ 打不到。
        // ⚠️ 必须传 hostBlocks（排除宿主自己）—— 容器形态下射线起点埋在容器方块内部，
        //    不排除的话第一个命中的就是"自己的家" ⇒ 永远判成隔墙 ⇒ 【永远打不出来】。
        BlockPos blocker = scanForTarget(origin, end, hostBlocks, level);
        if (blocker != null
            && origin.distanceToSqr(Vec3.atCenterOf(blocker)) < origin.distanceToSqr(hit.getLocation())) {
            return null;
        }

        // R2：蹲下录过生物类型的话，类型不匹配就不打（与挖掘侧 L4/L8 同款终止条件）
        if (!attack.matches(hit.getEntity().getType())) {
            return null;
        }
        return hit;
    }

    /**
     * 活武器<b>可以打哪些目标</b> —— 显式收窄，不能只靠 {@code isAttackable()}。
     *
     * <p>⭐ <b>为什么必须自己判</b>：{@code Entity#isAttackable()} <b>默认返回 {@code true}</b>
     * （只有掉落物等极少数 override 成 {@code false}）⇒ 光靠它<b>几乎挡不住任何东西</b>。
     * 少了下面的判据，活剑会去砍<b>盔甲架、玩家的船与矿车</b>。</p>
     *
     * <ul>
     *   <li>{@code LivingEntity} —— 排除船 / 矿车 / 掉落物这类<b>非生物</b></li>
     *   <li>排除 {@code Player} —— <b>含主人</b>：宿主常常就是玩家本人，<b>绝不能误伤</b>。
     *       ⭐ 这一条连带排除了 {@code fake} 自己与旁观者（FakePlayer 也是 {@code Player} 子类），
     *       故<b>不需要</b>再单独判 {@code e != fake} / {@code !e.isSpectator()}</li>
     *   <li>排除 {@code ArmorStand} —— 它是 {@code LivingEntity} 且 {@code isAttackable()} 为 true</li>
     *   <li>排除<b>主人驯服的宠物</b> —— 否则会打自己的狼 / 猫</li>
     * </ul>
     *
     * <p>⚠️ 由此可得一个<b>硬约束</b>：活武器<b>不支持 PVP</b> —— 所有玩家一律不打。
     * 将来要放开，必须先定义"敌对关系"判据（谁算敌人）。</p>
     *
     * @param ownerUuid 武器主人的 UUID（假玩家的 {@code getUUID()} 即主人）—— 宠物判据用它；
     *                  {@code null} = 无主人，宠物判据自然不命中
     */
    private static boolean isAttackableByLivingWeapon(Entity entity, @Nullable UUID ownerUuid) {
        if (!(entity instanceof LivingEntity) || entity instanceof Player
            || entity instanceof ArmorStand) {
            return false;
        }
        if (entity instanceof OwnableEntity owned && ownerUuid != null
            && ownerUuid.equals(owned.getOwnerUUID())) {
            return false;   // 主人自己驯服的宠物
        }
        return entity.isAttackable();
    }

    /**
     * 让 FakePlayer <b>看向</b>记忆射线的方向。
     *
     * <p>⭐ <b>为什么必须这一句</b>：法杖 / 枪械这类模组的物品，几乎都是读
     * {@code player.getLookAngle()}（或 {@code getViewVector}）来决定朝哪施放 ——
     * 只 {@code setPos} 不设朝向的话，它们会朝 FakePlayer 当前那套残留朝向施放。</p>
     *
     * <p>⭐ <b>用官方 {@code LivingEntity#lookAt(Anchor, Vec3)}，不要自己反解</b>
     * （2026-09-24 审查改用）：官方版本除了设 {@code XRot / YRot} 外，还会同步</p>
     * <ul>
     *   <li>{@code yHeadRot} —— 部分模组读的是头部朝向</li>
     *   <li>{@code yBodyRot / yBodyRotO} —— 身体朝向（{@code LivingEntity} 覆写里补的）</li>
     *   <li>{@code xRotO / yRotO} —— <b>上一帧值</b>；⚠️ 手写反解会漏掉 ⇒
     *       客户端插值时朝向会"甩一下"</li>
     * </ul>
     *
     * <p>⭐ <b>Anchor 必须传 {@code FEET}</b>：起点取<b>实体脚部</b> = 我们 {@code setPos} 的
     * {@code origin}，与记忆射线的起点定义一致。
     * ⚠️ 用 {@code EYES} 会偏高约 1.6 格 ⇒ 近距离目标的角度偏差很明显。</p>
     */
    private static void faceTarget(LivingToolFakePlayer fake, Vec3 origin, Vec3 end) {
        if (end.distanceToSqr(origin) < 1.0E-6) {
            return;
        }
        fake.lookAt(EntityAnchorArgument.Anchor.FEET, end);
    }

    /**
     * 求<b>挖掘</b>记忆射线的命中目标 ——
     * <b>回放与客户端可视化共用的唯一判据来源</b>（{@code L48}）。
     *
     * <p>⚠️ <b>客户端不要自己重算</b>：服务端这套判据有「宿主黑名单 / 流体 / 形状求交」三层
     * （见 {@link #scanForTarget}），在客户端复刻<b>必然逐步走偏</b> —— 已实测踩过一次：
     * {@code L47} 容器起点埋在方块里，客户端 {@code clip} 立刻自命中 ⇒ 光带缩成一个点。
     * 改为<b>服务端算完把结果同步给客户端</b>，客户端只负责画。</p>
     */
    @Nullable
    public static BlockPos resolveDigTarget(@Nullable LivingToolMemory.RayMemory ray, Vec3 origin,
                                            Set<BlockPos> hostBlocks, ServerLevel level) {
        if (ray == null) {
            return null;
        }
        Vec3 end = ray.endpointFrom(origin);
        BlockPos target = scanForTarget(origin, end, hostBlocks, level);
        if (target == null) {
            // 路径上没有外部目标 —— 若射线终点就落在宿主自身，则允许挖自己的家（{@code L42}）。
            // 触发场景：玩家录了「很短」的记忆（典型是挖头顶的方块，眼睛到方块仅约 0.4 格），
            // 回放时终点仍在宿主方块内。玩家主动为之，视为玩法而非异常。
            BlockPos endPos = BlockPos.containing(end);
            if (hostBlocks.contains(endPos) && !isOpenSpace(level, endPos)) {
                target = endPos;
            }
        }
        return target;
    }

    /**
     * 求<b>交互</b>记忆射线的命中目标（同 {@link #resolveDigTarget}，但<b>不含</b>
     * {@code L42} 的"挖自己的家"兜底 —— 交互侧没有这条规则）。
     */
    @Nullable
    public static BlockPos resolveUseTarget(@Nullable LivingToolMemory.RayMemory ray, Vec3 origin,
                                            Set<BlockPos> hostBlocks, ServerLevel level) {
        if (ray == null) {
            return null;
        }
        return scanForTarget(origin, ray.endpointFrom(origin), hostBlocks, level);
    }

    /**
     * 沿记忆射线逐格扫描，返回第一个「非空气、且不在黑名单」的方块。
     *
     * <p><b>为什么不用 {@code level.clip()}</b>：clip 不支持"跳过某些方块"，
     * 而容器形态下射线起点（宿主方块中心）位于方块内部，clip 必然先命中宿主自己，
     * 于是需要"移出宿主"之类的补丁。改成逐格扫描后：
     * <ul>
     *   <li><b>黑名单直接无视</b> —— 天然支持（本方法的核心）</li>
     *   <li>起点在方块内也不受影响</li>
     *   <li>仍然是沿真实路径，<b>不会隔空挖</b></li>
     * </ul>
     * 代价是精度略低于 clip（0.1 格步进），对"挖哪一格"的判定完全够用。</p>
     *
     * @param blacklist 不受影响的方块（当前传的是宿主自身，可按需扩展）
     * @return 目标方块；{@code null} = 路径上无可挖方块（对应 {@code L7} 的"没方块就停"）
     */
    @Nullable
    private static BlockPos scanForTarget(Vec3 origin, Vec3 end, Set<BlockPos> blacklist, ServerLevel level) {
        Vec3 delta = end.subtract(origin);
        double rawLength = delta.length();
        if (rawLength < 1.0E-6) {
            return null;
        }
        // ⚠️ 只截断【扫描距离】，方向仍用【原始长度】归一化（保证单位向量）
        double length = Math.min(rawLength, MAX_SCAN_LENGTH);
        Vec3 dir = delta.scale(1.0 / rawLength);
        Vec3 to = origin.add(dir.scale(length));

        // ⭐ 用【原版的体素遍历】(BlockGetter#traverseBlocks)，而不是自己按固定步长采样：
        //    官方每次循环跳到【下一个格子边界】⇒ 复杂度 = 穿过的格子数；
        //    自己用固定步长（0.1 格）则同一格会被重复访问约 10 次 —— 慢一个数量级，且不更准。
        //
        //    ⭐ tester 返回 null 就继续下一格 ⇒ 黑名单（宿主自己）照样能塞进来，
        //       所以这次换成官方算法【没有】丢掉我们的特殊需求。
        return BlockGetter.traverseBlocks(origin, to, level, (lv, pos) -> {
            if (blacklist.contains(pos)) {
                return null;   // 宿主自己：直接无视，继续往外找
            }
            if (isOpenSpace(lv, pos)) {
                return null;   // 空气 / 纯流体：不是挖掘目标
            }
            // ⭐ 形状求交 —— 只有射线【真的穿过该格的形状】才算命中。
            //    少了这一步，只按"格子非空气"判定会出错：非满高方块（半砖 / 台阶 / 楼梯）
            //    只占格子的下半，而射线可能从它的【上半格空气部分】穿过。
            //    这正是"客户端 clip 画得出线、服务端却当成命中半砖"的分歧来源。
            //    ⚠️ 必须与客户端可视化用同一套判据（客户端走 level.clip = 形状求交）。
            VoxelShape shape = lv.getBlockState(pos).getShape(lv, pos);
            return shape.clip(origin, to, pos) != null ? pos.immutable() : null;
        }, lv -> null);   // 走完全程都没命中 ⇒ null
    }

    /**
     * 该位置对射线而言是否「可穿过」—— 空气，或<b>纯流体</b>（水 / 岩浆）。
     *
     * <p>⚠️ <b>不能只用 {@code level.isEmptyBlock()}</b>（它判的是 {@code isAir()}）：
     * <b>水方块不是空气</b>。掉落物泡在水里时，射线会在 {@code t=0} 就命中水、
     * 或者在水下被水体挡住，表现为<b>"在水里不挖"</b>。</p>
     *
     * <p>判据用「<b>有流体且无碰撞箱</b>」而不是「有流体」，是为了不误伤
     * <b>充水方块</b>（waterlogged 台阶 / 楼梯）—— 它们同样持有流体状态，
     * 但有碰撞箱，属于应当可挖的目标。</p>
     */
    private static boolean isOpenSpace(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return true;
        }
        return !state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }
}

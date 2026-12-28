package com.qiqi.li.living.transfer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import javax.annotation.Nullable;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.transfer.internal.ItemFilterComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 槽位交互注册表 + 统一分发器 —— 活漏斗「货物 × 目标槽」替代语义的唯一入口。
 *
 * <h3>调用点只有两处，且与具体交互无关</h3>
 * <table>
 *   <tr><th>场景</th><th>入口</th><th>货物已知？</th></tr>
 *   <tr><td>容器内 / 跨容器推送 / 邻居间直传</td>
 *       <td>{@link #tryInteract(SlotAccessor, ItemStack, ItemStack, Level, BlockPos)}</td>
 *       <td>是（源槽或模拟提取结果）</td></tr>
 *   <tr><td>跨容器拉取（源在邻居容器）</td>
 *       <td>{@link #tryInteractFromNeighbor(IItemHandler, BlockPos, ItemStack, Level, FilterData, BlockPos)}</td>
 *       <td>否（需遍历邻居槽位找匹配的货物）</td></tr>
 * </table>
 *
 * <p>三处传输分支（{@code TransferPipeline.executeInContainer}、
 * {@code CrossContainerTransfer.tryPushToNeighbor}、{@code pullFromNeighbor}）
 * 都只调上面两个方法之一——<b>新增交互零调用点改动</b>。这是对 2026-09-15
 * 「拉取方向漏施肥分支」那次 bug 的结构性修复：漏一处调用点的机会从
 * 「每个新交互一次」降为「每个调用点一次」，且已有单测逐方向钉住。</p>
 *
 * <h3>协议</h3>
 * 模拟优先（{@code simulateExtract} 试算 → 生效 → 真 {@code extract} 扣货），
 * 与 GUI 活骨粉右键、容器内管道、跨容器两方向完全同款：交互不生效则
 * <b>不扣货、不设冷却</b>，调用方继续走通用插入。
 *
 * <p><b>货物准入</b>：两个入口都先过 {@link #isEligibleCargo}——活物品不作货物
 * （活箱子/活末影箱除外）。施肥属传输语义，故<b>活骨粉（活物品）不会被漏斗施肥</b>；
 * 活骨粉的手动用途在 GUI 右键（那里本就要求活化）。</p>
 *
 * <h3>顺序与未命中兜底</h3>
 * <p>注册表按 {@link SlotInteraction#priority()} 升序**稳定排序**（数值小的先匹配，相同
 * 优先级保持注册顺序）⇒ 不同优先级的匹配结果与注册先后无关；注册表在注册时重建为不可变
 * 快照，热路径迭代无锁。</p>
 * <p>未命中 / 命中但 {@code interact} 返回 false / 源槽模拟提取为空 ⇒ 三个入口都返回
 * {@code false}（不扣货、不设冷却、不产生其它副作用），由调用方回落各自的通用传输路径
 * 兜底（容器内通用插入、跨容器推送通用插入、跨容器拉取通用拉取）——分发器不在这里重做插入。</p>
 *
 * <h3>扩展方式</h3>
 * <pre>{@code
 * // 1. 实现 SlotInteraction（matches 纯谓词 + interact 就地改 target + equals 零空转）
 * // 2. 注册（领域在自己的 *Registration 里调用，不设内置静态块）
 * SlotInteractions.register(new MyInteraction());
 * }</pre>
 */
public final class SlotInteractions {

    /** 交互条目：按 priority 升序稳定排序后重建的不可变快照（热路径无锁迭代）。 */
    private static final Object ORDER_LOCK = new Object();
    private static volatile List<SlotInteraction> ORDERED = List.of();
    private static final Comparator<SlotInteraction> ORDER =
        Comparator.comparingInt(SlotInteraction::priority);

    static {
        // ⚠️ 领域交互（骨粉 → 活耕地 / 活树苗）**不在这里注册**（2026-10-08：transfer 不再认识领域）——
        // 由 FarmlandRegistration / SaplingRegistration 调 register(...) 登记。
    }

    private SlotInteractions() {}

    /**
     * 注册一条槽位交互。重复注册同一组合时按 {@link SlotInteraction#priority()} 与注册顺序
     * 先到者优先（调用方无需去重）。
     */
    public static void register(SlotInteraction interaction) {
        Objects.requireNonNull(interaction, "interaction");
        synchronized (ORDER_LOCK) {
            List<SlotInteraction> next = new ArrayList<>(ORDERED);
            next.add(interaction);
            next.sort(ORDER);
            ORDERED = List.copyOf(next);
        }
    }

    /** 稳定排序：数值小的在前，相同优先级保持注册顺序（包级可见供测试）。 */
    static List<SlotInteraction> sortByPriority(List<SlotInteraction> input) {
        List<SlotInteraction> copy = new ArrayList<>(input);
        copy.sort(ORDER);
        return copy;
    }

    /** 测试专用：当前注册表快照（按生效顺序，不可变）。 */
    static List<SlotInteraction> snapshotForTest() {
        return ORDERED;
    }

    /** 测试专用：替换注册表内容（隔离 / 恢复，避免静态表跨测试污染；同样按优先级排序）。 */
    static void replaceForTest(List<SlotInteraction> interactions) {
        synchronized (ORDER_LOCK) {
            ORDERED = List.copyOf(sortByPriority(interactions));
        }
    }

    /**
     * <b>活漏斗的货物准入规则（唯一定义点）</b>：活物品不作货物——活箱子/活末影箱除外
     * （它们是<b>存储容器</b>，可被展开为虚拟存储参与搬运）。
     *
     * <p>⚠️ <b>「例外」的确切语义</b>（2026-10-08 澄清，曾被措辞误导）：放行活箱子/活末影箱
     * <b>不是</b>因为「箱子这个物品可以被搬走」，而是因为它们所代表的<b>槽位</b>可以被展开为
     * 一个存储视图——作源时 {@code LivingChestAccessor.simulateExtract} 取的是箱子<b>内部</b>
     * （{@code CONTAINER} 组件）的物品、作目标时写的是<b>内部</b>；<b>箱子本体自始至终不被移动</b>。
     * 活末影箱同理（作源按路由取货、作目标注册路由）。判断时必须回到 Accessor 的实际读写对象。</p>
     *
     * <p>这是「活物品隔离」在传输层的表述：活物品不被其它活物品当普通物品处理
     * （不传输、不熔炼、不作为燃料）。传输层（{@code TransferPipeline.isTransferableSource}）
     * 与交互层（本类的两个入口）<b>共用这一份定义</b>，避免规则两处漂移。</p>
     *
     * <p><b>为什么交互层也要过这道门</b>（2026-09-15 用户定案）：施肥的语义是
     * 「活漏斗用<b>传输能力</b>把骨粉送进活耕地」——它是传输语义，因此必须受漏斗
     * 自己的货物规则约束。活骨粉是活物品 ⇒ 不是合法货物 ⇒ 漏斗不给它施肥
     * （活骨粉的手动用武之地在 GUI 右键，那里本就要求活化）。</p>
     */
    public static boolean isEligibleCargo(ItemStack stack) {
        if (!LivingItemManager.isLivingItem(stack)) return true;
        return ContainerLikeItems.isContainerLike(stack);
    }

    /**
     * 纯谓词查询：是否存在能接管该组合的交互。
     *
     * <p>无副作用、不创建 Accessor。真正的分配节省在<b>拉取方向</b>
     * （{@link #tryInteractFromNeighbor}）：它在建邻居槽 Accessor <b>之前</b>筛，
     * 绝大多数组合不匹配，每轮最多省 27 次（邻居槽数）。容器内路径
     * （{@code TransferPipeline}）的源槽 Accessor 更早创建、且下方通用路径要复用，
     * 故那里的调用只是廉价早退，不省分配。</p>
     *
     * <p>已内建货物准入（{@link #isEligibleCargo}）：非法货物（活物品，非箱类）恒 false。</p>
     */
    public static boolean canInteract(ItemStack cargo, ItemStack target) {
        if (cargo.isEmpty() || target.isEmpty()) return false;
        if (!isEligibleCargo(cargo)) return false;
        for (SlotInteraction interaction : ORDERED) {
            if (interaction.matches(cargo, target)) return true;
        }
        return false;
    }

    /**
     * 已知货物：源 Accessor + 货物栈 + 目标槽物品。
     *
     * <p>用于容器内管道、跨容器推送、邻居间直传（三者货物都是现成的）。
     * 返回 true 表示某条交互已生效并扣货——调用方应同步涉及槽位并结束本轮传输
     * （漏斗 tick 自然设冷却：一次交互 = 一次传输）。</p>
     *
     * <p>调用方若需避免无谓的 Accessor 分配，可先用 {@link #canInteract} 做廉价筛选。</p>
     *
     * <p>按优先级稳定顺序尝试：命中但 {@code interact} 返回 false / 源槽模拟提取为空 ⇒
     * 继续下一条；全部未命中或不生效 ⇒ 返回 false（不扣货、不设冷却），<b>由调用方回落
     * 通用传输</b>。</p>
     *
     * @param source 源槽 Accessor（承载模拟优先协议；过滤器已在其内部生效）
     * @param cargo  源槽货物（真实槽位物品，用于 matches 筛选）
     * @param target 目标槽物品（BE 容器实时引用，交互就地修改）
     * @param origin 掉落掷骰原点（{@code ContainerContext#lootOrigin()}）；{@code null} = 无从确定
     *               ⇒ 不进入任何交互（不扣货、不设冷却），⚠️ 不得回落 {@code BlockPos.ZERO}
     */
    public static boolean tryInteract(SlotAccessor source, ItemStack cargo, ItemStack target, Level level,
                                      @Nullable BlockPos origin) {
        if (source == null || cargo.isEmpty() || target.isEmpty()) return false;
        if (!isEligibleCargo(cargo)) return false;   // 活物品不作货物（隔离规则，唯一定义点）
        if (!(level instanceof ServerLevel serverLevel)) return false;
        if (origin == null) return false;

        for (SlotInteraction interaction : ORDERED) {
            if (!interaction.matches(cargo, target)) continue;
            int amount = interaction.consumeAmount();
            // 模拟优先：先试算，交互生效才真扣（源不足/被过滤 → 空栈 → 交给下一条）
            ItemStack simulated = source.simulateExtract(amount);
            if (simulated.isEmpty()) continue;
            if (interaction.interact(simulated, target, serverLevel, origin)) {
                source.extract(amount, null);
                return true;
            }
        }
        return false;
    }

    /**
     * 未知货物（跨容器拉取）：遍历邻居槽位，找能接管目标槽的货物。
     *
     * <p>拉取方向没有「源槽」——源在邻居容器里，货物得自己找。因此这里对每个
     * 邻居槽位先跑 {@link #canInteract} 廉价筛选（纯谓词，纳秒级），命中才创建
     * 邻居槽 Accessor 并走模拟优先协议。筛选已内建<b>货物准入</b>
     * （{@link #isEligibleCargo}）：活骨粉这类活物品不是合法货物，恒被拒
     * ——施肥属传输语义，受漏斗自己的货物规则约束（2026-09-15 用户定案）。</p>
     *
     * @param filter 邻居槽 Accessor 的过滤数据（漏斗黑白名单，在源侧生效）
     * @param origin 掉落掷骰原点（目标所在容器的 {@code lootOrigin()}）；{@code null} = 无从确定
     *               ⇒ 不进入任何交互（不扣货、不设冷却）
     */
    public static boolean tryInteractFromNeighbor(IItemHandler neighborHandler, BlockPos neighborPos,
                                                  ItemStack target, Level level, FilterData filter,
                                                  @Nullable BlockPos origin) {
        if (target.isEmpty()) return false;
        if (!(level instanceof ServerLevel)) return false;
        if (origin == null) return false;

        Container container = ContainerContext.getContainer(level, neighborPos);
        for (int i = 0; i < neighborHandler.getSlots(); i++) {
            ItemStack cargo = neighborHandler.getStackInSlot(i);
            if (cargo.isEmpty() || !canInteract(cargo, target)) continue;
            if (container != null && !container.canTakeItem(container, i, cargo)) continue;
            if (filter != null && !ItemFilterComponent.allows(filter, cargo)) continue;
            SlotAccessor source = SlotAccessorFactory.createForNeighbor(neighborHandler, i, filter, level, neighborPos);
            if (tryInteract(source, cargo, target, level, origin)) return true;
        }
        return false;
    }
}

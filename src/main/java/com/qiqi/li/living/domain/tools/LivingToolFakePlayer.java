package com.qiqi.li.living.domain.tools;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * 活工具回放用的假玩家（{@code L24}/{@code L25}）。
 *
 * <p>为什么需要它：原版破坏速度 {@code BlockState#getDestroyProgress(Player, ...)} 依赖
 * {@code Player}（手持物品、效率附魔、药水、着地状态都从 Player 读）。
 * 而容器 / 掉落物形态的活工具没有玩家 —— 故借一个 FakePlayer，把活工具放进它的主手，
 * 让<b>原版自己去算</b>，效率附魔、材质门槛、掉落判定全部自然生效。</p>
 *
 * <p>关键技巧 —— <b>过领地 / 保护插件</b>：
 * 覆写 {@code GameProfile#getId()} 与 {@code getUUID()} 返回<b>主人</b>的真实 UUID，
 * 保护插件按 UUID 判权限时会把它认成那个玩家（其它模组的假玩家实现同款做法）。</p>
 *
 * <p>⚠️ 继承 NeoForge 的 {@link FakePlayer}，它已阉割掉一批玩家能力（{@code L25 详解}）：
 * {@code tick()} 空实现、无敌、不收发网络包、不计统计进度、{@code isFakePlayer()==true}。
 * 其中 <b>{@code tick()} 是空的</b>意味着破坏进度不会自动推进 —— 必须我们自己推进（{@code L27}）。</p>
 */
public class LivingToolFakePlayer extends FakePlayer {

    /** 无主人（自动活化等场景）时的回退 UUID，取一个固定的常量以保证可预期。 */
    public static final UUID FALLBACK_UUID = UUID.fromString("1a7e5c30-0d21-4f1a-9c3e-6b8d2f5a7c11");

    @Nullable
    private final UUID owner;

    /** 上一次经 {@link #equipTool} 装配的工具，用于回收它留下的附魔属性修饰符。 */
    private ItemStack lastEquipped = ItemStack.EMPTY;

    public LivingToolFakePlayer(ServerLevel level, @Nullable UUID owner) {
        super(level, new OwnerGameProfile(owner));
        this.owner = owner;
        this.setNoGravity(true);   // 受控 tick：真链里的 travel 不得移动假玩家（每次回放 setPos 钉回原点）
    }

    /**
     * 把活工具装进主手 —— <b>并手动同步它附魔带来的属性修饰符</b>（{@code L46}）。
     *
     * <p>⚠️ <b>为什么不能只调 {@code setItemInHand}：</b>
     * 原版挖掘速度 {@code Player#getDigSpeed} 读的是
     * <pre>
     *   float f = this.inventory.getDestroySpeed(state);   // 工具基础速度（材质决定）
     *   if (f &gt; 1.0F) f += getAttributeValue(Attributes.MINING_EFFICIENCY);   // ← 效率附魔在这
     * </pre>
     * 而 {@code MINING_EFFICIENCY} 属性由 {@code LivingEntity#collectEquipmentChanges()}
     * 在 <b>{@code LivingEntity#tick()} 里</b>刷新。
     * {@link FakePlayer#tick()} 是<b>空实现</b>，于是属性永远不更新。</p>
     *
     * <p><b>症状</b>：效率附魔完全不起作用；同时材质门槛、精准采集却正常
     * （它们直接读 {@code getMainHandItem()} / ItemStack 组件，不走属性表）—— 这个"一半好一半坏"
     * 的现象正是本 bug 的特征。</p>
     *
     * <p>原版方法 {@code detectEquipmentUpdates()} 是 {@code private}，故此处复刻它内部的
     * 摘除 / 装配两段逻辑（同 {@code LivingEntity} 源码，仅限主手槽）。</p>
     */
    public void equipTool(ItemStack stack) {
        // ⭐ 手上的物品【每次都要更新】—— 攻击 / 挖掘会扣耐久，回放读的就是它。
        //
        // 🔴 属性修饰符【每次都摘旧装新】（2026-09-30 修复"特定武器永久白板化"）：
        //    曾用 changed 门控（同物品不重算），但属性可能被【镜像清理】误删 ——
        //    主人换手发生在容器点击（tick 之间处理），而主人的属性刷新在其后的实体 tick，
        //    竞态窗口内主人地图里的旧武器 bd/bs 会被镜像当成"非主手来源"记录；
        //    下一轮镜像清理按 id 删掉它们（与武器自身修饰符同 id！），
        //    changed=false ⇒ equipTool 不补回 ⇒ 武器永久只剩白板（伤害 1 / 攻速 4.0，
        //    表现 = 该武器 0.25s 一刀只打 1 点 + 常驻拉仇恨）。
        //    摘旧装新是幂等的（按 id 先删后加），每 tick 做一次代价可忽略 ⇒ 让它自愈。
        //
        //   【位置类附魔效果】仍只在【换了另一把】时触发：
        //   每 tick 重复触发会叠加（原版只在装备变化时触发），故保留 changed 门控。
        boolean changed = !ItemStack.isSameItem(stack, this.lastEquipped);

        removeEnchantmentModifiers(this.lastEquipped);
        this.setItemInHand(InteractionHand.MAIN_HAND, stack);
        addEnchantmentModifiers(stack);
        if (changed) {
            runLocationChangedEffects(stack);
        }
        this.lastEquipped = stack;
    }

    // ── 主人属性镜像（饰品增益 —— 2026-09-24 用户需求）─────────────────────────

    /**
     * 要镜像的属性白名单 —— 覆盖攻击侧与挖掘侧（饰品模组的主流加成点）。
     */
    private static final List<Holder<Attribute>> MIRRORED_ATTRIBUTES = List.of(
        Attributes.ATTACK_DAMAGE,       // 攻击力
        Attributes.ATTACK_SPEED,        // 攻速（冷却按它换算 ⇒ 攻速饰品直接变快出手）
        Attributes.ATTACK_KNOCKBACK,    // 击退
        Attributes.MINING_EFFICIENCY,   // 挖掘效率（效率附魔同款属性）
        Attributes.BLOCK_BREAK_SPEED    // 挖掘速度
    );

    /** 上一次镜像进来的修饰符 ID —— 每次镜像前先清掉（主人穿脱饰品 ⇒ 必须全量重算）。 */
    private final Set<ResourceLocation> mirroredModifierIds = new HashSet<>();

    /**
     * 主人是否是「无限材料」（创造模式）—— 每次 {@link #syncOwnerAttributes} 刷新。
     *
     * <p>⚠️ 必须镜像：原版 {@code ItemStack#hurtAndBreak} 用 {@code hasInfiniteMaterials()}
     * 决定扣不扣耐久、{@code consume} 决定消不消耗。假玩家默认生存（{@code instabuild=false}）
     * ⇒ 不镜像的话创造模式主人的活武器 / 主动工具会被假玩家真扣耐久（与「创造物品不掉耐久」口径相反）。</p>
     */
    private boolean ownerInfiniteMaterials;

    /**
     * 把【主人身上】的属性修饰符镜像到本 FakePlayer —— 饰品模组的增益由此生效。
     *
     * <p><b>问题</b>：饰品模组（Curios 等）的加成是往<b>玩家实体</b>的 {@code AttributeMap}
     * 上挂 {@code AttributeModifier}，而 FakePlayer 是<b>另一个实体</b>、另有一本账
     * ⇒ 活工具 / 活武器借它出手时<b>吃不到主人的任何属性增益</b>。</p>
     *
     * <p><b>解法</b>：借力不换人 —— 把主人身上白名单属性的修饰符<b>复制</b>过来（transient）：
     * 「借你的身体，不借你手里的家伙」：</p>
     * <ul>
     *   <li>⭐ <b>排除主人主手物品</b>贡献的修饰符 —— 否则主人手里那把的锋利会和活武器自己的
     *       （{@link #equipTool} 装的）<b>叠加成双倍附魔</b>。主手贡献可精确枚举
     *       （{@code stack.forEachModifier}，物品自带 + 附魔一并覆盖）；</li>
     *   <li>⭐ <b>base 值不动</b> —— 攻击力 / 攻速以活武器自身为准，镜像的只是"额外的"那部分；</li>
     *   <li>⭐ <b>重算式</b>（同 {@link #equipTool}）：每次出手 / 精算前先清后装，
     *       主人穿脱饰品下一刀自动跟上，实例跨工具共享也不残留。</li>
     * </ul>
     *
     * <p>⚠️ <b>边界</b>：只覆盖<b>属性型</b>增益。事件型（监听伤害事件、按实体实例/饰品槽判定的）
     * 吃不到 —— 那类认的是"玩家对象本身"，镜像救不了。按 <b>UUID</b> 判定的事件型本来就生效
     * （FakePlayer 的 UUID = 主人）。</p>
     *
     * @return 找到的<b>在线主人</b>（同维度）；离线 / 跨维度 / 无主人时 {@code null} ——
     *         调用方可顺手用它刷新主人名字的显示缓存（见 {@code LivingToolOwnerName#refresh}）
     */
    @Nullable
    public Player syncOwnerAttributes() {
        // ① 清掉上一轮镜像的修饰符
        for (ResourceLocation id : this.mirroredModifierIds) {
            for (Holder<Attribute> attribute : MIRRORED_ATTRIBUTES) {
                AttributeInstance instance = this.getAttributes().getInstance(attribute);
                if (instance != null) {
                    instance.removeModifier(id);
                }
            }
        }
        this.mirroredModifierIds.clear();

        // ② 找到主人 —— 离线 / 无主人（FALLBACK_UUID）⇒ 无身可借，跳过
        this.ownerInfiniteMaterials = false;
        if (this.owner == null || !(this.level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        Player owner = serverLevel.getPlayerByUUID(this.owner);
        if (owner == null) {
            return null;
        }
        this.ownerInfiniteMaterials = owner.hasInfiniteMaterials();

        // ③ 排除主人主手物品贡献的修饰符（物品自带 + 附魔，一个 API 全枚举）
        // ⭐ 再排除【假玩家当前手持物品】自己的修饰符 id（2026-09-30 修复，与 equipTool
        //    的注释同一案例）：addOrUpdate 按 id 替换 —— 主人换手竞态窗口内，主人地图里
        //    的旧武器 bd/bs 与假玩家武器自身的修饰符【同 id】，会被镜像覆盖并记录，
        //    下一轮清理又删掉 ⇒ 属性反复丢失。同名 id 一律不镜像（损失可忽略：
        //    "与武器同 id 的非主手来源"现实中不存在）。
        Set<ResourceLocation> mainHandIds = new HashSet<>();
        owner.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND,
            (attribute, modifier) -> mainHandIds.add(modifier.id()));
        if (this.lastEquipped != null) {
            this.lastEquipped.forEachModifier(EquipmentSlot.MAINHAND,
                (attribute, modifier) -> mainHandIds.add(modifier.id()));
        }

        // ④ 逐属性复制（addOrUpdate 防同 ID 冲突抛异常）
        for (Holder<Attribute> attribute : MIRRORED_ATTRIBUTES) {
            AttributeInstance from = owner.getAttributes().getInstance(attribute);
            AttributeInstance to = this.getAttributes().getInstance(attribute);
            if (from == null || to == null) {
                continue;
            }
            for (AttributeModifier modifier : from.getModifiers()) {
                if (mainHandIds.contains(modifier.id())) {
                    continue;
                }
                to.addOrUpdateTransientModifier(modifier);
                this.mirroredModifierIds.add(modifier.id());
            }
        }
        return owner;
    }

    /** 摘掉上一把工具留下的修饰符（FakePlayer 实例是跨工具共享的，不摘会叠加）。 */
    private void removeEnchantmentModifiers(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            AttributeInstance instance = this.getAttributes().getInstance(attribute);
            if (instance != null) {
                instance.removeModifier(modifier.id());
            }
        });
        // ⭐ 位置类附魔效果（EnchantmentLocationBasedEffect）—— 原版在同一处调用，我们此前漏了。
        //    ⚠️ 原版内置几乎不用它，主要为模组服务；但既然有官方入口就补上。
        EnchantmentHelper.stopLocationBasedEffects(stack, this, EquipmentSlot.MAINHAND);
    }

    /**
     * 触发<b>位置类附魔效果</b>（{@code EnchantmentLocationBasedEffect}）。
     *
     * <p>⭐ 官方入口：{@code EnchantmentHelper.runLocationChangedEffects(ServerLevel, ItemStack, LivingEntity, EquipmentSlot)}，
     * 原版在 {@code LivingEntity#handleEquipmentChanges} 里调用 —— 我们此前只复刻了属性部分，漏了这一句。</p>
     *
     * <p>⚠️ 必须由 {@code equipTool} 的 {@code changed} 分支调用 ⇒ <b>不能每 tick 触发</b>。</p>
     */
    private void runLocationChangedEffects(ItemStack stack) {
        if (stack.isEmpty() || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        EnchantmentHelper.runLocationChangedEffects(serverLevel, stack, this, EquipmentSlot.MAINHAND);
    }

    /** 加上当前工具附魔提供的修饰符（效率 → {@code MINING_EFFICIENCY} 等）。 */
    private void addEnchantmentModifiers(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            AttributeInstance instance = this.getAttributes().getInstance(attribute);
            if (instance != null) {
                instance.removeModifier(modifier.id());
                instance.addTransientModifier(modifier);
            }
        });
    }

    /** 镜像主人的创造标记（见 {@link #ownerInfiniteMaterials}）。 */
    @Override
    public boolean hasInfiniteMaterials() {
        return this.ownerInfiniteMaterials;
    }

    /**
     * 权限判定走这个，必须返回主人 UUID。
     *
     * <p>注意 {@code super.getUUID()}（实体 UUID）与 GameProfile 的 id 不是一回事，
     * 所以这里必须显式覆写 —— 其它模组的假玩家实现同样如此。</p>
     */
    @Override
    public UUID getUUID() {
        return owner == null ? super.getUUID() : owner;
    }

    @Override
    public String getScoreboardName() {
        return "LivingTool";
    }

    // ── 受控 tick（2026-09-30 重构核心）─────────────────────────────────────
    //
    // NeoForge 的 FakePlayer 刻意把 tick() 掏空 —— 它的设计前提是"假玩家不该活着"。
    // 但活武器的"代持"语义恰恰需要一个【活着】的持械者：攻击强度计时器、物品冷却、
    // 逐槽 inventoryTick、药效衰减、装备属性刷新、蓄力推进（updatingUsingItem）
    // 全部住在真链里。此前这六样各打了一个补丁（覆写读数 / 代持 tick / 摘旧装新……），
    // 现在让假玩家【真的活一次】：由驱动器（{@link #driveWielderTick}）按 game tick 去重调用。
    //
    // ⚠️ 不 addFreshEntity 进世界 —— 不渲染、无碰撞，只在回放时被驱动；物理用
    //    noGravity + 每 tick 归零 deltaMovement 钉住（见构造器与 {@link #driveWielderTick}）。
    // ⚠️ 事件面：真链会触发 PlayerTickEvent / LivingTickEvent 等 —— 本项目内部处理器
    //    均有 isFakePlayer 或判据防护；第三方 mod 对假玩家的 tick 可见（接受并观察）。

    /**
     * 驱动器：每 game tick 至多推进一次真链（多宿主 / 辅助路径共享同一假玩家，按 game time 去重）。
     *
     * <p>🔴 <b>必须调 {@code doTick()} 而不是 {@code tick()}</b>（2026-09-30 实测踩坑）：
     * {@code ServerPlayer.tick()} 只做 ServerPlayer 侧簿记（gameMode/broadcast/criteria），
     * <b>不含 {@code super.tick()}</b> —— 真链（{@code Player.tick → LivingEntity.tick}：
     * 攻击强度计时器 / inventoryTick / 冷却 / 药效衰减 / 装备属性刷新 / 蓄力推进）
     * 在 {@code ServerPlayer.doTick()} 里，由连接器的 {@code tick() → player.doTick()} 驱动；
     * 而 FakePlayer 把连接器 tick 也掏空了 ⇒ 调 {@code tick()} 等于只跑簿记，
     * 计时器永远 0 ⇒ 攻击冷却门永远 COOLING（表现 = 武器两模式都不攻击）。</p>
     */
    public void driveWielderTick() {
        long now = this.level().getGameTime();
        if (this.lastDrivenTick == now) {
            return;
        }
        this.lastDrivenTick = now;
        this.setDeltaMovement(Vec3.ZERO);   // 钉位：travel 不得位移（noGravity 已关重力）
        this.fallDistance = 0.0F;
        this.doTick();   // 真链入口：super.tick() = Player.tick → LivingEntity.tick（内部 try-catch 兜底）
    }

    private long lastDrivenTick = Long.MIN_VALUE;

    // ── 受控 tick 的副作用边界（2026-10-23 实测收口）─────────────────────────
    //
    // 约束（违反即 bug；根因与源码行号见 living-tool-tech.md §5.7）：
    //   ① tick 期间假玩家不得从世界"收"任何东西（掉落物/经验球/箭不进它背包）→ aiStep()
    //   ② 假玩家的 AoE 不得伤任何玩家（横扫/重锤冲击一律放过）→ isAlliedTo()

    /**
     * 「无身体」占位包围盒 —— {@link #aiStep} 期间临时替换真包围盒用。
     *
     * <p>取世界底界之外的<b>退化点</b>（min == max）：任何实体都不可能与之相交
     * （正常世界没有 y &lt; -64 的东西），{@code AABB#inflate} 之后依然在虚空里
     * ⇒ 实体查询退化为一次空区段遍历
     * （{@code EntitySectionStorage#forEachAccessibleNonEmptySection} 的区段范围计算）。</p>
     */
    private static final AABB NO_BODY = new AABB(0.0, -2048.0, 0.0, 0.0, -2048.0, 0.0);

    /**
     * 受控 tick 期间【屏蔽世界接触】—— 假玩家不得从世界里"收"任何东西。
     *
     * <h3>原版行为</h3>
     * <p>{@code Player#aiStep} 末尾有一段「实体接触环」
     * （行号见 {@code libs/src/neoforge-21.1.219-merged/.../Player.java:564-586}）：</p>
     * <pre>
     *   if (this.getHealth() &gt; 0.0F &amp;&amp; !this.isSpectator()) {
     *       AABB aabb = this.getBoundingBox().inflate(1.0, 0.5, 1.0);
     *       for (Entity entity : this.level().getEntities(this, aabb)) {
     *           ... else this.touch(entity);        // → entity.playerTouch(this)
     *       }
     *   }
     * </pre>
     * <p>{@code playerTouch} 对掉落物 / 经验球 / 箭各有一条拾取路径
     * （{@code ItemEntity#playerTouch} / {@code ExperienceOrb#playerTouch} /
     * {@code AbstractArrow#playerTouch}），终点都是
     * {@code player.getInventory().add(...)}，随后物品实体被 {@code discard()}。</p>
     *
     * <h3>症状（2026-10-23 群友实测）</h3>
     * <p>假玩家坐标贴着玩家 ⇒ 玩家身边的掉落物被吸进这个【不可见的背包】再从世界抹除，
     * 表现为「打怪时掉落物一下没了，背包里也没有，小地图上也不再显示」。
     * 玩家自己背包满不满毫无关系（小偷是假玩家）。</p>
     *
     * <p>⭐ 只有活武器会触发：{@link #driveWielderTick} 全项目仅
     * {@code LivingToolReplay#replayAttack} 一处调用（挖掘 / 交互路径不驱动 tick）
     * ⇒ 群友的控制变量实验「只有用活剑才吸物品」正与此对应。</p>
     *
     * <h3>⭐ 为什么用「临时换空包围盒」而不是逐个事件拦</h3>
     * <ul>
     *   <li>掉落物 / 经验球有 NeoForge 事件（{@code ItemEntityPickupEvent.Pre} /
     *       {@code PlayerXpEvent.PickupXp}），<b>箭没有</b>；模组实体还可能自己实现
     *       {@code playerTouch} ⇒ 事件路线天然漏</li>
     *   <li>接触环的入口判据只有包围盒一处 ⇒ 换盒一处收口，顺带还屏蔽了
     *       {@code LivingEntity#pushEntities} 对玩家身边实体的推挤</li>
     * </ul>
     *
     * <h3>为什么安全</h3>
     * <p>本覆写只包住 {@code aiStep}：{@code baseTick}（{@code isInWall} 窒息 /
     * 世界边界检查）在它之前跑、用的还是真盒子 ⇒ 与改动前逐位一致。</p>
     *
     * <p>{@code aiStep} 内部读包围盒的调用点一共 7 个，按门条件分两类：</p>
     * <ul>
     *   <li><b>无门条件、每 tick 必执行</b>（3 个）：
     *       <ul>
     *         <li>travel → {@code move → collide} —— 零位移下 {@code collide} 对
     *             零长矢量短路，且空盒在虚空 = 无碰撞，与真盒结局相同</li>
     *         <li>pushEntities —— 被屏蔽正是想要的</li>
     *         <li>接触环 —— 正是要屏蔽的</li>
     *       </ul></li>
     *   <li><b>有门条件、假玩家一辈子进不去</b>（4 个）：{@code maybeBackOffFromEdge}
     *       （{@code isShiftKeyDown()}）、{@code checkAutoSpinAttack}
     *       （{@code autoSpinAttackTicks > 0}）、{@code checkSupportingBlock}
     *       （只在 onGround 分支读盒；零位移 ⇒ {@code verticalCollisionBelow=false}
     *       ⇒ 走 else 分支）、{@code tryCheckInsideBlocks} 与灭火检查
     *       （在 {@code Entity#move} 的「实际位移」段内，零位移 ⇒ 整段不进）</li>
     * </ul>
     * <p>⭐ 基石是<b>零位移</b>：{@link #driveWielderTick} 每 tick 归零 deltaMovement，
     * 且假玩家 noGravity（{@code Entity#getGravity()} 恒 0）⇒ travel 不加重力
     * ⇒ {@code move} 拿到 (0,0,0) ⇒ 不 setPos、不产生任何碰撞标志
     * ⇒ 所有挂在位移上的读盒逻辑全部短路。</p>
     *
     * <p>{@code try/finally} 保证任何异常路径都恢复真包围盒
     * （其后的目标查找 / 攻击都要用它）。</p>
     */
    @Override
    public void aiStep() {
        AABB body = this.getBoundingBox();
        this.setBoundingBox(NO_BODY);
        try {
            super.aiStep();
        } finally {
            this.setBoundingBox(body);
        }
    }

    /**
     * 假玩家与【所有玩家】结盟 ⇒ 原版 AoE 攻击放过全部玩家。
     *
     * <h3>症状（2026-10-23 群友实测）</h3>
     * <p>原版 {@code Player#attack} 的横扫与 {@code MaceItem} 重锤冲击的 AoE
     * 都按 {@code !attacker.isAlliedTo(victim)} 豁免"自己人"，
     * 而结盟判定是<b>队伍制</b>（{@code Entity#isAlliedTo} → 比 scoreboard team）：
     * 假玩家无队伍 ⇒ 一律不豁免。于是贴身在怪旁的玩家会被自己的活武器横扫打死，
     * 死亡信息还显示成"自己打死自己"（FakePlayer 的 UUID / 名字就是主人的）。</p>
     *
     * <p>⭐ 选这里而不是拦伤害事件：横扫的伤害 / 击退 / 附魔后效（火焰附加点燃）
     * 是同一个 if 块里的一个整体，拦伤害拦不住后两者；
     * 而 AoE 的过滤条件只有 {@code isAlliedTo} 一个官方口子
     * （{@code Player.java:1320} 与 {@code MaceItem.java:170} 同款）。</p>
     *
     * <p>口径与 {@code LivingToolReplay#isAttackableByLivingWeapon} 一致：
     * <b>活武器不打任何玩家</b>（无 PVP），主人与其他玩家一视同仁。</p>
     *
     * <p>⚠️ 只放大「对玩家」一侧：对普通生物仍走 {@code super} 的队伍判定
     * ⇒ 怪的横扫伤害 / 击退不受影响。</p>
     */
    @Override
    public boolean isAlliedTo(Entity entity) {
        return entity instanceof Player || super.isAlliedTo(entity);
    }

    // ── 攻击缩放注入（per-weapon）────────────────────────────────────────
    // ⚠️ 为什么覆写 getAttackStrengthScale（2026-09-30 二次修正）：
    //    原生 attackStrengthTicker 长在【假玩家】身上 —— 共享假玩家服务 N 把武器时，
    //    它是【全体武器共用一个攻击时钟】：被动模式玩家一刀，第一把命中后原生重置，
    //    第二把在同 tick 读到 scale≈0 ⇒ COOLING ⇒ 只有最靠前的武器出手。
    //    而语义要求【每把武器一份节奏】（按各自攻速独立出手）。
    //    ⇒ 缩放由回放侧按武器自身的上次攻击记录算好，经 setAttackStrengthScale 注入；
    //      原生 ticker 仍在走（无害，覆写不读它）。
    //    受控 tick 驱动（driveWielderTick）继续承担 inventoryTick / 冷却 / 药效衰减 /
    //    装备属性刷新 —— 与本注入互不冲突。

    /** 攻击缩放比例（0~1）—— 由回放侧按【该武器自己】的上次攻击记录算好后注入。 */
    private float attackStrengthScale = 1.0F;

    @Override
    public float getAttackStrengthScale(float adjustTicks) {
        return this.attackStrengthScale;   // 傀儡的缩放由武器决定，不由共享时钟决定
    }

    /** 由回放侧注入当前武器的攻击缩放（每次 attack 前调用，调用后立即 attack，无交叉）。 */
    public void setAttackStrengthScale(float scale) {
        this.attackStrengthScale = net.minecraft.util.Mth.clamp(scale, 0.0F, 1.0F);
    }

    /**
     * 攻击冷却<b>总时长</b>（tick）—— 由物品的攻击速度属性换算，原版同源。
     * {@code ATTACK_SPEED} 异常（0 / 负数）时兜底 1，防除法失去意义。
     */
    public float getAttackCooldownTicks() {
        float delay = this.getCurrentItemAttackStrengthDelay();
        if (!Float.isFinite(delay) || delay < 1.0F) {
            return 1.0F;
        }
        return delay;
    }

    /**
     * 把主人 UUID 暴露给 {@code GameProfile#getId()} 的载体。
     *
     * <p>无主人时使用 {@link #FALLBACK_UUID}，保证 {@code getId()} 永不为 null
     * （{@code GameProfile} 语义要求）。</p>
     */
    private static class OwnerGameProfile extends GameProfile {

        @Nullable
        private final UUID owner;

        OwnerGameProfile(@Nullable UUID owner) {
            super(owner == null ? FALLBACK_UUID : owner, "LivingTool");
            this.owner = owner;
        }

        @Override
        public UUID getId() {
            return owner == null ? super.getId() : owner;
        }

        /**
         * 有主人时尽量显示其用户名，便于服主在日志 / 保护插件里辨认。
         */
        @Override
        public String getName() {
            if (owner == null) {
                return super.getName();
            }
            String lastKnown = net.neoforged.neoforge.common.UsernameCache.getLastKnownUsername(owner);
            return lastKnown == null ? super.getName() : lastKnown;
        }

        // GameProfile 的 equals/hashCode 基于 id+name，getId/getName 被覆写后必须同步覆写，
        // 否则缓存 / 集合行为会不一致（其它假玩家实现同样处理）。
        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof GameProfile other)) {
                return false;
            }
            return Objects.equals(getId(), other.getId()) && Objects.equals(getName(), other.getName());
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(getId());
            result = 31 * result + Objects.hashCode(getName());
            return result;
        }
    }
}

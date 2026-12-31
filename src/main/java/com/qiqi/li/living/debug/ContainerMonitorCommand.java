package com.qiqi.li.living.debug;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.items.IItemHandler;
import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerChunkCache;
import com.qiqi.li.living.container.ContainerLayoutResolver;
import com.qiqi.li.living.container.ContainerLivingItemHandler;
import com.qiqi.li.living.container.ItemFormContainers;
import com.qiqi.li.living.container.MenuSlotOwners;
import com.qiqi.li.living.perf.PerfMetrics;
import com.qiqi.li.living.perf.PerfReportExporter;
import com.qiqi.li.living.perf.PerfSnapshot;
import com.qiqi.li.living.util.DoubleChestPositions;
import com.qiqi.li.logging.ModLog;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 容器监控指令 —— 挂在主命令树 {@code /livingitem debug} 下（2026-09-27 整理，
 * 自 {@code /living_monitor} 迁入；对外只保留一个命令根）。
 *
 * <p>💡 <b>输出刻意保持英文硬编码、不走语言文件</b>：这是开发者排障工具
 * （输出同时进 {@code logs/latest.log} 与聊天栏），日志比对场景英文更稳，
 * 不视为待本地化遗漏。
 */
@EventBusSubscriber
public class ContainerMonitorCommand {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(
            Commands.literal("livingitem")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("debug")
                    .then(Commands.literal("monitor")
                        .then(Commands.literal("on")
                            .executes(ContainerMonitorCommand::onGlobal))
                        .then(Commands.literal("off")
                            .executes(ContainerMonitorCommand::offGlobal))
                        .then(Commands.literal("status")
                            .executes(ContainerMonitorCommand::status)))
                    .then(Commands.literal("dump_inventory")
                        .executes(ContainerMonitorCommand::dumpInventory))
                    .then(Commands.literal("container")
                        .executes(ContainerMonitorCommand::containerHealth))
                    .then(Commands.literal("cache")
                        .executes(ContainerMonitorCommand::cacheStats))
                    .then(Commands.literal("perf")
                        .executes(ContainerMonitorCommand::exportPerfReport))
            )
        );
    }

    private static int onGlobal(CommandContext<CommandSourceStack> ctx) {
        ContainerMonitor.setServer(ctx.getSource().getServer());
        ContainerMonitor.setGlobalEnabled(true);
        ctx.getSource().sendSuccess(() -> Component.literal("[Monitor] ON. Log: logs/living_item_container_monitor.log | Chat: broadcasts to ops"), false);
        return 1;
    }

    private static int offGlobal(CommandContext<CommandSourceStack> ctx) {
        ContainerMonitor.setGlobalEnabled(false);
        ctx.getSource().sendSuccess(() -> Component.literal("[Monitor] OFF."), false);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        boolean enabled = ContainerMonitor.isGlobalEnabled();
        ctx.getSource().sendSuccess(() -> Component.literal("[Monitor] " + (enabled ? "ON" : "OFF")), false);
        return 1;
    }

    /**
     * {@code /living_monitor cache} —— 输出各维度的「缓存 / 可处理 / loaded 区块」统计。
     *
     * <p>用途：验证"强制加载 / 钉住 / 逐圈外扩"是否真的发生。玩家站着不动反复采样，
     * 若 {@code loaded区块} 持续增长或明显超过视距基准，就说明有视距之外仍被加载的区块。</p>
     *
     * <p>同时写日志（{@code logs/latest.log}，logger 名见 {@code ModLog.CONTAINER}），
     * 方便事后对比多次采样。</p>
     */
    private static int cacheStats(CommandContext<CommandSourceStack> ctx) {
        var cache = ContainerChunkCache.getInstance();
        for (ServerLevel level : ctx.getSource().getServer().getAllLevels()) {
            String line = cache.describeCacheStats(level);
            ModLog.CONTAINER.info("[Cache] {}", line);
            ctx.getSource().sendSuccess(() -> Component.literal("[Cache] " + line), false);
        }
        // 跨 tick 表的规模（全服一张，与维度无关 ⇒ 只打一次）。用法：走远一圈再回来反复采样，
        // 「盖章键」应回落到稳态而不是单调上涨 ⇒ R-06 sweep 真在回收（整改计划 §6.3 实机第 3 条）。
        String lifecycle = ContainerLivingItemHandler.describeLifecycleStats();
        ModLog.CONTAINER.info("[Cache] 跨tick表 {}", lifecycle);
        ctx.getSource().sendSuccess(() -> Component.literal("[Cache] 跨tick表 " + lifecycle), false);
        return 1;
    }

    /**
     * {@code /livingitem debug container} —— 准心（8 格）对着容器做全量体检。
     *
     * <p>一次输出宿主 BE、能力面、身份解析、管道条目、槽内清单、菜单归属，供兼容排查；
     * 全程只读，诊断不得改变被诊断的状态。输出同时写 {@code logs/latest.log} 与聊天栏。</p>
     */
    private static int containerHealth(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getPlayer() instanceof ServerPlayer player)) {
            ctx.getSource().sendFailure(Component.literal("[Inspect] Player only"));
            return 0;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            ctx.getSource().sendFailure(Component.literal("[Inspect] 非服务端世界"));
            return 0;
        }

        HitResult hit = player.pick(8.0D, 1.0F, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            ctx.getSource().sendFailure(Component.literal("[Inspect] 准心 8 格内未命中方块"));
            return 0;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();

        List<String> lines = new ArrayList<>();
        var cache = ContainerChunkCache.getInstance();
        ChunkPos chunkPos = new ChunkPos(pos);
        var chunkSource = level.getChunkSource();
        boolean chunkNow = chunkSource.getChunkNow(chunkPos.x, chunkPos.z) != null;
        lines.add(String.format("[Inspect] pos=%s dim=%s ticking=%s 发现缓存=%s 待重扫=%s",
                pos.toShortString(), level.dimension().location(),
                chunkSource.isPositionTicking(chunkPos.toLong()),
                cache.isChunkDiscovered(level.dimension(), chunkPos),
                cache.isRescanPending(level.dimension(), chunkPos)));
        // 原版 chunkMap 状态：holder 是否在册、FULL chunk 是否在内存、ticket level / ChunkStatus / FullChunkStatus。
        lines.add(String.format("[Inspect] 原版状态: hasChunk=%s chunkNow=%s 调试=%s",
                chunkSource.hasChunk(chunkPos.x, chunkPos.z), chunkNow,
                chunkSource.getChunkDebugData(chunkPos)));

        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            lines.add("[Inspect] 该位置无方块实体");
            emit(ctx, lines);
            return 1;
        }

        BlockState state = be.getBlockState();
        String chestType = state.hasProperty(BlockStateProperties.CHEST_TYPE)
                ? String.valueOf(state.getValue(BlockStateProperties.CHEST_TYPE)) : "-";
        lines.add(String.format("[Inspect] BE=%s (%s) chestType=%s",
                BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()),
                be.getClass().getName(), chestType));

        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        lines.add(String.format("[Inspect] 能力面=%s handler槽位=%s",
                handler != null ? "存在" : "<缺失>", handler != null ? handler.getSlots() : "-"));

        var context = ContainerLivingItemHandler.resolveContextAt(level, pos, handler);
        if (context == null) {
            lines.add("[Inspect] 上下文为空（战利品未开启或无可用上下文）");
            emit(ctx, lines);
            return 1;
        }

        List<BlockPos> halves = DoubleChestPositions.find(level, pos);
        lines.add(String.format("[Inspect] 身份: 关联位置=%s 双箱半位find=%s",
                context.getAssociatedBlockPositions(), halves));
        var layout = context.getLayout();
        if (layout.isKnown()) {
            lines.add(String.format("[Inspect] 布局: 槽位=%d 列=%d 行=%d 来源=%s%s",
                    context.getSize(), layout.columns(), layout.rowsFor(context.getSize()),
                    layout.source(), layout.isFallback() ? "（1×1 兜底，布局未确认）" : ""));
        } else {
            lines.add(String.format("[Inspect] 布局: 槽位=%d 列=未知 行=未知 来源=%s（候选提示 %d 列，未生效）",
                    context.getSize(), layout.source(), ContainerLayoutResolver.suggestedColumns(context.getSize())));
        }
        for (BlockEntity half : context.getAssociatedBlockEntities()) {
            String halfType = half.getBlockState().hasProperty(BlockStateProperties.CHEST_TYPE)
                    ? String.valueOf(half.getBlockState().getValue(BlockStateProperties.CHEST_TYPE)) : "-";
            lines.add(String.format("[Inspect] 半位 BE=%s chestType=%s 来源列数=%s",
                    half.getClass().getName(), halfType, ItemFormContainers.columnsOfBlockEntity(half)));
        }
        lines.add("[Inspect] 管道: " + ContainerLivingItemHandler.diagnoseContainer(context));

        StringBuilder slots = new StringBuilder("[Inspect] 槽内清单:");
        int empty = 0;
        for (int i = 0; i < context.getSize(); i++) {
            ItemStack stack = context.getItem(i);
            if (stack.isEmpty()) {
                empty++;
                continue;
            }
            String suffix = "";
            if (LivingItemManager.isLivingItem(stack)) {
                List<String> funcIds = LivingItemManager.getApplicableFunctions(stack).stream()
                        .map(LivingItemFunction::getFunctionId).toList();
                suffix = " [L] 功能=" + funcIds;
            }
            slots.append(String.format("\n  slot[%d]: %s x%d%s", i, stack.getItem(), stack.getCount(), suffix));
        }
        if (empty > 0) slots.append(String.format("\n  (空槽 %d 个)", empty));
        lines.add(slots.toString());

        var menu = player.containerMenu;
        BlockPos menuPos = MenuSlotOwners.menuPosition(menu);
        lines.add(String.format("[Inspect] 菜单: %s 归属位置=%s",
                menu.getClass().getName(), menuPos == null ? "<无>" : menuPos.toShortString()));

        emit(ctx, lines);
        return 1;
    }

    /** 逐行写日志并发送聊天栏；诊断命令的统一出口。 */
    private static void emit(CommandContext<CommandSourceStack> ctx, List<String> lines) {
        for (String line : lines) {
            ModLog.CONTAINER.info(line);
            ctx.getSource().sendSuccess(() -> Component.literal(line), false);
        }
    }

    /**
     * {@code /livingitem debug perf} —— 导出离线单文件 HTML 性能报告。
     *
     * <p>页面包含内存中最近 1 小时的 60 秒窗口（{@link PerfMetrics#recentSnapshots()}）以及一个当前进行中窗口
     * （{@link PerfMetrics#snapshotCurrentWindow()}），写入 {@code logs/living_item/perf/} 下的
     * {@code livingitem-perf-<时间>.html}；不启动 HTTP 服务、不访问网络。页面中文标签面向玩家，
     * 同时内嵌 JSON 供脚本 / AI 读取。</p>
     */
    private static int exportPerfReport(CommandContext<CommandSourceStack> ctx) {
        List<PerfSnapshot> snapshots = new ArrayList<>(PerfMetrics.recentSnapshots());
        PerfSnapshot current = PerfMetrics.snapshotCurrentWindow();
        if (current.ticks() > 0) {
            snapshots.add(current);
        }
        if (snapshots.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("[Perf] 还没有性能数据，请让服务器运行一会儿再试"));
            return 0;
        }
        try {
            long nowMs = System.currentTimeMillis();
            Path file = PerfReportExporter.exportHtml(
                Path.of("logs", "living_item", "perf"), snapshots, nowMs);
            String absolute = file.toAbsolutePath().normalize().toString();
            ModLog.PERF.info("[PerfReport] 已生成离线性能报告: {}", absolute);
            boolean canOpenLocalFile = !ctx.getSource().getServer().isDedicatedServer();
            ctx.getSource().sendSuccess(() -> perfReportMessage(file, canOpenLocalFile), false);
            return 1;
        } catch (Exception e) {
            ModLog.PERF.error("[PerfReport] 生成性能报告失败", e);
            ctx.getSource().sendFailure(Component.literal("[Perf] 生成失败: " + e.getMessage()));
            return 0;
        }
    }

    /**
     * 导出成功后的聊天栏提示：路径可点击；集成服直接打开文件，专用服改为复制路径。
     *
     * <p>⚠️ {@code OPEN_FILE} 在专用服务端会被 {@code ClickEvent} 序列化过滤（NeoForge 只放行集成服），
     * 因此专用服不能挂该动作，否则消息无法正常下发。</p>
     */
    static Component perfReportMessage(Path file, boolean canOpenLocalFile) {
        String absolute = file.toAbsolutePath().normalize().toString();
        MutableComponent message = Component.literal(canOpenLocalFile
            ? "[Perf] 已生成性能报告（点击路径用浏览器打开）: "
            : "[Perf] 已生成性能报告（服务器本机路径，点击复制）: ");
        MutableComponent pathText = Component.literal(absolute).withStyle(style -> style
            .withColor(ChatFormatting.AQUA)
            .withUnderlined(true)
            .withClickEvent(new ClickEvent(
                canOpenLocalFile ? ClickEvent.Action.OPEN_FILE : ClickEvent.Action.COPY_TO_CLIPBOARD,
                absolute))
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                Component.literal(canOpenLocalFile ? "点击用浏览器打开报告" : "点击复制报告路径"))));
        return message.append(pathText);
    }

    private static int dumpInventory(CommandContext<CommandSourceStack> ctx) {
        Player player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("Player only"));
            return 0;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("=== Inventory Dump ===\n");
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty()) {
                String living = LivingItemManager.isLivingItem(stack) ? " [L]" : "";
                sb.append(String.format("  slot[%d]: %s x%d%s\n",
                    i, stack.getItem(), stack.getCount(), living));
            }
        }
        ctx.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }
}
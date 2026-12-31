package com.qiqi.li.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;

import com.qiqi.li.living.container.ContainerKind;
import com.qiqi.li.living.domain.furnace.FurnaceSegment;
import com.qiqi.li.living.domain.furnace.FurnaceSegment.FurnaceRuntime;
import com.qiqi.li.living.domain.furnace.TransformData;
import com.qiqi.li.living.domain.hopper.HopperSegment;
import com.qiqi.li.living.domain.hopper.HopperSegment.HopperRuntime;
import com.qiqi.li.living.domain.hopper.ResolvedSlotData;
import com.qiqi.li.living.domain.power.GeneratorSegment;
import com.qiqi.li.living.domain.power.LivingWaxedGeneratorData;
import com.qiqi.li.living.runtime.RuntimeSegments;

/**
 * {@link LivingItemSyncPacket} 编解码往返测试（2026-10-08，档 2 步骤 B）。
 *
 * <p><b>为什么先有它</b>：它给「runtime 片段泛化」（档 2 步骤 C）当<b>安全网</b> ——
 * 改完 C 之后，本测试的<b>断言不改一行仍须全绿</b>，即为「线上字节语义未变」的机械证明。</p>
 *
 * <p>⚠️ <b>C 之后本测试的构造方式被迫改</b>：原先用 {@code LivingItemRuntimeData.forGenerator(...)}
 * 等工厂（该类已被删除，片段定义改归各领域）。改的只是「怎么造出这个对象」，
 * <b>断言与字节布局一字未动</b> —— 这正是本条测试的证明力所在。</p>
 *
 * <p>覆盖：三组数据各自的字段往返、空数据、多槽混合、以及 key 的两种形态
 * （普通容器键 / {@code player_<uuid>}）。</p>
 */
class LivingItemSyncPacketTest {

    // ── 工具 ────────────────────────────────────────────────

    /** 编码 → 解码 往返（用真实 bytebuf，不 mock）。 */
    private static LivingItemSyncPacket roundTrip(LivingItemSyncPacket pkt) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        LivingItemSyncPacket.STREAM_CODEC.encode(buf, pkt);
        return LivingItemSyncPacket.STREAM_CODEC.decode(buf);
    }

    /** 只装发电机片段的运行时数据（档 2 后取代 {@code forGenerator}）。 */
    private static RuntimeSegments gen(LivingWaxedGeneratorData g) {
        return RuntimeSegments.EMPTY.with(GeneratorSegment.INSTANCE, g);
    }

    private static RuntimeSegments hop(int cooldown, ResolvedSlotData slot) {
        return RuntimeSegments.EMPTY.with(HopperSegment.INSTANCE, new HopperRuntime(cooldown, slot));
    }

    private static RuntimeSegments fur(int progress, int total, int burnTime, TransformData transform) {
        return RuntimeSegments.EMPTY.with(FurnaceSegment.INSTANCE,
            new FurnaceRuntime(progress, total, burnTime, transform));
    }

    private static LivingWaxedGeneratorData sampleGenerator() {
        return new LivingWaxedGeneratorData(
            20, 3, 750, 7, 1234, LivingWaxedGeneratorData.FORM_CHISELED,
            456_000L, 789_000L,
            List.of(new LivingWaxedGeneratorData.DomainSnapshot(
                20, 3, 5, 1.5, List.of(0, 6, 13), List.of(1, 2, 3))),
            1.25, 0.75, 2, List.of(100L, 200L)
        );
    }

    private static ResolvedSlotData sampleSlot() {
        return new ResolvedSlotData(4, 13, 22, 27, 9);
    }

    private static TransformData sampleTransform() {
        return new TransformData("minecraft:raw_iron", "minecraft:iron_ingot",
            "minecraft:raw_iron", 1, "minecraft:iron_ingot", 2, 200);
    }

    // ── 三组各自往返 ─────────────────────────────────────────

    @Test
    @DisplayName("仅发电机：13 个遥测字段往返一致")
    void generator_only_roundTrips() {
        var data = gen(sampleGenerator());
        var got = roundTrip(LivingItemSyncPacket.of("chest_0_64_0", Map.of(3, data)));

        var g = got.slotData().get(3).get(GeneratorSegment.INSTANCE);
        assertEquals(sampleGenerator(), g, "发电机遥测往返后应逐字段相等");
        assertNull(got.slotData().get(3).get(HopperSegment.INSTANCE), "未写的段应为 null");
        assertNull(got.slotData().get(3).get(FurnaceSegment.INSTANCE), "未写的段应为 null");
    }

    @Test
    @DisplayName("仅漏斗：cooldown + slotInfo 往返一致")
    void hopper_only_roundTrips() {
        var data = hop(42, sampleSlot());
        var got = roundTrip(LivingItemSyncPacket.of("chest_0_64_0", Map.of(7, data)));

        var h = got.slotData().get(7).get(HopperSegment.INSTANCE);
        assertEquals(42, h.cooldown());
        assertEquals(sampleSlot(), h.slotInfo());
    }

    @Test
    @DisplayName("漏斗槽位布局来源：fallbackLayout 随包往返，兜底几何重建为 1×1 单格")
    void hopper_slotInfo_fallbackLayout_roundTrips() {
        var fallback = new ResolvedSlotData(0, 1, 2, 27, 1, true);
        var got = roundTrip(LivingItemSyncPacket.of("k", Map.of(0, hop(0, fallback))));
        var info = got.slotData().get(0).get(HopperSegment.INSTANCE).slotInfo();

        assertEquals(fallback, info, "fallbackLayout 必须随包往返");
        assertTrue(info.grid().isSingleCell(), "兜底布局重建必须是 1×1 单格，不能是 1 列 27 行");
        assertEquals(27, info.grid().size(), "size 仍为真实槽数");
        assertEquals(1, info.grid().rows());

        var normal = new ResolvedSlotData(0, 1, 2, 27, 9);
        assertFalse(normal.grid().isSingleCell());
        assertEquals(3, normal.grid().rows());
    }

    @Test
    @DisplayName("旧存档 slot_info 缺 fallback_layout ⇒ 解码为非兜底")
    void slotInfo_codec_defaultsMissingFallbackToFalse() {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("host_slot", 4);
        tag.putInt("source_slot", 13);
        tag.putInt("target_slot", 22);
        tag.putInt("container_size", 27);
        tag.putInt("container_width", 9);

        var parsed = ResolvedSlotData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag).getOrThrow();
        assertEquals(new ResolvedSlotData(4, 13, 22, 27, 9), parsed);
        assertFalse(parsed.fallbackLayout());
    }

    @Test
    @DisplayName("漏斗无槽位信息（slotInfo = null）：标志位往返正确")
    void hopper_withoutSlotInfo_roundTrips() {
        var data = hop(11, null);
        var got = roundTrip(LivingItemSyncPacket.of("chest_0_64_0", Map.of(1, data)));

        assertEquals(11, got.slotData().get(1).get(HopperSegment.INSTANCE).cooldown());
        assertNull(got.slotData().get(1).get(HopperSegment.INSTANCE).slotInfo(),
            "slotInfo 为 null 必须能往返（布尔标志位不能丢）");
    }

    @Test
    @DisplayName("仅熔炉：progress/total/burnTime + transform 往返一致")
    void furnace_only_roundTrips() {
        var data = fur(37, 200, 1600, sampleTransform());
        var got = roundTrip(LivingItemSyncPacket.of("chest_0_64_0", Map.of(5, data)));

        var f = got.slotData().get(5).get(FurnaceSegment.INSTANCE);
        assertEquals(37, f.progress());
        assertEquals(200, f.total());
        assertEquals(1600, f.burnTime());
        assertEquals(sampleTransform(), f.transform());
    }

    @Test
    @DisplayName("熔炉无配方缓存（transform = null）：标志位往返正确")
    void furnace_withoutTransform_roundTrips() {
        var data = fur(1, 0, 0, null);
        var got = roundTrip(LivingItemSyncPacket.of("chest_0_64_0", Map.of(2, data)));

        assertNull(got.slotData().get(2).get(FurnaceSegment.INSTANCE).transform());
    }

    // ── 边界 ────────────────────────────────────────────────

    @Test
    @DisplayName("空快照（EMPTY）：三组全 null，可往返")
    void emptyData_roundTrips() {
        var got = roundTrip(LivingItemSyncPacket.of("chest_0_64_0",
            Map.of(0, RuntimeSegments.EMPTY)));

        var d = got.slotData().get(0);
        assertNull(d.get(GeneratorSegment.INSTANCE));
        assertNull(d.get(HopperSegment.INSTANCE));
        assertNull(d.get(FurnaceSegment.INSTANCE));
    }

    @Test
    @DisplayName("多槽混合：三个槽各自承担不同类型的段，互不串台")
    void multiSlot_mixedSegments_doNotInterfere() {
        var pkt = LivingItemSyncPacket.of("chest_1_2_3", Map.of(
            0, gen(sampleGenerator()),
            5, hop(9, sampleSlot()),
            26, fur(3, 100, 800, sampleTransform())
        ));
        var got = roundTrip(pkt);

        assertEquals(3, got.slotData().size(), "槽数应保持");
        assertEquals(sampleGenerator(), got.slotData().get(0).get(GeneratorSegment.INSTANCE));
        assertEquals(9, got.slotData().get(5).get(HopperSegment.INSTANCE).cooldown());
        assertEquals(3, got.slotData().get(26).get(FurnaceSegment.INSTANCE).progress());
    }

    @Test
    @DisplayName("容器键两种形态（普通 / player_<uuid>）都能往返")
    void containerKey_bothForms_survive() {
        String uuidKey = "player_550e8400-e29b-41d4-a716-446655440000";
        var data = hop(1, null);

        assertEquals("chest_0_64_0",
            roundTrip(LivingItemSyncPacket.of("chest_0_64_0", Map.of(0, data))).containerKey());
        assertEquals(uuidKey,
            roundTrip(LivingItemSyncPacket.of(uuidKey, Map.of(0, data))).containerKey(),
            "player_ 前缀键必须原样往返（客户端据此分流）");
    }

    @Test
    @DisplayName("容器种类（kind）随包往返：背包 / 末影箱 / 世界容器必须各归其位")
    void containerKind_survives() {
        var data = hop(1, null);
        String uuid = "550e8400-e29b-41d4-a716-446655440000";

        assertEquals(ContainerKind.PLAYER_INV,
            roundTrip(LivingItemSyncPacket.of("player_" + uuid, Map.of(0, data))).kind());
        assertEquals(ContainerKind.ENDER_CHEST,
            roundTrip(LivingItemSyncPacket.of("player_" + uuid + "_ender_chest", Map.of(0, data))).kind(),
            "🔴 回归：末影箱与背包前缀相同，客户端曾按前缀误分进背包缓存 ⇒ tooltip 永远读不到");
        assertEquals(ContainerKind.WORLD_BLOCK,
            roundTrip(LivingItemSyncPacket.of("minecraft:overworld|chest_0_64_0", Map.of(0, data))).kind());
        assertEquals(ContainerKind.ITEM_ENTITY,
            roundTrip(LivingItemSyncPacket.of("item_entity_" + uuid, Map.of(0, data))).kind());
    }

    @Test
    @DisplayName("空槽集合：编解码不炸")
    void emptySlotMap_roundTrips() {
        var got = roundTrip(LivingItemSyncPacket.of("chest_0_64_0", Map.of()));
        assertTrue(got.slotData().isEmpty());
    }

    // ── 段内子记录的哨兵值（防编解码漏字段）─────────────────

    @Test
    @DisplayName("漏斗子记录哨兵：cooldown=0 与 slotInfo=EMPTY 的区分")
    void hopper_sentinel_distinguishesNullOrPresent() {
        var withEmptySlot = hop(0, ResolvedSlotData.EMPTY);
        var got = roundTrip(LivingItemSyncPacket.of("k", Map.of(0, withEmptySlot)));

        assertEquals(ResolvedSlotData.EMPTY, got.slotData().get(0).get(HopperSegment.INSTANCE).slotInfo(),
            "EMPTY（非 null）必须在往返后仍是 EMPTY，不能被当成 null");
    }

    @Test
    @DisplayName("发电机空域列表与哨兵值往返")
    void generator_emptyCollections_roundTrip() {
        var g = new LivingWaxedGeneratorData(0, 0, 0, 0, 0, 0, 0L, 0L,
            List.of(), 1.0, 0.0, 0, List.of());
        var got = roundTrip(LivingItemSyncPacket.of("k", Map.of(0, gen(g))));

        assertEquals(g, got.slotData().get(0).get(GeneratorSegment.INSTANCE));
    }

    @Test
    @DisplayName("HopperRuntime / FurnaceRuntime 哨兵常量不被编解码改写")
    void runtimeSentinels_survive() {
        var h = roundTrip(LivingItemSyncPacket.of("k",
            Map.of(0, RuntimeSegments.EMPTY.with(HopperSegment.INSTANCE, HopperRuntime.EMPTY))));
        assertEquals(HopperRuntime.EMPTY, h.slotData().get(0).get(HopperSegment.INSTANCE));

        var f = roundTrip(LivingItemSyncPacket.of("k",
            Map.of(0, RuntimeSegments.EMPTY.with(FurnaceSegment.INSTANCE, FurnaceRuntime.EMPTY))));
        assertEquals(FurnaceRuntime.EMPTY, f.slotData().get(0).get(FurnaceSegment.INSTANCE));
    }

    // ── 注册表驱动的线格式（档 2 新增）───────────────────────

    @Test
    @DisplayName("未登记的 id 在解码时报错（线格式契约的护栏）")
    void unknownSegmentId_failsFast() {
        // 手工造一个含未知 id 的包体：kind + count=1 + id="not_registered" + 无 payload
        // ⚠️ 字段顺序：containerKey → kind（2026-10-13 新增）→ slotCount → …
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        buf.writeUtf("chest_0_64_0");
        buf.writeVarInt(ContainerKind.WORLD_BLOCK.ordinal());   // 容器种类
        buf.writeVarInt(1);            // 1 个槽
        buf.writeVarInt(0);            // slot 0
        buf.writeVarInt(1);            // 1 个段
        buf.writeUtf("not_registered"); // 未登记 id

        assertFalse(RuntimeSegmentsHasId("not_registered"), "前提：测试 id 确实未登记");
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
            () -> LivingItemSyncPacket.STREAM_CODEC.decode(buf),
            "未登记段 id 必须显式失败，不得静默丢弃");
    }

    private static boolean RuntimeSegmentsHasId(String id) {
        return com.qiqi.li.living.runtime.RuntimeSegmentRegistry.ids().contains(id);
    }
}

package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.mojang.serialization.Lifecycle;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.interaction.InteractionPredicates;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DataMapLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 声明型植物走真实数据包加载、试种和样本换代，不替换标准生长器。 */
class SaplingDeclaredProfileTest {
    private static final ResourceLocation MAP_FILE = ResourceLocation.fromNamespaceAndPath(
        "living_item", "data_maps/item/sapling_profiles.json");

    @Test
    void dataPacksAddSinglePlantsWithoutReplacingStandardGrowers(@TempDir Path save) throws Exception {
        var access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var blocks = BuiltInRegistries.BLOCK;
        var originalTags = new HashMap<TagKey<Block>, List<Holder<Block>>>();
        blocks.getTags().forEach(tag -> originalTags.put(tag.getFirst(), tag.getSecond().stream().toList()));
        var baseTag = BlockTags.create(ResourceLocation.fromNamespaceAndPath("living_item", "sapling_bases"));
        var tags = new HashMap<>(originalTags);
        tags.put(BlockTags.DIRT, List.of(Blocks.DIRT.builtInRegistryHolder()));
        tags.put(BlockTags.BAMBOO_PLANTABLE_ON, List.of(Blocks.DIRT.builtInRegistryHolder()));
        tags.put(baseTag, List.of(Blocks.DIRT.builtInRegistryHolder(), Blocks.END_STONE.builtInRegistryHolder()));
        tags.keySet().forEach(tag -> originalTags.putIfAbsent(tag, List.of()));
        var dirt = Blocks.DIRT.defaultBlockState();
        var features = new MappedRegistry<>(Registries.CONFIGURED_FEATURE, Lifecycle.stable());
        var featureId = ResourceLocation.fromNamespaceAndPath("living_item", "test_dandelion");
        Registry.register(features, featureId, new ConfiguredFeature<>(new FlowerFeature(), NoneFeatureConfiguration.INSTANCE));
        var server = mock(MinecraftServer.class);
        var registryAccess = mock(RegistryAccess.Frozen.class);
        when(registryAccess.registry(Registries.CONFIGURED_FEATURE)).thenReturn(Optional.of(features));
        when(server.registryAccess()).thenReturn(registryAccess);
        var world = mock(ServerLevel.class);
        var storage = new DimensionDataStorage(save.toFile(), DataFixers.getDataFixer(), access);
        when(server.overworld()).thenReturn(world);
        when(world.getDataStorage()).thenReturn(storage);
        assertFalse(SaplingProfiles.isSeed(Items.DANDELION));
        try (var stream = SaplingProfileData.class.getResourceAsStream("/data/" + MAP_FILE.getNamespace() + "/" + MAP_FILE.getPath())) {
            assertNotNull(stream);
            var builtins = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            blocks.bindTags(tags);
            reload(access, builtins, declaration("living_item:missing", 0));
            assertTrue(SaplingProfiles.isSeed(Items.BAMBOO));
            assertTrue(LivingSaplingFunction.canPlant(living(new ItemStack(Items.BAMBOO, 4)), living(new ItemStack(Items.DIRT, 4))));
            assertEquals(Optional.of(false), SaplingProfiles.mode(Items.BAMBOO, 4));
            assertEquals(Optional.of(false), SaplingProfiles.mode(Items.CHORUS_FLOWER, 4));
            assertTrue(LivingSaplingFunction.canPlant(living(new ItemStack(Items.CHORUS_FLOWER)), living(new ItemStack(Items.END_STONE))));
            assertFalse(LivingSaplingFunction.canPlant(living(new ItemStack(Items.CHORUS_FLOWER)), living(new ItemStack(Items.DIRT))));
            assertFalse(LivingSaplingFunction.canPlant(living(new ItemStack(Items.RED_MUSHROOM)), living(new ItemStack(Items.END_STONE))));
            assertNull(SaplingProfiles.stamp(Items.OAK_SAPLING));
            assertFalse(SaplingProfiles.isSeed(Items.CHORUS_PLANT));
            assertNoChorusFertilization(world);

            assertTrue(SaplingProfiles.isSeed(Items.DANDELION));
            assertTrue(SaplingProfiles.canPlant(Items.DANDELION, dirt));
            var missing = SaplingSamples.Key.forPlant(Items.DANDELION, Blocks.DIRT, false);
            assertEquals(SaplingRejection.NO_FEATURE, SaplingSamples.trial(server, missing, dirt).rejection());

            reload(access, builtins, declaration(featureId.toString(), 0));
            var old = SaplingSamples.Key.forPlant(Items.DANDELION, Blocks.DIRT, false);
            var trial = SaplingSamples.trial(server, old, dirt);
            assertTrue(trial.supported());
            assertEquals(Map.of(Blocks.DANDELION.defaultBlockState(), 1L), trial.totals());
            SaplingSamples.record(server, old, trial.totals());
            SaplingSamples.enqueue(server, old, dirt);

            reload(access, builtins, declaration(featureId.toString(), 1));
            var current = SaplingSamples.Key.forPlant(Items.DANDELION, Blocks.DIRT, false);
            assertNotEquals(old, current);
            assertNull(SaplingSamples.sample(server, current));
            assertFalse(SaplingSamples.pending(server, current));
            SaplingSamples.drain(server);
            assertFalse(SaplingSamples.pending(server, old));
            assertEquals(1, SaplingSamples.sample(server, old).count());
            var afterReload = SaplingSamples.trial(server, current, dirt);
            assertTrue(afterReload.supported() && afterReload.fresh());
            SaplingSamples.record(server, current, afterReload.totals());
            var ledger = new SaplingSamples();
            ledger.add(old, trial.totals());
            ledger.add(current, afterReload.totals());
            var restored = SaplingSamples.load(ledger.save(new CompoundTag(), access), access);
            assertEquals(SaplingSamples.sample(server, current), restored.get(current));
            assertEquals(SaplingSamples.sample(server, old), restored.get(old));
            assertNull(restored.get(missing));
            var harvest = SaplingHarvest.roll(Items.DANDELION, restored.get(current), RandomSource.create(0),
                state -> List.of(new ItemStack(state.getBlock().asItem())));
            assertTrue(harvest.getFirst().prototype().is(Items.DANDELION));
        } finally {
            SaplingSamples.clear(server);
            // FML 单测不加载世界数据包；恢复用例前的空映射和标签。
            reload(access, "{\"values\":{}}");
            blocks.bindTags(originalTags);
        }
    }

    private static void assertNoChorusFertilization(ServerLevel level) {
        var base = living(new ItemStack(Items.END_STONE));
        var plant = SaplingPlant.planted(new ItemStack(Items.CHORUS_FLOWER), true);
        LivingSaplingFunction.setPlant(base, plant);
        assertFalse(InteractionPredicates.get("can_fertilize_sapling").test(living(new ItemStack(Items.BONE_MEAL)), base));
        assertTrue(LivingSaplingFunction.fertilized(base).isEmpty());
        var hopper = new SaplingFertilizeInteraction();
        var powder = new ItemStack(Items.BONE_MEAL, 2);
        assertFalse(hopper.matches(powder, base));
        assertFalse(hopper.interact(powder, base, level, new net.minecraft.core.BlockPos(1, 64, 1)));
        assertEquals(2, powder.getCount());
        assertEquals(plant, LivingSaplingFunction.plant(base));
        assertTrue(SaplingProfiles.canUseBoneMeal(Items.BAMBOO));
    }

    private static ItemStack living(ItemStack stack) {
        LivingItemManager.setLiving(stack, true);
        return stack;
    }

    private static String declaration(String feature, int revision) {
        return """
            {"values":{
              "minecraft:dandelion":{"feature":"%s","bases":["#minecraft:dirt"],"sampling_revision":%d},
              "minecraft:oak_sapling":{"feature":"living_item:missing","bases":["minecraft:end_stone"]}
            }}
            """.formatted(feature, revision);
    }

    private static void reload(RegistryAccess access, String... profiles) {
        var loader = new DataMapLoader(ICondition.IContext.EMPTY, access);
        var manager = mock(ResourceManager.class);
        var pack = mock(PackResources.class);
        var resources = java.util.Arrays.stream(profiles)
            .map(json -> new Resource(pack, () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)))).toList();
        when(manager.listResourceStacks(eq("data_maps/item"), any())).thenReturn(Map.of(MAP_FILE, resources));
        var barrier = mock(PreparableReloadListener.PreparationBarrier.class);
        when(barrier.wait(any())).thenAnswer(call -> CompletableFuture.completedFuture(call.getArgument(0)));
        loader.reload(barrier, manager, InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE, Runnable::run, Runnable::run).join();
        loader.apply();
    }

    private static final class FlowerFeature extends Feature<NoneFeatureConfiguration> {
        FlowerFeature() {
            super(NoneFeatureConfiguration.CODEC);
        }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
            return context.level().setBlock(context.origin(), Blocks.DANDELION.defaultBlockState(), 3);
        }
    }
}

package com.kuronami.isekaiapi.gametest;

import com.kuronami.isekaiapi.IsekaiApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.treedecorators.BeehiveDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;

/**
 * Regression for the build-height guard in {@code ConfiguredFeatureBuildHeightMixin}: a tree
 * feature whose final placement origin is outside {@code [minBuildHeight, maxBuildHeight)} must
 * return {@code false} without running. A vanilla oak running below the world builds an empty log
 * list, and {@code BeehiveDecorator} then calls {@code get(0)} on it and wedges the server thread.
 * The empty-log case is also guarded at the decorator itself
 * ({@code BeehiveDecoratorEmptyLogsMixin}), because an in-range origin over unplantable ground
 * produces the same empty accumulator past the origin check.
 *
 * <p>The in-range half is the control that the guard does not block normal placement: the same
 * oak on real ground must still grow.
 */
@GameTestHolder(IsekaiApi.MODID)
public final class PlacedFeatureBuildHeightGameTests {

    private PlacedFeatureBuildHeightGameTests() {}

    private static PlacedFeature oak(GameTestHelper helper) {
        return configuredTree(helper, "oak", List.of());
    }

    private static PlacedFeature configuredTree(GameTestHelper helper,
                                                String id,
                                                List<net.minecraft.world.level.levelgen.placement.PlacementModifier> modifiers) {
        var configured = helper.getLevel().registryAccess().lookup(Registries.CONFIGURED_FEATURE).orElseThrow();
        ResourceKey<ConfiguredFeature<?, ?>> key = ResourceKey.create(
                Registries.CONFIGURED_FEATURE, ResourceLocation.withDefaultNamespace(id));
        Holder<ConfiguredFeature<?, ?>> feature = configured.get(key).orElse(null);
        if (feature == null) {
            helper.fail("minecraft:" + id + " configured feature is not in the registry");
            return null;
        }
        return new PlacedFeature(feature, modifiers);
    }

    private static ChunkGenerator generator(GameTestHelper helper) {
        return WorldPresets.getNormalOverworld(helper.getLevel().getServer().registryAccess()).generator();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "empty3x3x3")
    public static void placementModifierOutOfRangeBeeOakSkipsWithoutThrowing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int below = level.getMinBuildHeight() - 10;
        // Origin is in-range (Y=minBuildHeight, as chunk decoration passes), but the placement
        // modifier resolves the final candidate below minBuildHeight — the exact route that
        // triggered BeehiveDecorator#get(0) crashes.
        PlacedFeature tree = configuredTree(helper, "oak_bees_005",
                List.of(HeightRangePlacement.uniform(
                        VerticalAnchor.absolute(below), VerticalAnchor.absolute(below))));
        if (tree == null) return;

        boolean placed;
        try {
            placed = tree.place(level, generator(helper), RandomSource.create(1L),
                    new BlockPos(6640, level.getMinBuildHeight(), 6640));
        } catch (RuntimeException e) {
            helper.fail("placement-shifted oak_bees_005 at Y=" + below + " threw: " + e);
            return;
        }
        if (placed) {
            helper.fail("placement-shifted oak_bees_005 reported success below minBuildHeight");
            return;
        }
        // Upper boundary: y == maxBuildHeight is also outside the half-open build height.
        PlacedFeature topTree = configuredTree(helper, "oak_bees_005",
                List.of(HeightRangePlacement.uniform(
                        VerticalAnchor.absolute(level.getMaxBuildHeight()),
                        VerticalAnchor.absolute(level.getMaxBuildHeight()))));
        if (topTree == null) return;
        if (topTree.place(level, generator(helper), RandomSource.create(2L),
                new BlockPos(6644, level.getMinBuildHeight(), 6644))) {
            helper.fail("placement-shifted oak_bees_005 reported success at y == maxBuildHeight");
            return;
        }
        // In-range origin, empty log accumulator: a trunk placer that produced no logs
        // (unplantable ground) must not let BeehiveDecorator's unchecked get(0) throw.
        try {
            new BeehiveDecorator(1.0F).place(new TreeDecorator.Context(level,
                    (pos, state) -> {}, RandomSource.create(1L),
                    Set.of(), Set.of(), Set.of()));
        } catch (RuntimeException e) {
            helper.fail("BeehiveDecorator with an empty log list threw instead of doing nothing: " + e);
            return;
        }
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "empty3x3x3")
    public static void outOfRangeOriginSkipsWithoutThrowing(GameTestHelper helper) {
        PlacedFeature tree = oak(helper);
        if (tree == null) return;

        ServerLevel level = helper.getLevel();
        int below = level.getMinBuildHeight() - 10;
        boolean placed;
        try {
            placed = tree.place(level, generator(helper), RandomSource.create(1L),
                    new BlockPos(6600, below, 6600));
        } catch (RuntimeException e) {
            helper.fail("placing a feature at Y=" + below + " threw instead of being skipped: " + e);
            return;
        }
        if (placed) {
            helper.fail("a feature reported success at Y=" + below
                    + ", below minBuildHeight " + level.getMinBuildHeight());
            return;
        }
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "empty3x3x3")
    public static void inRangeOriginStillPlaces(GameTestHelper helper) {
        PlacedFeature tree = oak(helper);
        if (tree == null) return;

        ServerLevel level = helper.getLevel();
        int x = 6620;
        int z = 6620;
        int soilY = 99;
        fillColumn(level, x, z, soilY);

        boolean placed = tree.place(level, generator(helper), RandomSource.create(1L),
                new BlockPos(x, soilY + 1, z));
        if (!placed) {
            helper.fail("the same oak was blocked at Y=" + (soilY + 1)
                    + ", inside the build height — the guard must not reject normal placement");
            return;
        }
        if (countLogs(level, x, z, soilY + 1) == 0) {
            helper.fail("the in-range oak reported success but placed no logs");
            return;
        }
        helper.succeed();
    }

    /** Fill one solid column with grass on top, the same fixture the sibling placement test uses. */
    private static void fillColumn(ServerLevel level, int x, int z, int soilY) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = level.getMinBuildHeight(); y < soilY; y++) {
            level.setBlock(cursor.set(x, y, z), Blocks.STONE.defaultBlockState(), 2);
        }
        level.setBlock(cursor.set(x, soilY, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
    }

    private static int countLogs(ServerLevel level, int x, int z, int baseY) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int logs = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int y = baseY; y <= baseY + 10; y++) {
                    if (level.getBlockState(cursor.set(x + dx, y, z + dz)).is(Blocks.OAK_LOG)) {
                        logs++;
                    }
                }
            }
        }
        return logs;
    }
}

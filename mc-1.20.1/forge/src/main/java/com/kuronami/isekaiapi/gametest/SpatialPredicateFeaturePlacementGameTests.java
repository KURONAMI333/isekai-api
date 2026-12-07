package com.kuronami.isekaiapi.gametest;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.predicate.SpatialPredicate;
import com.kuronami.isekaiapi.impl.DimensionFeatureScope;
import com.kuronami.isekaiapi.placementmodifier.DimensionGuardPlacementModifier;
import com.kuronami.isekaiapi.placementmodifier.SpatialPredicatePlacementModifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.HeightmapPlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Regression test for {@code content_overrides.feature_predicates} height gating.
 *
 * <p>{@link DimensionFeatureScope#guarded} used to insert the predicate before the original
 * placement modifiers, so a {@link SpatialPredicate.YInRange} was evaluated once at the
 * chunk-origin position (Y = world bottom) instead of at the feature's final surface position.
 * That made height-based feature predicates useless. The fix appends the predicate after the
 * original modifiers; this test drives a real vanilla oak tree feature through that modifier
 * chain on low ground and on high ground and asserts the tree grows only on the low ground.
 *
 * <p>The feature wraps the vanilla {@code minecraft:oak} configured tree with a vanilla
 * {@link HeightmapPlacement}, so the final position is the real surface height. The biome
 * filter is deliberately absent (the GameTest flat world has no per-biome feature settings to
 * satisfy it); the predicate under test is unaffected by that omission.
 */
@GameTestHolder(IsekaiApi.MODID)
public final class SpatialPredicateFeaturePlacementGameTests {

    private SpatialPredicateFeaturePlacementGameTests() {}

    @PrefixGameTestTemplate(false)
    @GameTest(template = "empty3x3x3")
    public static void featurePredicateYRangeGatesLowVsHighGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var configuredLookup = level.registryAccess().lookup(Registries.CONFIGURED_FEATURE).orElseThrow();
        ResourceKey<ConfiguredFeature<?, ?>> oakKey = ResourceKey.create(
                Registries.CONFIGURED_FEATURE, ResourceLocation.withDefaultNamespace("oak"));
        Holder<ConfiguredFeature<?, ?>> oak = configuredLookup.get(oakKey).orElse(null);
        if (oak == null) {
            helper.fail("minecraft:oak configured feature is not in the registry — test precondition unmet");
            return;
        }

        // A vanilla tree placed at the resolved surface height, with no biome filter (see class javadoc).
        PlacedFeature base = new PlacedFeature(oak,
                List.of(HeightmapPlacement.onHeightmap(Heightmap.Types.OCEAN_FLOOR)));
        PlacedFeature guarded = DimensionFeatureScope.guarded(base, Level.OVERWORLD,
                new SpatialPredicate.YInRange(100, 150));

        // Structural half of the fix: the guard stays first, the predicate goes last.
        List<PlacementModifier> mods = guarded.placement();
        if (mods.isEmpty()
                || !(mods.get(0) instanceof DimensionGuardPlacementModifier)
                || !(mods.get(mods.size() - 1) instanceof SpatialPredicatePlacementModifier)) {
            helper.fail("guarded() must keep the dimension guard first and append the predicate last, got "
                    + mods);
            return;
        }

        ChunkGenerator generator = WorldPresets.getNormalOverworld(
                level.getServer().registryAccess()).generator();

        // Low ground: surface at Y=110, inside [100,150]. High ground: surface at Y=200, outside it.
        int lowX = 6000, lowZ = 6000, lowSoil = 109;
        int guardedHighX = 6200, guardedHighZ = 6200, highSoil = 199;
        int controlHighX = 6400, controlHighZ = 6400;
        fillColumn(level, lowX, lowZ, lowSoil);
        fillColumn(level, guardedHighX, guardedHighZ, highSoil);
        fillColumn(level, controlHighX, controlHighZ, highSoil);

        // Positive control: the un-predicated tree grows on high ground, so a missing log with
        // the guarded copy is the predicate's doing, not an inability to place at that height.
        base.place(level, generator, RandomSource.create(1L), new BlockPos(controlHighX, -64, controlHighZ));
        if (countLogs(level, controlHighX, controlHighZ, 200) == 0) {
            helper.fail("positive control: the un-predicated oak tree did not grow on high ground — "
                    + "the test fixture cannot distinguish a predicate veto from a broken setup");
            return;
        }

        guarded.place(level, generator, RandomSource.create(1L), new BlockPos(lowX, -64, lowZ));
        if (countLogs(level, lowX, lowZ, 110) == 0) {
            helper.fail("guarded tree did not grow on low ground (Y=110) inside y_in_range(100,150) — "
                    + "the predicate must be evaluated at the final placement position");
            return;
        }

        guarded.place(level, generator, RandomSource.create(1L),
                new BlockPos(guardedHighX, -64, guardedHighZ));
        if (countLogs(level, guardedHighX, guardedHighZ, 200) != 0) {
            helper.fail("guarded tree grew on high ground (Y=200) despite y_in_range(100,150) — "
                    + "the predicate was not applied at the final placement position");
            return;
        }

        helper.succeed();
    }

    /** Fill one solid column with grass on top so the heightmap resolves to {@code soilY + 1}. */
    private static void fillColumn(ServerLevel level, int x, int z, int soilY) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = -64; y < soilY; y++) {
            level.setBlock(cursor.set(x, y, z), Blocks.STONE.defaultBlockState(), 2);
        }
        level.setBlock(cursor.set(x, soilY, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
    }

    /** Count oak-log blocks in the small volume an oak tree grows into from {@code baseY}. */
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

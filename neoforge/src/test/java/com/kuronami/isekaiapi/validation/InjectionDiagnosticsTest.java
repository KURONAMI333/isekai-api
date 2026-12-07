package com.kuronami.isekaiapi.validation;

import com.kuronami.isekaiapi.api.biomesource.BiomeZone;
import com.kuronami.isekaiapi.api.injection.LoadPredicate;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure rules behind {@code /isekai validate injections}: missing
 * replacement biomes and dimensions, the TerraBlender {@code add_points}
 * skip warning, and the shared-preset note for {@code add_points} on a
 * vanilla dimension.
 */
class InjectionDiagnosticsTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    private static final ResourceKey<Biome> KNOWN =
            ResourceKey.create(Registries.BIOME, ResourceLocation.parse("testns:known"));
    private static final ResourceKey<Biome> GONE =
            ResourceKey.create(Registries.BIOME, ResourceLocation.parse("testns:gone"));
    private static final ResourceKey<Level> CUSTOM_DIM =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("testns:sky"));

    private static boolean biomeExists(ResourceKey<Biome> key) {
        return key.equals(KNOWN);
    }

    private static boolean dimensionExists(ResourceKey<Level> key) {
        return key.equals(Level.OVERWORLD) || key.equals(CUSTOM_DIM);
    }

    private static Climate.ParameterPoint point() {
        return new Climate.ParameterPoint(
                Climate.Parameter.span(-1.0F, 1.0F),
                Climate.Parameter.span(-1.0F, 1.0F),
                Climate.Parameter.span(-1.0F, 1.0F),
                Climate.Parameter.span(-1.0F, 1.0F),
                Climate.Parameter.span(-1.0F, 1.0F),
                Climate.Parameter.span(-1.0F, 1.0F),
                0L);
    }

    private static Map<ResourceLocation, WorldgenInjection> one(String id, WorldgenInjection injection) {
        return Map.of(ResourceLocation.parse(id), injection);
    }

    @Test
    void cleanDeclarationsProduceNoIssues() {
        var forced = new WorldgenInjection.ForceBiomePlacement(
                List.of(CUSTOM_DIM), 0, LoadPredicate.ALWAYS, KNOWN, new BiomeZone.Always());
        assertTrue(InjectionDiagnostics.diagnose(one("testns:ok", forced),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                false).isEmpty());
    }

    @Test
    void falsePredicateIsInfoNotError() {
        var gated = new WorldgenInjection.ForceBiomePlacement(
                List.of(CUSTOM_DIM), 0, new LoadPredicate.ModLoaded("testns:absent_mod"),
                KNOWN, new BiomeZone.Always());
        var issues = InjectionDiagnostics.diagnose(one("testns:gated", gated),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                false);
        assertEquals(1, issues.size());
        assertEquals(InjectionDiagnostics.Severity.INFO, issues.get(0).severity());
        assertTrue(issues.get(0).message().contains("predicate"), issues.toString());
    }

    @Test
    void emptyPointsAndEmptyTargetsWarn() {
        var emptyPoints = new WorldgenInjection.AddBiomePoints(
                List.of(CUSTOM_DIM), 0, LoadPredicate.ALWAYS, List.of());
        var pointsIssues = InjectionDiagnostics.diagnose(one("testns:no_points", emptyPoints),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                false);
        assertTrue(pointsIssues.stream().anyMatch(i -> i.severity() == InjectionDiagnostics.Severity.WARN
                && i.message().contains("no points")), pointsIssues.toString());

        var emptyTargets = new WorldgenInjection.ReplaceBiomeFully(
                List.of(CUSTOM_DIM), 0, LoadPredicate.ALWAYS,
                com.kuronami.isekaiapi.api.remap.BiomeSelection.EMPTY, KNOWN);
        var targetIssues = InjectionDiagnostics.diagnose(one("testns:no_targets", emptyTargets),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                false);
        assertTrue(targetIssues.stream().anyMatch(i -> i.severity() == InjectionDiagnostics.Severity.WARN
                && i.message().contains("select nothing")), targetIssues.toString());
    }

    @Test
    void missingReplacementBiomeIsAnError() {
        var forced = new WorldgenInjection.ForceBiomePlacement(
                List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS, GONE, new BiomeZone.Always());
        var issues = InjectionDiagnostics.diagnose(one("testns:bad_replacement", forced),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                false);
        assertEquals(1, issues.size());
        assertEquals(InjectionDiagnostics.Severity.ERROR, issues.get(0).severity());
        assertTrue(issues.get(0).message().contains("testns:gone"));
    }

    @Test
    void missingDimensionWarns() {
        var forced = new WorldgenInjection.ForceBiomePlacement(
                List.of(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("testns:nowhere"))),
                0, LoadPredicate.ALWAYS, KNOWN, new BiomeZone.Always());
        var issues = InjectionDiagnostics.diagnose(one("testns:bad_dim", forced),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                false);
        assertEquals(1, issues.size());
        assertEquals(InjectionDiagnostics.Severity.WARN, issues.get(0).severity());
        assertTrue(issues.get(0).message().contains("testns:nowhere"));
    }

    @Test
    void emptyDimensionsWarnThatDeclarationAppliesNowhere() {
        var forced = new WorldgenInjection.ForceBiomePlacement(
                List.of(), 0, LoadPredicate.ALWAYS, KNOWN, new BiomeZone.Always());
        var issues = InjectionDiagnostics.diagnose(one("testns:no_dims", forced),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                false);
        assertEquals(1, issues.size());
        assertTrue(issues.get(0).message().contains("applies nowhere"), issues.toString());
    }

    @Test
    void terrablenderPlusAddPointsWarnsAboutTheSkip() {
        var addPoints = new WorldgenInjection.AddBiomePoints(
                List.of(CUSTOM_DIM), 0, LoadPredicate.ALWAYS,
                List.of(new WorldgenInjection.AddBiomePoints.ClimatePointEntry(point(), KNOWN)));

        var warned = InjectionDiagnostics.diagnose(one("testns:points", addPoints),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                true);
        assertEquals(1, warned.size());
        assertEquals(InjectionDiagnostics.Severity.WARN, warned.get(0).severity());
        assertTrue(warned.get(0).message().contains("TerraBlender"));
        assertTrue(warned.get(0).message().contains("skipped"));

        // Without TerraBlender the same declaration is clean on a custom dimension.
        assertTrue(InjectionDiagnostics.diagnose(one("testns:points", addPoints),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                false).isEmpty());
    }

    @Test
    void addPointsOnSharedVanillaPresetWarns() {
        var addPoints = new WorldgenInjection.AddBiomePoints(
                List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                List.of(new WorldgenInjection.AddBiomePoints.ClimatePointEntry(point(), KNOWN)));
        var issues = InjectionDiagnostics.diagnose(one("testns:preset_points", addPoints),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                false);
        assertEquals(1, issues.size());
        assertEquals(InjectionDiagnostics.Severity.WARN, issues.get(0).severity());
        assertTrue(issues.get(0).message().contains("shared multi-noise preset"));
    }

    @Test
    void addPointsWithMissingBiomeIsAnError() {
        var addPoints = new WorldgenInjection.AddBiomePoints(
                List.of(CUSTOM_DIM), 0, LoadPredicate.ALWAYS,
                List.of(new WorldgenInjection.AddBiomePoints.ClimatePointEntry(point(), GONE)));
        var issues = InjectionDiagnostics.diagnose(one("testns:gone_point", addPoints),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                false);
        assertEquals(1, issues.size());
        assertEquals(InjectionDiagnostics.Severity.ERROR, issues.get(0).severity());
        assertTrue(issues.get(0).message().contains("testns:gone"));
    }

    @Test
    void nonBiomeDeclarationsSkipBiomeChecks() {
        // add_surface_rule references no biome; only the dimension check applies.
        var rule = new WorldgenInjection.AddSurfaceRule(
                List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                WorldgenInjection.AddSurfaceRule.Placement.PREPEND,
                net.minecraft.world.level.levelgen.SurfaceRules.state(
                        net.minecraft.world.level.block.Blocks.SMOOTH_SANDSTONE.defaultBlockState()));
        assertTrue(InjectionDiagnostics.diagnose(one("testns:surface", rule),
                InjectionDiagnosticsTest::biomeExists, InjectionDiagnosticsTest::dimensionExists,
                true).isEmpty());
        assertEquals(Set.of(Level.OVERWORLD), Set.copyOf(rule.dimensions()));
    }
}

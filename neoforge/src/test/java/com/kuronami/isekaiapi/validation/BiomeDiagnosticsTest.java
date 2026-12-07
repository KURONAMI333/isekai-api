package com.kuronami.isekaiapi.validation;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.GenerationStep;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure rules behind {@code /isekai validate biome}: feature-table
 * length, registry references, vanilla dimension tags and extreme climate
 * values. Gathering from a live server stays in
 * {@link BiomeDiagnostics#validate}; these lock the decisions.
 */
class BiomeDiagnosticsTest {

    private static final ResourceLocation FEATURE = ResourceLocation.parse("testns:ore");
    private static final ResourceLocation CARVER = ResourceLocation.parse("testns:cave_x");
    private static final ResourceLocation ENTITY = ResourceLocation.parse("testns:critter");

    private static BiomeDiagnostics.RegistryView view() {
        return new BiomeDiagnostics.RegistryView(Set.of(FEATURE), Set.of(CARVER), Set.of(ENTITY));
    }

    private static BiomeDiagnostics.BiomeFacts facts(float temperature, float downfall) {
        return new BiomeDiagnostics.BiomeFacts(
                ResourceLocation.parse("testns:plain"), temperature, downfall,
                GenerationStep.Decoration.values().length,
                List.of(FEATURE), List.of(CARVER), List.of(ENTITY), 0,
                true, false, false);
    }

    @Test
    void cleanBiomeProducesNoIssues() {
        assertTrue(BiomeDiagnostics.check(facts(0.8F, 0.4F), view()).isEmpty());
    }

    @Test
    void shortFeatureTableIsInfoNotError() {
        // Vanilla ships short tables (its code-built nether/end biomes, and
        // datapack biomes whose tail steps stay empty), so a short table in
        // any namespace is informational, not an error.
        var shortFacts = new BiomeDiagnostics.BiomeFacts(
                ResourceLocation.parse("testns:short"), 0.8F, 0.4F, 3,
                List.of(), List.of(), List.of(), 0, true, false, false);
        var issues = BiomeDiagnostics.check(shortFacts, view());
        assertEquals(1, issues.size());
        assertEquals(BiomeDiagnostics.Severity.INFO, issues.get(0).severity());
        assertTrue(issues.get(0).message().contains("features table has 3"));
    }

    @Test
    void overlongFeatureTableIsAnError() {
        var longFacts = new BiomeDiagnostics.BiomeFacts(
                ResourceLocation.parse("testns:long"), 0.8F, 0.4F,
                GenerationStep.Decoration.values().length + 1,
                List.of(), List.of(), List.of(), 0, true, false, false);
        var issues = BiomeDiagnostics.check(longFacts, view());
        assertEquals(1, issues.size());
        assertEquals(BiomeDiagnostics.Severity.ERROR, issues.get(0).severity());
        assertTrue(issues.get(0).message().contains("features table has 12"));
    }

    @Test
    void vanillaCodeBuiltShortFeatureTableIsInfoNotError() {
        // Vanilla's code-built nether/end biomes carry short (or empty)
        // feature tables by construction; only a non-vanilla (datapack)
        // biome with a wrong table length is an error.
        for (int steps : new int[]{0, 1, 8, 10}) {
            var vanillaBiome = new BiomeDiagnostics.BiomeFacts(
                    ResourceLocation.parse("minecraft:the_end"), 0.5F, 0.5F, steps,
                    List.of(), List.of(), List.of(), 0, false, false, true);
            var issues = BiomeDiagnostics.check(vanillaBiome, view());
            assertEquals(1, issues.size());
            assertEquals(BiomeDiagnostics.Severity.INFO, issues.get(0).severity(),
                    "vanilla biome with " + steps + " steps must be INFO");
        }
    }

    @Test
    void missingReferencesAreErrors() {
        var broken = new BiomeDiagnostics.BiomeFacts(
                ResourceLocation.parse("testns:broken"), 0.8F, 0.4F,
                GenerationStep.Decoration.values().length,
                List.of(ResourceLocation.parse("testns:gone_feature")),
                List.of(ResourceLocation.parse("testns:gone_carver")),
                List.of(ResourceLocation.parse("testns:gone_entity")), 0,
                true, false, false);
        var issues = BiomeDiagnostics.check(broken, view());
        assertEquals(3, issues.size());
        assertTrue(issues.stream().allMatch(i -> i.severity() == BiomeDiagnostics.Severity.ERROR));
        assertTrue(issues.get(0).message().contains("gone_feature"));
        assertTrue(issues.get(1).message().contains("gone_carver"));
        assertTrue(issues.get(2).message().contains("gone_entity"));
    }

    @Test
    void unboundReferencesAreAnError() {
        var unbound = new BiomeDiagnostics.BiomeFacts(
                ResourceLocation.parse("testns:unbound"), 0.8F, 0.4F,
                GenerationStep.Decoration.values().length,
                List.of(), List.of(), List.of(), 2, true, false, false);
        var issues = BiomeDiagnostics.check(unbound, view());
        assertEquals(1, issues.size());
        assertEquals(BiomeDiagnostics.Severity.ERROR, issues.get(0).severity());
        assertTrue(issues.get(0).message().contains("unbound"));
    }

    @Test
    void missingDimensionTagIsAWarning() {
        var untagged = new BiomeDiagnostics.BiomeFacts(
                ResourceLocation.parse("testns:orphan"), 0.8F, 0.4F,
                GenerationStep.Decoration.values().length,
                List.of(FEATURE), List.of(), List.of(), 0, false, false, false);
        var issues = BiomeDiagnostics.check(untagged, view());
        assertEquals(1, issues.size());
        assertEquals(BiomeDiagnostics.Severity.WARN, issues.get(0).severity());
        assertTrue(issues.get(0).message().contains("is_overworld"));
    }

    @Test
    void anySingleDimensionTagSatisfiesTheTagCheck() {
        for (boolean[] tags : new boolean[][]{{true, false, false}, {false, true, false}, {false, false, true}}) {
            var tagged = new BiomeDiagnostics.BiomeFacts(
                    ResourceLocation.parse("testns:tagged"), 0.8F, 0.4F,
                    GenerationStep.Decoration.values().length,
                    List.of(), List.of(), List.of(), 0, tags[0], tags[1], tags[2]);
            assertTrue(BiomeDiagnostics.check(tagged, view()).isEmpty(),
                    "one dimension tag must be enough");
        }
    }

    @Test
    void extremeClimateValuesWarn() {
        var hot = BiomeDiagnostics.check(facts(3.5F, 0.4F), view());
        assertTrue(hot.stream().anyMatch(i -> i.severity() == BiomeDiagnostics.Severity.WARN
                && i.message().contains("temperature")), "temperature above the band must warn: " + hot);

        var cold = BiomeDiagnostics.check(facts(-2.5F, 0.4F), view());
        assertTrue(cold.stream().anyMatch(i -> i.message().contains("temperature")),
                "temperature below the band must warn: " + cold);

        var wet = BiomeDiagnostics.check(facts(0.8F, 1.4F), view());
        assertTrue(wet.stream().anyMatch(i -> i.message().contains("downfall")),
                "downfall above 1 must warn: " + wet);

        var dry = BiomeDiagnostics.check(facts(0.8F, -0.2F), view());
        assertTrue(dry.stream().anyMatch(i -> i.message().contains("downfall")),
                "negative downfall must warn: " + dry);
    }

    @Test
    void climateBandEdgesAreAccepted() {
        assertTrue(BiomeDiagnostics.check(facts(-2.0F, 0.0F), view()).isEmpty());
        assertTrue(BiomeDiagnostics.check(facts(3.0F, 1.0F), view()).isEmpty());
    }
}

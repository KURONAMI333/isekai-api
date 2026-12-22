package com.kuronami.isekaiapi.injection;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kuronami.isekaiapi.api.injection.LoadPredicate;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.impl.injection.NoiseSettingsRebuilder;
import com.mojang.serialization.JsonOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One-shot rebuild composition: prepend/append surface ordering, router wrap
 * folding, all fifteen router fields, and both edits surviving a single
 * rebuild (a second swap would silently drop the first).
 */
class NoiseSettingsRebuilderTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    private static final DensityFunction.CompileContext COMPILE_CONTEXT = new DensityFunction.CompileContext() {
        @Override public net.minecraft.world.level.levelgen.synth.Noise createNoiseSampler(net.minecraft.core.Holder<net.minecraft.world.level.levelgen.synth.NormalNoise> noise) { throw new UnsupportedOperationException("stub context"); }
        @Override public net.minecraft.util.RandomSource createRandom(net.minecraft.resources.Identifier id) { throw new UnsupportedOperationException("stub context"); }
        @Override public net.minecraft.util.RandomSource createEndIslandRandom() { throw new UnsupportedOperationException("stub context"); }
        @Override public net.minecraft.world.level.levelgen.VerticalAnchor.Context verticalAnchors() { throw new UnsupportedOperationException("stub context"); }
        @Override public net.minecraft.world.level.levelgen.densityfunction.op.upscale.Upscaler.Cache upscalerCache() { throw new UnsupportedOperationException("stub context"); }
    };

    private static NoiseGeneratorSettings dummySettings() {
        DensityFunction zero = DensityFunctions.constant(0.0F);
        NoiseRouter router = new NoiseRouter(zero, zero, zero, zero, zero, zero, zero, zero);
        return new NoiseGeneratorSettings(new NoiseSettings(0, 256),
                Blocks.WATER.defaultBlockState(), router,
                Holder.direct(MaterialRules.state(Blocks.AIR.defaultBlockState())), List.of(), 63, false,
                java.util.Optional.empty(), false, NoiseGeneratorSettings.DebugFunctions.EMPTY);
    }

    private static WorldgenInjection.AddSurfaceRule surfaceRule(
            WorldgenInjection.AddSurfaceRule.Placement placement, net.minecraft.world.level.block.Block block) {
        return new WorldgenInjection.AddSurfaceRule(List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                placement, MaterialRules.state(block.defaultBlockState()));
    }

    private static WorldgenInjection.WrapNoiseRouter wrap(
            WorldgenInjection.WrapNoiseRouter.RouterField target,
            WorldgenInjection.WrapNoiseRouter.Operation operation, DensityFunction function) {
        return new WorldgenInjection.WrapNoiseRouter(List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                target, operation, function);
    }

    /** The {@code "type"} of a density function encoded through its direct codec. */
    private static String functionType(DensityFunction function) {
        var encoded = DensityFunction.CODEC.encodeStart(JsonOps.INSTANCE, function)
                .getOrThrow(msg -> new AssertionError("encode failed: " + msg));
        if (!encoded.isJsonObject()) return "<number:" + encoded + ">";
        return encoded.getAsJsonObject().get("type").getAsString();
    }

    private static com.google.gson.JsonObject functionJson(DensityFunction function) {
        var encoded = DensityFunction.CODEC.encodeStart(JsonOps.INSTANCE, function)
                .getOrThrow(msg -> new AssertionError("encode failed: " + msg));
        return JsonParser.parseString(encoded.toString()).getAsJsonObject();
    }

    private static JsonObject encodeRule(MaterialRule rule) {
        var encoded = MaterialRule.CODEC.encodeStart(JsonOps.INSTANCE, rule)
                .getOrThrow(msg -> new AssertionError("encode failed: " + msg));
        return JsonParser.parseString(encoded.toString()).getAsJsonObject();
    }

    @Test
    void emptyDeclarationListsReturnTheOriginalInstance() {
        NoiseGeneratorSettings original = dummySettings();
        assertSame(original, NoiseSettingsRebuilder.rebuild(original, List.of(), List.of()));
    }

    @Test
    void prependsComeFirstAndAppendGoesBeforeTheTrailingBlock() {
        NoiseGeneratorSettings original = dummySettings();
        var rebuilt = NoiseSettingsRebuilder.rebuild(original,
                List.of(surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.PREPEND, Blocks.STONE),
                        surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.PREPEND, Blocks.DIRT),
                        surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.APPEND, Blocks.GLASS)),
                List.of());

        JsonObject sequence = encodeRule(rebuilt.materialRule().value());
        assertEquals("minecraft:sequence", sequence.get("type").getAsString());
        var rules = sequence.getAsJsonArray("sequence");
        assertEquals(4, rules.size(), sequence.toString());
        assertTrue(rules.get(0).toString().contains("minecraft:stone"), rules.get(0).toString());
        assertTrue(rules.get(1).toString().contains("minecraft:dirt"), rules.get(1).toString());
        // The dummy original is an unconditional air block: the append must go before it,
        // otherwise air would swallow it.
        assertTrue(rules.get(2).toString().contains("minecraft:glass"), rules.get(2).toString());
        assertTrue(rules.get(3).toString().contains("minecraft:air"), rules.get(3).toString());
        // Untouched parts carry over.
        assertSame(original.noiseRouter(), rebuilt.noiseRouter());
        assertEquals(original.seaLevel(), rebuilt.seaLevel());
        assertEquals(original.defaultFluid(), rebuilt.defaultFluid());
    }

    @Test
    void appendInsertsBeforeTrailingStone() {
        MaterialRule original = MaterialRules.sequence(
                MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, false,
                        net.minecraft.world.level.levelgen.placement.CaveSurface.FLOOR),
                        MaterialRules.state(Blocks.DIRT.defaultBlockState())),
                MaterialRules.state(Blocks.STONE.defaultBlockState()));
        MaterialRule composed = NoiseSettingsRebuilder.composeSurface(original,
                List.of(surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.APPEND, Blocks.GOLD_BLOCK)));

        var rules = encodeRule(composed).getAsJsonArray("sequence");
        assertEquals(3, rules.size(), rules.toString());
        assertTrue(rules.get(0).toString().contains("minecraft:dirt"), rules.get(0).toString());
        assertTrue(rules.get(1).toString().contains("minecraft:gold_block"), rules.get(1).toString());
        assertTrue(rules.get(2).toString().contains("minecraft:stone"), rules.get(2).toString());
    }

    @Test
    void appendDescendsIntoATrailingSequence() {
        MaterialRule original = MaterialRules.sequence(
                MaterialRules.state(Blocks.DIRT.defaultBlockState()),
                MaterialRules.sequence(
                        MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, false,
                                net.minecraft.world.level.levelgen.placement.CaveSurface.FLOOR),
                                MaterialRules.state(Blocks.GRAVEL.defaultBlockState())),
                        MaterialRules.state(Blocks.STONE.defaultBlockState())));
        MaterialRule composed = NoiseSettingsRebuilder.composeSurface(original,
                List.of(surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.APPEND, Blocks.GOLD_BLOCK)));

        // The trailing sequence is descended into and spliced flat; sequence order is
        // first-match-wins, so flattening a plain sequence is behaviour-preserving.
        var rules = encodeRule(composed).getAsJsonArray("sequence");
        assertEquals(4, rules.size(), rules.toString());
        assertTrue(rules.get(0).toString().contains("minecraft:dirt"), rules.get(0).toString());
        assertTrue(rules.get(1).toString().contains("minecraft:gravel"), rules.get(1).toString());
        assertTrue(rules.get(2).toString().contains("minecraft:gold_block"), rules.get(2).toString());
        assertTrue(rules.get(3).toString().contains("minecraft:stone"), rules.get(3).toString());
    }

    @Test
    void appendStaysReachableAfterANonBlockTerminal() {
        MaterialRule original = MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, false,
                net.minecraft.world.level.levelgen.placement.CaveSurface.FLOOR),
                MaterialRules.state(Blocks.DIRT.defaultBlockState()));
        MaterialRule composed = NoiseSettingsRebuilder.composeSurface(original,
                List.of(surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.APPEND, Blocks.GOLD_BLOCK)));

        var rules = encodeRule(composed).getAsJsonArray("sequence");
        assertEquals(2, rules.size(), rules.toString());
        assertTrue(rules.get(0).toString().contains("minecraft:condition"), rules.get(0).toString());
        assertTrue(rules.get(1).toString().contains("minecraft:gold_block"), rules.get(1).toString());
    }

    @Test
    void appendDescendsIntoHolderHolderReference() {
        MaterialRule referenced = MaterialRules.sequence(
                MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, false,
                        net.minecraft.world.level.levelgen.placement.CaveSurface.FLOOR),
                        MaterialRules.state(Blocks.GRAVEL.defaultBlockState())),
                MaterialRules.state(Blocks.STONE.defaultBlockState()));
        MaterialRule original = MaterialRules.sequence(
                MaterialRules.state(Blocks.DIRT.defaultBlockState()),
                new MaterialRule.HolderHolder(Holder.direct(referenced)));
        MaterialRule composed = NoiseSettingsRebuilder.composeSurface(original,
                List.of(surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.APPEND, Blocks.GOLD_BLOCK)));

        var rules = encodeRule(composed).getAsJsonArray("sequence");
        assertEquals(4, rules.size(), rules.toString());
        assertTrue(rules.get(0).toString().contains("minecraft:dirt"), rules.get(0).toString());
        assertTrue(rules.get(1).toString().contains("minecraft:gravel"), rules.get(1).toString());
        assertTrue(rules.get(2).toString().contains("minecraft:gold_block"), rules.get(2).toString());
        assertTrue(rules.get(3).toString().contains("minecraft:stone"), rules.get(3).toString());
    }

    @Test
    void routerWrapsFoldInOrderAndReplaceSwapsWholesale() {
        NoiseGeneratorSettings original = dummySettings();
        DensityFunction addend = DensityFunctions.constant(0.5F);
        DensityFunction multiplier = DensityFunctions.constant(2.0F);
        DensityFunction replacement = DensityFunctions.constant(1.0F);

        var rebuilt = NoiseSettingsRebuilder.rebuild(original, List.of(), List.of(
                wrap(WorldgenInjection.WrapNoiseRouter.RouterField.FINAL_DENSITY,
                        WorldgenInjection.WrapNoiseRouter.Operation.ADD, addend),
                wrap(WorldgenInjection.WrapNoiseRouter.RouterField.FINAL_DENSITY,
                        WorldgenInjection.WrapNoiseRouter.Operation.MULTIPLY, multiplier),
                wrap(WorldgenInjection.WrapNoiseRouter.RouterField.TEMPERATURE,
                        WorldgenInjection.WrapNoiseRouter.Operation.REPLACE, replacement)));

        // Fold order, proven by value: the dummy's original final density is
        // the constant 0, so multiply(add(0, 0.5), 2.0) computes 1.0. Reversed
        // order would give 0.5; replacing instead of wrapping would give 2.0.
        DensityFunction combined = rebuilt.noiseRouter().finalDensity();
        assertEquals("minecraft:mul", functionType(combined));
        assertEquals(1.0, combined.compileSampler(COMPILE_CONTEXT).sampleValue(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED, 0, 0, 0), 1e-9);
        assertSame(replacement, rebuilt.noiseRouter().temperature());
        // Fields nobody wrapped keep the original instances.
        assertSame(original.noiseRouter().chunkSurfaceLevel(), rebuilt.noiseRouter().chunkSurfaceLevel());
        assertSame(original.noiseRouter().continents(), rebuilt.noiseRouter().continents());
        assertSame(original.noiseRouter().ridges(), rebuilt.noiseRouter().ridges());
        // And the original settings object was not mutated.
        assertNotSame(original.noiseRouter(), rebuilt.noiseRouter());
    }

    @Test
    void everyRouterFieldIsAddressable() {
        NoiseGeneratorSettings original = dummySettings();
        for (var target : WorldgenInjection.WrapNoiseRouter.RouterField.values()) {
            DensityFunction replacement = DensityFunctions.constant(3.0F);
            var rebuilt = NoiseSettingsRebuilder.rebuild(original, List.of(),
                    List.of(wrap(target, WorldgenInjection.WrapNoiseRouter.Operation.REPLACE, replacement)));
            assertSame(replacement, NoiseSettingsRebuilder.field(rebuilt.noiseRouter(), target),
                    target.name());
            // Exactly one field changed: sampling a neighbour field still
            // returns the original instance.
            for (var other : WorldgenInjection.WrapNoiseRouter.RouterField.values()) {
                if (other == target) continue;
                assertSame(NoiseSettingsRebuilder.field(original.noiseRouter(), other),
                        NoiseSettingsRebuilder.field(rebuilt.noiseRouter(), other),
                        target + " must not disturb " + other);
            }
        }
    }

    @Test
    void surfaceAndRouterSurviveASingleRebuild() {
        NoiseGeneratorSettings original = dummySettings();
        DensityFunction replacement = DensityFunctions.constant(7.0F);
        var rebuilt = NoiseSettingsRebuilder.rebuild(original,
                List.of(surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.PREPEND, Blocks.STONE)),
                List.of(wrap(WorldgenInjection.WrapNoiseRouter.RouterField.EROSION,
                        WorldgenInjection.WrapNoiseRouter.Operation.REPLACE, replacement)));

        assertNotSame(original, rebuilt);
        assertNotEquals(original.materialRule(), rebuilt.materialRule());
        assertSame(replacement, rebuilt.noiseRouter().erosion());
        JsonObject sequence = encodeRule(rebuilt.materialRule().value());
        assertEquals("minecraft:sequence", sequence.get("type").getAsString());
        assertTrue(sequence.toString().contains("minecraft:stone"), sequence.toString());
    }

    @Test
    void minMaxAndMultiplyCombineThroughDensityFunctions() {
        DensityFunction current = DensityFunctions.constant(1.0F);
        DensityFunction other = DensityFunctions.constant(2.0F);
        assertEquals("minecraft:min", functionType(NoiseSettingsRebuilder.combine(
                WorldgenInjection.WrapNoiseRouter.Operation.MIN, current, other)));
        assertEquals("minecraft:max", functionType(NoiseSettingsRebuilder.combine(
                WorldgenInjection.WrapNoiseRouter.Operation.MAX, current, other)));
        assertEquals("minecraft:mul", functionType(NoiseSettingsRebuilder.combine(
                WorldgenInjection.WrapNoiseRouter.Operation.MULTIPLY, current, other)));
        assertEquals("minecraft:add", functionType(NoiseSettingsRebuilder.combine(
                WorldgenInjection.WrapNoiseRouter.Operation.ADD, current, other)));
        assertSame(other, NoiseSettingsRebuilder.combine(
                WorldgenInjection.WrapNoiseRouter.Operation.REPLACE, current, other));
        NoiseRouter router = dummySettings().noiseRouter();
        assertSame(current, NoiseSettingsRebuilder.withField(router,
                WorldgenInjection.WrapNoiseRouter.RouterField.RIDGES, current).ridges());
    }
}

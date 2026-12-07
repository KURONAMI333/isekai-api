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
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.SurfaceRules;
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

    private static WorldgenInjection.AddSurfaceRule surfaceRule(
            WorldgenInjection.AddSurfaceRule.Placement placement, net.minecraft.world.level.block.Block block) {
        return new WorldgenInjection.AddSurfaceRule(List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                placement, SurfaceRules.state(block.defaultBlockState()));
    }

    private static WorldgenInjection.WrapNoiseRouter wrap(
            WorldgenInjection.WrapNoiseRouter.RouterField target,
            WorldgenInjection.WrapNoiseRouter.Operation operation, DensityFunction function) {
        return new WorldgenInjection.WrapNoiseRouter(List.of(Level.OVERWORLD), 0, LoadPredicate.ALWAYS,
                target, operation, function);
    }

    /** The {@code "type"} of a density function encoded through its direct codec. */
    private static String functionType(DensityFunction function) {
        var encoded = DensityFunction.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, function)
                .getOrThrow(true, msg -> { throw new AssertionError("encode failed: " + msg); });
        if (!encoded.isJsonObject()) return "<number:" + encoded + ">";
        return encoded.getAsJsonObject().get("type").getAsString();
    }

    private static com.google.gson.JsonObject functionJson(DensityFunction function) {
        var encoded = DensityFunction.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, function)
                .getOrThrow(true, msg -> { throw new AssertionError("encode failed: " + msg); });
        return JsonParser.parseString(encoded.toString()).getAsJsonObject();
    }

    private static JsonObject encodeRule(SurfaceRules.RuleSource rule) {
        var encoded = SurfaceRules.RuleSource.CODEC.encodeStart(JsonOps.INSTANCE, rule)
                .getOrThrow(true, msg -> { throw new AssertionError("encode failed: " + msg); });
        return JsonParser.parseString(encoded.toString()).getAsJsonObject();
    }

    @Test
    void emptyDeclarationListsReturnTheOriginalInstance() {
        NoiseGeneratorSettings original = NoiseGeneratorSettings.dummy();
        assertSame(original, NoiseSettingsRebuilder.rebuild(original, List.of(), List.of()));
    }

    @Test
    void prependsComeFirstAppendsLastOriginalInTheMiddle() {
        NoiseGeneratorSettings original = NoiseGeneratorSettings.dummy();
        var rebuilt = NoiseSettingsRebuilder.rebuild(original,
                List.of(surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.PREPEND, Blocks.STONE),
                        surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.PREPEND, Blocks.DIRT),
                        surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.APPEND, Blocks.GLASS)),
                List.of());

        JsonObject sequence = encodeRule(rebuilt.surfaceRule());
        assertEquals("minecraft:sequence", sequence.get("type").getAsString());
        var rules = sequence.getAsJsonArray("sequence");
        assertEquals(4, rules.size(), sequence.toString());
        assertTrue(rules.get(0).toString().contains("minecraft:stone"), rules.get(0).toString());
        assertTrue(rules.get(1).toString().contains("minecraft:dirt"), rules.get(1).toString());
        // Element 2 is the original (dummy air) rule; element 3 is the append.
        assertTrue(rules.get(3).toString().contains("minecraft:glass"), rules.get(3).toString());
        // Untouched parts carry over.
        assertSame(original.noiseRouter(), rebuilt.noiseRouter());
        assertEquals(original.seaLevel(), rebuilt.seaLevel());
        assertEquals(original.defaultBlock(), rebuilt.defaultBlock());
    }

    @Test
    void routerWrapsFoldInOrderAndReplaceSwapsWholesale() {
        NoiseGeneratorSettings original = NoiseGeneratorSettings.dummy();
        DensityFunction addend = DensityFunctions.constant(0.5);
        DensityFunction multiplier = DensityFunctions.constant(2.0);
        DensityFunction replacement = DensityFunctions.constant(1.0);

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
        DensityFunction.FunctionContext ctx = new DensityFunction.FunctionContext() {
            @Override public int blockX() { return 0; }
            @Override public int blockY() { return 0; }
            @Override public int blockZ() { return 0; }
        };
        assertEquals(1.0, combined.compute(ctx), 1e-9);
        assertSame(replacement, rebuilt.noiseRouter().temperature());
        // Fields nobody wrapped keep the original instances.
        assertSame(original.noiseRouter().barrierNoise(), rebuilt.noiseRouter().barrierNoise());
        assertSame(original.noiseRouter().continents(), rebuilt.noiseRouter().continents());
        assertSame(original.noiseRouter().veinGap(), rebuilt.noiseRouter().veinGap());
        // And the original settings object was not mutated.
        assertNotSame(original.noiseRouter(), rebuilt.noiseRouter());
    }

    @Test
    void everyRouterFieldIsAddressable() {
        NoiseGeneratorSettings original = NoiseGeneratorSettings.dummy();
        for (var target : WorldgenInjection.WrapNoiseRouter.RouterField.values()) {
            DensityFunction replacement = DensityFunctions.constant(3.0);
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
        NoiseGeneratorSettings original = NoiseGeneratorSettings.dummy();
        DensityFunction replacement = DensityFunctions.constant(7.0);
        var rebuilt = NoiseSettingsRebuilder.rebuild(original,
                List.of(surfaceRule(WorldgenInjection.AddSurfaceRule.Placement.PREPEND, Blocks.STONE)),
                List.of(wrap(WorldgenInjection.WrapNoiseRouter.RouterField.EROSION,
                        WorldgenInjection.WrapNoiseRouter.Operation.REPLACE, replacement)));

        assertNotSame(original, rebuilt);
        assertNotEquals(original.surfaceRule(), rebuilt.surfaceRule());
        assertSame(replacement, rebuilt.noiseRouter().erosion());
        JsonObject sequence = encodeRule(rebuilt.surfaceRule());
        assertEquals("minecraft:sequence", sequence.get("type").getAsString());
        assertTrue(sequence.toString().contains("minecraft:stone"), sequence.toString());
    }

    @Test
    void minMaxAndMultiplyCombineThroughDensityFunctions() {
        DensityFunction current = DensityFunctions.constant(1.0);
        DensityFunction other = DensityFunctions.constant(2.0);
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
        NoiseRouter router = NoiseGeneratorSettings.dummy().noiseRouter();
        assertSame(current, NoiseSettingsRebuilder.withField(router,
                WorldgenInjection.WrapNoiseRouter.RouterField.RIDGES, current).ridges());
    }
}

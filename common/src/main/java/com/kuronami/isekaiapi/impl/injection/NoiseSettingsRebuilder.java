package com.kuronami.isekaiapi.impl.injection;

import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;

/**
 * Composes one dimension's surface-rule additions and noise-router wraps into
 * a single rebuilt {@link NoiseGeneratorSettings}.
 *
 * <p>Both edits land in one new settings object: surface rules are sequenced
 * as prepends (in the given order), then the dimension's own rule, then
 * appends; each router field is folded through its wraps in the given order.
 * Building them separately and swapping twice would lose whichever landed
 * first, so the applier always rebuilds once from both lists. With both lists
 * empty the original settings instance is returned unchanged.
 *
 * <p>Callers pass the lists already sorted (priority, then declaration id);
 * this class preserves the given order within each group.
 */
@ApiStatus.Internal
public final class NoiseSettingsRebuilder {

    private NoiseSettingsRebuilder() {}

    /**
     * Rebuild {@code original} with the given surface-rule additions and
     * router wraps applied. Returns {@code original} itself when both lists
     * are empty.
     */
    public static NoiseGeneratorSettings rebuild(NoiseGeneratorSettings original,
                                                 List<WorldgenInjection.AddSurfaceRule> surfaceRules,
                                                 List<WorldgenInjection.WrapNoiseRouter> routerWraps) {
        if (surfaceRules.isEmpty() && routerWraps.isEmpty()) {
            return original;
        }
        SurfaceRules.RuleSource surface = composeSurface(original.surfaceRule(), surfaceRules);
        NoiseRouter router = original.noiseRouter();
        for (WorldgenInjection.WrapNoiseRouter wrap : routerWraps) {
            DensityFunction current = field(router, wrap.target());
            DensityFunction combined = combine(wrap.operation(), current, wrap.function());
            router = withField(router, wrap.target(), combined);
        }
        return new NoiseGeneratorSettings(
                original.noiseSettings(),
                original.defaultBlock(),
                original.defaultFluid(),
                router,
                surface,
                original.spawnTarget(),
                original.seaLevel(),
                original.disableMobGeneration(),
                original.aquifersEnabled(),
                original.oreVeinsEnabled(),
                original.useLegacyRandomSource());
    }

    /** Prepends in order, the original rule, then appends in order. */
    public static SurfaceRules.RuleSource composeSurface(SurfaceRules.RuleSource original,
                                                  List<WorldgenInjection.AddSurfaceRule> surfaceRules) {
        if (surfaceRules.isEmpty()) return original;
        List<SurfaceRules.RuleSource> sequence = new ArrayList<>(surfaceRules.size() + 1);
        for (WorldgenInjection.AddSurfaceRule rule : surfaceRules) {
            if (rule.placement() == WorldgenInjection.AddSurfaceRule.Placement.PREPEND) {
                sequence.add(rule.rule());
            }
        }
        sequence.add(original);
        for (WorldgenInjection.AddSurfaceRule rule : surfaceRules) {
            if (rule.placement() == WorldgenInjection.AddSurfaceRule.Placement.APPEND) {
                sequence.add(rule.rule());
            }
        }
        return SurfaceRules.sequence(sequence.toArray(new SurfaceRules.RuleSource[0]));
    }

    /** Combine a router field's current value with a wrapping function. */
    public static DensityFunction combine(WorldgenInjection.WrapNoiseRouter.Operation operation,
                                   DensityFunction current, DensityFunction function) {
        return switch (operation) {
            case ADD -> DensityFunctions.add(current, function);
            case MULTIPLY -> DensityFunctions.mul(current, function);
            case MIN -> DensityFunctions.min(current, function);
            case MAX -> DensityFunctions.max(current, function);
            case REPLACE -> function;
        };
    }

    /** Read one router field. */
    public static DensityFunction field(NoiseRouter router, WorldgenInjection.WrapNoiseRouter.RouterField target) {
        return switch (target) {
            case BARRIER -> router.barrierNoise();
            case FLUID_LEVEL_FLOODEDNESS -> router.fluidLevelFloodednessNoise();
            case FLUID_LEVEL_SPREAD -> router.fluidLevelSpreadNoise();
            case LAVA -> router.lavaNoise();
            case TEMPERATURE -> router.temperature();
            case VEGETATION -> router.vegetation();
            case CONTINENTS -> router.continents();
            case EROSION -> router.erosion();
            case DEPTH -> router.depth();
            case RIDGES -> router.ridges();
            case INITIAL_DENSITY_WITHOUT_JAGGEDNESS -> router.initialDensityWithoutJaggedness();
            case FINAL_DENSITY -> router.finalDensity();
            case VEIN_TOGGLE -> router.veinToggle();
            case VEIN_RIDGED -> router.veinRidged();
            case VEIN_GAP -> router.veinGap();
        };
    }

    /** Return a copy of {@code router} with one field replaced. */
    public static NoiseRouter withField(NoiseRouter router, WorldgenInjection.WrapNoiseRouter.RouterField target,
                                 DensityFunction value) {
        DensityFunction barrier = router.barrierNoise();
        DensityFunction fluidLevelFloodedness = router.fluidLevelFloodednessNoise();
        DensityFunction fluidLevelSpread = router.fluidLevelSpreadNoise();
        DensityFunction lava = router.lavaNoise();
        DensityFunction temperature = router.temperature();
        DensityFunction vegetation = router.vegetation();
        DensityFunction continents = router.continents();
        DensityFunction erosion = router.erosion();
        DensityFunction depth = router.depth();
        DensityFunction ridges = router.ridges();
        DensityFunction initialDensity = router.initialDensityWithoutJaggedness();
        DensityFunction finalDensity = router.finalDensity();
        DensityFunction veinToggle = router.veinToggle();
        DensityFunction veinRidged = router.veinRidged();
        DensityFunction veinGap = router.veinGap();
        switch (target) {
            case BARRIER -> barrier = value;
            case FLUID_LEVEL_FLOODEDNESS -> fluidLevelFloodedness = value;
            case FLUID_LEVEL_SPREAD -> fluidLevelSpread = value;
            case LAVA -> lava = value;
            case TEMPERATURE -> temperature = value;
            case VEGETATION -> vegetation = value;
            case CONTINENTS -> continents = value;
            case EROSION -> erosion = value;
            case DEPTH -> depth = value;
            case RIDGES -> ridges = value;
            case INITIAL_DENSITY_WITHOUT_JAGGEDNESS -> initialDensity = value;
            case FINAL_DENSITY -> finalDensity = value;
            case VEIN_TOGGLE -> veinToggle = value;
            case VEIN_RIDGED -> veinRidged = value;
            case VEIN_GAP -> veinGap = value;
        }
        return new NoiseRouter(barrier, fluidLevelFloodedness, fluidLevelSpread, lava,
                temperature, vegetation, continents, erosion, depth, ridges,
                initialDensity, finalDensity, veinToggle, veinRidged, veinGap);
    }
}

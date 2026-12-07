package com.kuronami.isekaiapi.impl.injection;

import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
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
        MaterialRule surface = composeSurface(original.materialRule().value(), surfaceRules);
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
                Holder.direct(surface),
                original.spawnTarget(),
                original.seaLevel(),
                original.disableMobGeneration(),
                original.aquifers(),
                original.useLegacyRandomSource(),
                original.debugFunctions());
    }

    /** Prepends in order, the original rule, then appends in order. */
    public static MaterialRule composeSurface(MaterialRule original,
                                                  List<WorldgenInjection.AddSurfaceRule> surfaceRules) {
        if (surfaceRules.isEmpty()) return original;
        List<MaterialRule> sequence = new ArrayList<>(surfaceRules.size() + 1);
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
        return MaterialRules.sequence(sequence.toArray(new MaterialRule[0]));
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
            case TEMPERATURE -> router.temperature();
            case VEGETATION -> router.vegetation();
            case CONTINENTS -> router.continents();
            case EROSION -> router.erosion();
            case DEPTH -> router.depth();
            case RIDGES -> router.ridges();
            case CHUNK_SURFACE_LEVEL -> router.chunkSurfaceLevel();
            case FINAL_DENSITY -> router.finalDensity();
        };
    }

    /** Return a copy of {@code router} with one field replaced. */
    public static NoiseRouter withField(NoiseRouter router, WorldgenInjection.WrapNoiseRouter.RouterField target,
                                 DensityFunction value) {
        DensityFunction temperature = router.temperature();
        DensityFunction vegetation = router.vegetation();
        DensityFunction continents = router.continents();
        DensityFunction erosion = router.erosion();
        DensityFunction depth = router.depth();
        DensityFunction ridges = router.ridges();
        DensityFunction chunkSurfaceLevel = router.chunkSurfaceLevel();
        DensityFunction finalDensity = router.finalDensity();
        switch (target) {
            case TEMPERATURE -> temperature = value;
            case VEGETATION -> vegetation = value;
            case CONTINENTS -> continents = value;
            case EROSION -> erosion = value;
            case DEPTH -> depth = value;
            case RIDGES -> ridges = value;
            case CHUNK_SURFACE_LEVEL -> chunkSurfaceLevel = value;
            case FINAL_DENSITY -> finalDensity = value;
        }
        return new NoiseRouter(temperature, vegetation, continents, erosion, depth, ridges,
                chunkSurfaceLevel, finalDensity);
    }
}

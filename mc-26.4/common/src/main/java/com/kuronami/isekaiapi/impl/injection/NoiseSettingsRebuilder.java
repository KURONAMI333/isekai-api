package com.kuronami.isekaiapi.impl.injection;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.surfacerule.VanillaNetherSurfaceRule;
import com.kuronami.isekaiapi.surfacerule.VanillaOverworldSurfaceRule;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.rule.BlockRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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

    /**
     * Prepends in order, the original rule, then appends in order.
     *
     * <p>Appends are inserted <em>before</em> a trailing unconditional block rule of the
     * original (26.4's overworld rule ends with {@code minecraft:stone}, which would swallow
     * everything after it). A trailing {@link SequenceRule} is descended into. When the
     * terminal block lives behind a rule that cannot be split (an opaque rule type), the
     * append stays after it and a warning says it will never run.
     */
    public static MaterialRule composeSurface(MaterialRule original,
                                                  List<WorldgenInjection.AddSurfaceRule> surfaceRules) {
        if (surfaceRules.isEmpty()) return original;
        List<MaterialRule> prepends = new ArrayList<>();
        List<MaterialRule> appends = new ArrayList<>();
        for (WorldgenInjection.AddSurfaceRule rule : surfaceRules) {
            if (rule.placement() == WorldgenInjection.AddSurfaceRule.Placement.PREPEND) {
                prepends.add(rule.rule());
            } else {
                appends.add(rule.rule());
            }
        }
        List<MaterialRule> base = new ArrayList<>();
        if (!appends.isEmpty()) {
            Optional<List<MaterialRule>> inserted = insertBeforeTerminalBlock(original, appends);
            if (inserted.isPresent()) {
                base.addAll(inserted.get());
            } else {
                if (endsWithUnconditionalBlock(original)) {
                    IsekaiApi.LOGGER.warn(
                            "[Isekai] add_surface_rule(append): the base material rule ends with an "
                                    + "unconditional block that cannot be split, so the appended rule(s) "
                                    + "will never run. Use a sequence-based base rule, or "
                                    + "vanilla_overworld_surface with include_default_stone=false "
                                    + "followed by your rule and a final stone block.");
                }
                base.add(original);
                base.addAll(appends);
            }
        } else {
            base.add(original);
        }
        if (prepends.isEmpty()) {
            return MaterialRules.sequence(base);
        }
        List<MaterialRule> out = new ArrayList<>(prepends.size() + base.size());
        out.addAll(prepends);
        out.addAll(base);
        return MaterialRules.sequence(out);
    }

    /**
     * Rebuild {@code rule} as a flat entry list with {@code toInsert} placed immediately
     * before its trailing unconditional {@link BlockRule}, descending through trailing
     * {@link SequenceRule}s. Empty when the terminal rule is not a plain block rule.
     */
    private static Optional<List<MaterialRule>> insertBeforeTerminalBlock(MaterialRule rule,
                                                                          List<MaterialRule> toInsert) {
        if (rule instanceof MaterialRule.HolderHolder holderHolder && holderHolder.holder().isBound()) {
            return insertBeforeTerminalBlock(holderHolder.holder().value(), toInsert);
        }
        if (rule instanceof BlockRule) {
            List<MaterialRule> out = new ArrayList<>(toInsert.size() + 1);
            out.addAll(toInsert);
            out.add(rule);
            return Optional.of(out);
        }
        if (rule instanceof SequenceRule sequence) {
            List<MaterialRule> children = sequence.sequence();
            if (children.isEmpty()) return Optional.empty();
            Optional<List<MaterialRule>> replaced =
                    insertBeforeTerminalBlock(children.getLast(), toInsert);
            if (replaced.isPresent()) {
                List<MaterialRule> out = new ArrayList<>(children.size() - 1 + replaced.get().size());
                out.addAll(children.subList(0, children.size() - 1));
                out.addAll(replaced.get());
                return Optional.of(out);
            }
        }
        return Optional.empty();
    }

    /** True when the rule's last evaluable branch is an unconditional block fill. */
    private static boolean endsWithUnconditionalBlock(MaterialRule rule) {
        if (rule instanceof MaterialRule.HolderHolder holderHolder && holderHolder.holder().isBound()) {
            return endsWithUnconditionalBlock(holderHolder.holder().value());
        }
        if (rule instanceof BlockRule) {
            return true;
        }
        if (rule instanceof SequenceRule sequence) {
            List<MaterialRule> children = sequence.sequence();
            return !children.isEmpty() && endsWithUnconditionalBlock(children.getLast());
        }
        // Rules whose tree always ends in a block fill but are opaque to this class.
        if (rule instanceof VanillaOverworldSurfaceRule overworld) {
            return overworld.includeDefaultStone();
        }
        return rule instanceof VanillaNetherSurfaceRule;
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

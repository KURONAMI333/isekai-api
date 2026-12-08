package com.kuronami.isekaiapi.validation;

import com.kuronami.isekaiapi.api.Isekai;
import com.kuronami.isekaiapi.api.injection.WorldgenInjection;
import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Coexistence-layer diagnosis behind {@code /isekai validate injections}:
 * every registered {@link WorldgenInjection} declaration checked against the
 * live registries before anyone wonders why a dimension did not change.
 *
 * <p>The checks, per declaration:
 *
 * <ul>
 *   <li>every named dimension exists in the level-stem registry (WARN per
 *       missing dimension — the declaration applies there to nothing)</li>
 *   <li>every biome the declaration references exists (ERROR): the
 *       replacement biome of the three biome-replacement variants, and
 *       every point biome of an {@code add_points} declaration</li>
 *   <li>an {@code add_points} declaration while TerraBlender is loaded
 *       (WARN) — the applier skips {@code add_points} then, because
 *       TerraBlender searches its own tree over the shared preset</li>
 *   <li>an {@code add_points} declaration naming a vanilla dimension
 *       (WARN) — the points land on the shared multi-noise preset, so every
 *       dimension using that preset gains them, not only the named one</li>
 *   <li>a declaration with no dimensions at all (WARN) — it applies
 *       nowhere, which is almost never what its author meant</li>
 *   <li>a declaration whose load predicate does not hold right now (INFO) —
 *       it will be skipped at the next server start under the current mod
 *       set</li>
 *   <li>an {@code add_points} declaration with no points, or a biome
 *       replacement with empty targets (WARN) — the declaration can never
 *       change any position</li>
 * </ul>
 *
 * <p>The decision logic is the pure {@link #diagnose} overload (existence
 * probes and the TerraBlender flag are parameters, so the rules are
 * unit-testable without a server); {@link #validate} only gathers them from
 * the running server.
 * @since 3.1.0
 */
@ApiStatus.Internal
public final class InjectionDiagnostics {

    private InjectionDiagnostics() {
    }

    /** Severity of one diagnostic line. */
    public enum Severity { ERROR, WARN, INFO }

    /** One diagnostic line. {@code message} is player-facing and names its subject. */
    public record Issue(Severity severity, String message) {
    }

    /**
     * The full result. {@link #isOk()} is false only for {@link Severity#ERROR}.
     */
    public record Report(int declarationsChecked, List<Issue> issues) {

        public Report {
            issues = List.copyOf(issues);
        }

        /** Whether no ERROR-severity issue was found. */
        public boolean isOk() {
            return issues.stream().noneMatch(i -> i.severity() == Severity.ERROR);
        }

        /** How many issues carry {@code severity}. */
        public long count(Severity severity) {
            return issues.stream().filter(i -> i.severity() == severity).count();
        }
    }

    /**
     * Diagnose every registered declaration on the running server.
     *
     * @param server the running server (registry access source)
     * @return the aggregated report; never {@code null}
     * @since 3.1.0
     */
    public static Report validate(MinecraftServer server) {
        var biomeRegistry = server.registryAccess().registryOrThrow(Registries.BIOME);
        var stemRegistry = server.registryAccess().registryOrThrow(Registries.LEVEL_STEM);
        java.util.Set<ResourceKey<Level>> dimensions = stemRegistry.registryKeySet().stream()
                .map(key -> ResourceKey.create(Registries.DIMENSION, key.location()))
                .collect(Collectors.toSet());
        boolean terrablenderLoaded = IsekaiPlatforms.get().isModLoaded("terrablender");
        Map<ResourceLocation, WorldgenInjection> declarations = Isekai.injections().all();

        List<Issue> issues = diagnose(
                declarations,
                biomeRegistry::containsKey,
                dimensions::contains,
                terrablenderLoaded);
        return new Report(declarations.size(), issues);
    }

    /**
     * Run every check over {@code declarations} (iteration follows the
     * map's own order).
     *
     * @param declarations the declarations to diagnose, by id
     * @param biomeExists whether a biome key resolves in the biome registry
     * @param dimensionExists whether a dimension key resolves in the level-stem registry
     * @param terrablenderLoaded whether TerraBlender is present in this instance
     * @return the issues found, in declaration order; empty when clean
     * @since 3.1.0
     */
    public static List<Issue> diagnose(Map<ResourceLocation, WorldgenInjection> declarations,
                                       Predicate<ResourceKey<Biome>> biomeExists,
                                       Predicate<ResourceKey<Level>> dimensionExists,
                                       boolean terrablenderLoaded) {
        List<Issue> issues = new ArrayList<>();
        for (Map.Entry<ResourceLocation, WorldgenInjection> entry : declarations.entrySet()) {
            String id = entry.getKey().toString();
            WorldgenInjection injection = entry.getValue();

            if (injection.dimensions().isEmpty()) {
                issues.add(new Issue(Severity.WARN, id
                        + ": declares no dimensions — it applies nowhere"));
            }
            boolean predicateHolds;
            try {
                predicateHolds = injection.predicate().test();
            } catch (RuntimeException e) {
                issues.add(new Issue(Severity.INFO, id + ": predicate evaluation failed ("
                        + e + ") — the declaration will be skipped at the next server start"));
                predicateHolds = false;
            }
            if (!predicateHolds) {
                issues.add(new Issue(Severity.INFO, id + ": load predicate does not hold — "
                        + "the declaration will not be applied at the next server start "
                        + "under the current mod set"));
            }
            for (ResourceKey<Level> dimension : injection.dimensions()) {
                if (!dimensionExists.test(dimension)) {
                    issues.add(new Issue(Severity.WARN, id + ": dimension "
                            + dimension.location() + " is not in the level-stem registry"
                            + " (no such dimension — the declaration has no effect there)"));
                }
            }

            switch (injection) {
                case WorldgenInjection.ForceBiomePlacement forced ->
                        checkReplacement(id, forced.replacement(), biomeExists, issues);
                case WorldgenInjection.ReplaceBiomePartially partial -> {
                    checkReplacement(id, partial.replacement(), biomeExists, issues);
                    checkTargets(id, partial.targets(), issues);
                }
                case WorldgenInjection.ReplaceBiomeFully fully -> {
                    checkReplacement(id, fully.replacement(), biomeExists, issues);
                    checkTargets(id, fully.targets(), issues);
                }
                case WorldgenInjection.AddBiomePoints addPoints -> {
                    if (addPoints.points().isEmpty()) {
                        issues.add(new Issue(Severity.WARN, id + ": add_points declares no "
                                + "points — it can never change any biome"));
                    }
                    if (terrablenderLoaded) {
                        issues.add(new Issue(Severity.WARN, id + ": add_points will be skipped"
                                + " — TerraBlender is loaded and keeps its own search tree over"
                                + " the shared preset, so the points would never be looked up"));
                    }
                    for (WorldgenInjection.AddBiomePoints.ClimatePointEntry point : addPoints.points()) {
                        if (!biomeExists.test(point.biome())) {
                            issues.add(new Issue(Severity.ERROR, id + ": add_points biome "
                                    + point.biome().location() + " is not in the biome registry"
                                    + " (that point is skipped at apply time)"));
                        }
                    }
                    List<String> shared = addPoints.dimensions().stream()
                            .filter(d -> d.equals(Level.OVERWORLD)
                                    || d.equals(Level.NETHER) || d.equals(Level.END))
                            .map(d -> d.location().toString())
                            .toList();
                    if (!shared.isEmpty()) {
                        issues.add(new Issue(Severity.WARN, id + ": add_points on " + shared
                                + " extends the shared multi-noise preset — every dimension"
                                + " using that preset gains the new points, not only the"
                                + " named one"));
                    }
                }
                default -> {
                    // Surface-rule and router-wrap declarations reference no
                    // biome; their checks above (dimensions) are complete.
                }
            }
        }
        return issues;
    }

    private static void checkTargets(String id, com.kuronami.isekaiapi.api.remap.BiomeSelection targets,
                                     List<Issue> issues) {
        if (targets.isEmpty()) {
            issues.add(new Issue(Severity.WARN, id + ": targets select nothing (no biome keys "
                    + "or tags) — the replacement can never trigger"));
        }
    }

    private static void checkReplacement(String id, ResourceKey<Biome> replacement,
                                         Predicate<ResourceKey<Biome>> biomeExists,
                                         List<Issue> issues) {
        if (!biomeExists.test(replacement)) {
            issues.add(new Issue(Severity.ERROR, id + ": replacement biome "
                    + replacement.location() + " is not in the biome registry"));
        }
    }
}

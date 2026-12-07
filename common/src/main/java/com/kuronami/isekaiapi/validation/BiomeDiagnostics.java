package com.kuronami.isekaiapi.validation;

import com.kuronami.isekaiapi.mixin.BiomeClimateAccessor;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Biome diagnosis behind {@code /isekai validate biome <namespace>}: for
 * every biome in the named namespace (or every non-vanilla biome for the
 * namespace {@code all}), is its generation table complete and do its
 * climate numbers stay inside the ranges vanilla data uses?
 *
 * <p>The checks, per biome:
 *
 * <ul>
 *   <li>the {@code features} table holds exactly one list per
 *       {@link GenerationStep.Decoration} step (ERROR otherwise — a short
 *       table means the biome JSON was hand-edited wrong, and vanilla
 *       tolerates it silently)</li>
 *   <li>every referenced placed feature, configured carver and spawner
 *       entity type exists in its registry (ERROR per missing reference)</li>
 *   <li>the biome belongs to at least one of vanilla's dimension tags
 *       ({@code #minecraft:is_overworld}, {@code #minecraft:is_nether},
 *       {@code #minecraft:is_end}) — WARN when it belongs to none, because
 *       structures, weather and other mods key off those tags</li>
 *   <li>temperature stays in {@code [-2.0, 3.0]} and downfall in
 *       {@code [0.0, 1.0]} — WARN outside, since values beyond those bands
 *       produce frozen-ocean physics or rain amount the game was not tuned
 *       for</li>
 * </ul>
 *
 * <p>The decision logic lives in the pure {@link #check} overload so it is
 * unit-testable without a server; {@link #validate(MinecraftServer, String)}
 * only gathers facts from the live registries and feeds them in.
 * @since 3.2.0
 */
@ApiStatus.Internal
public final class BiomeDiagnostics {

    /** Lowest temperature vanilla data uses; below it a biome is almost surely mistyped. */
    static final float MIN_TEMPERATURE = -2.0F;
    /** Highest temperature vanilla data uses; above it a biome is almost surely mistyped. */
    static final float MAX_TEMPERATURE = 3.0F;

    /** Vanilla tag: biomes that belong in overworld-style dimensions. */
    static final TagKey<Biome> IS_OVERWORLD = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath("minecraft", "is_overworld"));
    /** Vanilla tag: biomes that belong in nether-style dimensions. */
    static final TagKey<Biome> IS_NETHER = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath("minecraft", "is_nether"));
    /** Vanilla tag: biomes that belong in end-style dimensions. */
    static final TagKey<Biome> IS_END = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath("minecraft", "is_end"));

    private BiomeDiagnostics() {
    }

    /** Severity of one diagnostic line. */
    public enum Severity { ERROR, WARN, INFO }

    /** One diagnostic line. {@code message} is player-facing and names its subject. */
    public record Issue(Severity severity, String message) {
    }

    /**
     * The full result. {@link #isOk()} is false only for {@link Severity#ERROR}.
     */
    public record Report(String namespace, int biomesChecked, List<Issue> issues) {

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
     * The facts one biome diagnosis needs, extracted from a live biome (or
     * built by hand in tests). Reference lists hold registry ids as the
     * biome names them; {@code unboundReferences} counts live references
     * whose holder has no registry key at all.
     */
    public record BiomeFacts(ResourceLocation id, float temperature, float downfall,
                             int featureSteps,
                             List<ResourceLocation> placedFeatures,
                             List<ResourceLocation> carvers,
                             List<ResourceLocation> spawnerEntities,
                             int unboundReferences,
                             boolean inOverworldTag, boolean inNetherTag, boolean inEndTag) {

        public BiomeFacts {
            placedFeatures = List.copyOf(placedFeatures);
            carvers = List.copyOf(carvers);
            spawnerEntities = List.copyOf(spawnerEntities);
        }
    }

    /** The registry contents the reference checks compare against. */
    public record RegistryView(Set<ResourceLocation> placedFeatures,
                               Set<ResourceLocation> carvers,
                               Set<ResourceLocation> entityTypes) {

        public RegistryView {
            placedFeatures = Set.copyOf(placedFeatures);
            carvers = Set.copyOf(carvers);
            entityTypes = Set.copyOf(entityTypes);
        }
    }

    /**
     * Run every check for one biome against the registry contents.
     *
     * @param facts the extracted biome facts
     * @param view the known registry ids to resolve references against
     * @return the issues for this biome, in check order; empty when clean
     * @since 3.2.0
     */
    public static List<Issue> check(BiomeFacts facts, RegistryView view) {
        List<Issue> issues = new ArrayList<>();
        String id = facts.id().toString();
        int expectedSteps = GenerationStep.Decoration.values().length;
        if (facts.featureSteps() != expectedSteps && "minecraft".equals(facts.id().getNamespace())) {
            // Vanilla's code-built nether/end biomes carry short feature
            // tables by construction (the builder only grows to the last
            // non-empty step); that is not a truncated datapack table.
            issues.add(new Issue(Severity.INFO, id + ": features table has "
                    + facts.featureSteps() + " step(s)"
                    + " (vanilla code-built biome; datapack biomes need one list per step)"));
        } else if (facts.featureSteps() != expectedSteps) {
            issues.add(new Issue(Severity.ERROR, id + ": features table has " + facts.featureSteps()
                    + " step(s), expected " + expectedSteps + " (one per GenerationStep.Decoration)"));
        }
        if (facts.unboundReferences() > 0) {
            issues.add(new Issue(Severity.ERROR, id + ": " + facts.unboundReferences()
                    + " feature/carver/spawner reference(s) have no registry key (unbound holder)"));
        }
        for (ResourceLocation feature : facts.placedFeatures()) {
            if (!view.placedFeatures().contains(feature)) {
                issues.add(new Issue(Severity.ERROR, id + ": placed feature " + feature
                        + " is not in the placed-feature registry"));
            }
        }
        for (ResourceLocation carver : facts.carvers()) {
            if (!view.carvers().contains(carver)) {
                issues.add(new Issue(Severity.ERROR, id + ": configured carver " + carver
                        + " is not in the configured-carver registry"));
            }
        }
        for (ResourceLocation entity : facts.spawnerEntities()) {
            if (!view.entityTypes().contains(entity)) {
                issues.add(new Issue(Severity.ERROR, id + ": spawner entity " + entity
                        + " is not in the entity-type registry"));
            }
        }
        if (!facts.inOverworldTag() && !facts.inNetherTag() && !facts.inEndTag()) {
            issues.add(new Issue(Severity.WARN, id + " belongs to none of #minecraft:is_overworld, "
                    + "#minecraft:is_nether or #minecraft:is_end — structures, weather and other "
                    + "mods that key off those tags will skip it"));
        }
        if (Float.isNaN(facts.temperature())
                || facts.temperature() < MIN_TEMPERATURE
                || facts.temperature() > MAX_TEMPERATURE) {
            issues.add(new Issue(Severity.WARN, id + ": temperature " + facts.temperature()
                    + " is outside [" + MIN_TEMPERATURE + ", " + MAX_TEMPERATURE + "]"));
        }
        if (Float.isNaN(facts.downfall()) || facts.downfall() < 0.0F || facts.downfall() > 1.0F) {
            issues.add(new Issue(Severity.WARN, id + ": downfall " + facts.downfall()
                    + " is outside [0.0, 1.0]"));
        }
        return issues;
    }

    /**
     * Diagnose every biome in {@code namespace} on the running server. The
     * namespace {@code "all"} means every non-vanilla biome.
     *
     * @param server the running server (registry access source)
     * @param namespace biome namespace to check, or {@code "all"}
     * @return the aggregated report; never {@code null}
     * @since 3.2.0
     */
    public static Report validate(MinecraftServer server, String namespace) {
        Registry<Biome> biomes = server.registryAccess().registryOrThrow(Registries.BIOME);
        RegistryView view = new RegistryView(
                keySet(server.registryAccess().registryOrThrow(Registries.PLACED_FEATURE)),
                keySet(server.registryAccess().registryOrThrow(Registries.CONFIGURED_CARVER)),
                BuiltInRegistries.ENTITY_TYPE.keySet());

        List<Issue> issues = new ArrayList<>();
        int checked = 0;
        for (ResourceKey<Biome> key : biomes.registryKeySet()) {
            ResourceLocation id = key.location();
            Holder<Biome> holder = biomes.getHolder(key).orElse(null);
            if (holder == null) continue;
            boolean selected = "all".equals(namespace)
                    ? !"minecraft".equals(id.getNamespace())
                    : namespace.equals(id.getNamespace());
            if (!selected) continue;
            checked++;
            issues.addAll(check(factsOf(holder, id), view));
        }
        if (checked == 0) {
            issues.add(new Issue(Severity.INFO, "no biomes found in namespace " + namespace
                    + ("all".equals(namespace) ? " outside vanilla" : "")));
        }
        return new Report(namespace, checked, issues);
    }

    private static BiomeFacts factsOf(Holder<Biome> holder, ResourceLocation id) {
        Biome biome = holder.value();
        var climate = ((BiomeClimateAccessor) (Object) biome).isekai$climateSettings();

        List<ResourceLocation> features = new ArrayList<>();
        int unbound = 0;
        var featureSteps = biome.getGenerationSettings().features();
        for (var stepFeatures : featureSteps) {
            for (Holder<PlacedFeature> feature : stepFeatures) {
                var key = feature.unwrapKey();
                if (key.isPresent()) {
                    features.add(key.get().location());
                } else {
                    unbound++;
                }
            }
        }

        List<ResourceLocation> carvers = new ArrayList<>();
        for (GenerationStep.Carving step : GenerationStep.Carving.values()) {
            for (Holder<ConfiguredWorldCarver<?>> carver : biome.getGenerationSettings().getCarvers(step)) {
                var key = carver.unwrapKey();
                if (key.isPresent()) {
                    carvers.add(key.get().location());
                } else {
                    unbound++;
                }
            }
        }

        MobSpawnSettings mobSettings = biome.getMobSettings();
        List<ResourceLocation> entities = new ArrayList<>();
        for (net.minecraft.world.entity.MobCategory category
                : net.minecraft.world.entity.MobCategory.values()) {
            for (MobSpawnSettings.SpawnerData spawner : mobSettings.getMobs(category).unwrap()) {
                ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(spawner.type);
                if (key != null) {
                    entities.add(key);
                } else {
                    unbound++;
                }
            }
        }

        return new BiomeFacts(id, biome.getBaseTemperature(), climate.downfall(),
                featureSteps.size(), features, carvers, entities, unbound,
                holder.is(IS_OVERWORLD), holder.is(IS_NETHER), holder.is(IS_END));
    }

    private static Set<ResourceLocation> keySet(Registry<?> registry) {
        return Set.copyOf(registry.keySet());
    }
}

package com.kuronami.isekaiapi.validation;

import com.kuronami.isekaiapi.api.remap.CarvingStep;

import com.kuronami.isekaiapi.mixin.BiomeClimateAccessor;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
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
 *   <li>the {@code features} table holds one list per
 *       {@link GenerationStep.Decoration} step: longer than the step count
 *       is an ERROR (entries past the last step never run), shorter is INFO
 *       (vanilla ships short tables for its code-built nether/end biomes and
 *       tolerates short datapack tables by treating the tail steps as
 *       empty)</li>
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
            Identifier.fromNamespaceAndPath("minecraft", "is_overworld"));
    /** Vanilla tag: biomes that belong in nether-style dimensions. */
    static final TagKey<Biome> IS_NETHER = TagKey.create(Registries.BIOME,
            Identifier.fromNamespaceAndPath("minecraft", "is_nether"));
    /** Vanilla tag: biomes that belong in end-style dimensions. */
    static final TagKey<Biome> IS_END = TagKey.create(Registries.BIOME,
            Identifier.fromNamespaceAndPath("minecraft", "is_end"));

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
     * biome names them (inline keyless references are valid and unlisted);
     * {@code unboundReferences} counts spawner entity types that are not in
     * the entity-type registry at all.
     */
    public record BiomeFacts(Identifier id, float temperature, float downfall,
                             int featureSteps,
                             List<Identifier> placedFeatures,
                             List<Identifier> carvers,
                             List<Identifier> spawnerEntities,
                             int unboundReferences,
                             boolean inOverworldTag, boolean inNetherTag, boolean inEndTag) {

        public BiomeFacts {
            placedFeatures = List.copyOf(placedFeatures);
            carvers = List.copyOf(carvers);
            spawnerEntities = List.copyOf(spawnerEntities);
        }
    }

    /** The registry contents the reference checks compare against. */
    public record RegistryView(Set<Identifier> placedFeatures,
                               Set<Identifier> carvers,
                               Set<Identifier> entityTypes) {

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
        if (facts.featureSteps() > expectedSteps) {
            // Steps past the last Decoration step are never iterated by
            // generation, so extra lists silently drop their features.
            issues.add(new Issue(Severity.ERROR, id + ": features table has " + facts.featureSteps()
                    + " step(s), expected at most " + expectedSteps
                    + " (one per GenerationStep.Decoration)"));
        } else if (facts.featureSteps() < expectedSteps) {
            // Short tables are valid: vanilla's own code-built nether/end
            // biomes carry them, and the tail steps simply stay empty.
            issues.add(new Issue(Severity.INFO, id + ": features table has "
                    + facts.featureSteps() + " step(s), fewer than the " + expectedSteps
                    + " GenerationStep.Decoration steps (missing tail steps stay empty)"));
        }
        if (facts.unboundReferences() > 0) {
            issues.add(new Issue(Severity.ERROR, id + ": " + facts.unboundReferences()
                    + " spawner entit(y/ies) are not in the entity-type registry (unbound type)"));
        }
        for (Identifier feature : facts.placedFeatures()) {
            if (!view.placedFeatures().contains(feature)) {
                issues.add(new Issue(Severity.ERROR, id + ": placed feature " + feature
                        + " is not in the placed-feature registry"));
            }
        }
        for (Identifier carver : facts.carvers()) {
            if (!view.carvers().contains(carver)) {
                issues.add(new Issue(Severity.ERROR, id + ": configured carver " + carver
                        + " is not in the configured-carver registry"));
            }
        }
        for (Identifier entity : facts.spawnerEntities()) {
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
        Registry<Biome> biomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
        RegistryView view = new RegistryView(
                keySet(server.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE)),
                keySet(server.registryAccess().lookupOrThrow(Registries.CARVER)),
                BuiltInRegistries.ENTITY_TYPE.keySet());

        List<Issue> issues = new ArrayList<>();
        int checked = 0;
        for (ResourceKey<Biome> key : biomes.registryKeySet()) {
            Identifier id = key.identifier();
            Holder<Biome> holder = biomes.get(key).orElse(null);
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

    private static BiomeFacts factsOf(Holder<Biome> holder, Identifier id) {
        Biome biome = holder.value();
        var climate = ((BiomeClimateAccessor) (Object) biome).isekai$climateSettings();

        // Keyless (inline) placed-feature / carver holders are valid vanilla
        // data — the biome references the object directly — so they are not
        // reported; only keyed references are checked against the registries.
        List<Identifier> features = new ArrayList<>();
        int unbound = 0;
        var featureSteps = biome.getGenerationSettings().features();
        for (var stepFeatures : featureSteps) {
            for (Holder<PlacedFeature> feature : stepFeatures) {
                feature.unwrapKey().ifPresent(key -> features.add(key.identifier()));
            }
        }

        List<Identifier> carvers = new ArrayList<>();
        for (Holder<WorldCarver> carver : biome.getGenerationSettings().getCarvers()) {
            carver.unwrapKey().ifPresent(key -> carvers.add(key.identifier()));
        }

        MobSpawnSettings mobSettings = mobSettingsOf(biome);
        List<Identifier> entities = new ArrayList<>();
        for (net.minecraft.world.entity.MobCategory category
                : net.minecraft.world.entity.MobCategory.values()) {
            for (var weightedSpawner : mobSettings.getMobsToSpawn(category).unwrap()) {
                var spawner = weightedSpawner.value();
                // ENTITY_TYPE is a DefaultedRegistry: getKey answers the
                // default (pig) for unregistered values instead of null, so
                // registration is proven by the round trip, not the key.
                Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(spawner.type());
                boolean registered = key != null
                        && BuiltInRegistries.ENTITY_TYPE.get(
                                ResourceKey.create(Registries.ENTITY_TYPE, key))
                                .map(h -> h.value() == spawner.type()).orElse(false);
                if (registered) {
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

    /** The biome's spawn settings, held in its {@code NATURAL_MOB_SPAWNS} attribute on 26.3. */
    private static MobSpawnSettings mobSettingsOf(Biome biome) {
        var attribute = net.minecraft.world.attribute.EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var entry = biome.getAttributes().get(attribute);
        return entry == null ? MobSpawnSettings.EMPTY : entry.applyModifier(attribute.defaultValue());
    }

    private static Set<Identifier> keySet(Registry<?> registry) {
        return Set.copyOf(registry.keySet());
    }
}

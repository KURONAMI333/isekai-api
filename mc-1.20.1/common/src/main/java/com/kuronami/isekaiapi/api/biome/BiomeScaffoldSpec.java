package com.kuronami.isekaiapi.api.biome;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * An immutable description of a biome's skeleton: climate, colours, carvers,
 * per-step features, mob spawners and spawn costs — and nothing else. A spec
 * carries no theme: no tree species, no surface blocks, no textures. Those
 * stay with the consumer, who writes the generated JSON (see
 * {@link BiomeScaffolder}) wherever their datapack or datagen tooling expects
 * it.
 *
 * <p>Every collection is defensively copied on construction (and the
 * {@code features} lists are copied per step), so a spec never changes after
 * it is built. Missing decoration steps and missing mob categories are
 * <em>not</em> padded in the stored spec — padding to the full
 * {@link GenerationStep.Decoration} step count and to every
 * {@link MobCategory} happens when the JSON is rendered, because vanilla's
 * biome codec requires exactly one feature list per step.
 *
 * <p>Build one with {@link #builder()}, or start from a minimal template:
 * {@link #overworldLike(float, float, int, int, int, int)} for a biome with
 * explicit climate and colours, {@link #empty(float, float)} for the bare
 * minimum. Both templates leave carvers, features, spawners and spawn costs
 * empty; the builder adds rows step by step.
 * @since 3.1.0
 */
public record BiomeScaffoldSpec(
        boolean hasPrecipitation,
        float temperature,
        Biome.TemperatureModifier temperatureModifier,
        float downfall,
        int skyColor,
        int fogColor,
        int waterColor,
        int waterFogColor,
        OptionalInt grassColorOverride,
        OptionalInt foliageColorOverride,
        Map<GenerationStep.Carving, List<ResourceLocation>> carvers,
        List<List<ResourceLocation>> features,
        Map<MobCategory, List<SpawnEntry>> spawners,
        Map<ResourceLocation, SpawnCost> spawnCosts) {

    public BiomeScaffoldSpec {
        // Everything vanilla's biome codec accepts must hold here: finite
        // climate numbers, 24-bit colours, and at most one feature list per
        // decoration step. Violations would otherwise surface only when the
        // rendered JSON fails to load in game.
        if (!Float.isFinite(temperature)) {
            throw new IllegalArgumentException("temperature must be finite, got " + temperature);
        }
        if (!Float.isFinite(downfall)) {
            throw new IllegalArgumentException("downfall must be finite, got " + downfall);
        }
        checkColor("skyColor", skyColor);
        checkColor("fogColor", fogColor);
        checkColor("waterColor", waterColor);
        checkColor("waterFogColor", waterFogColor);
        if (grassColorOverride != null && grassColorOverride.isPresent()) {
            checkColor("grassColorOverride", grassColorOverride.getAsInt());
        }
        if (foliageColorOverride != null && foliageColorOverride.isPresent()) {
            checkColor("foliageColorOverride", foliageColorOverride.getAsInt());
        }
        if (features != null && features.size() > GenerationStep.Decoration.values().length) {
            throw new IllegalArgumentException("features has " + features.size()
                    + " step list(s); vanilla accepts at most "
                    + GenerationStep.Decoration.values().length
                    + " (one per GenerationStep.Decoration) — extra lists would be dropped");
        }
        temperatureModifier = temperatureModifier == null
                ? Biome.TemperatureModifier.NONE : temperatureModifier;
        grassColorOverride = grassColorOverride == null ? OptionalInt.empty() : grassColorOverride;
        foliageColorOverride = foliageColorOverride == null ? OptionalInt.empty() : foliageColorOverride;

        Map<GenerationStep.Carving, List<ResourceLocation>> carverCopy =
                new EnumMap<>(GenerationStep.Carving.class);
        if (carvers != null) {
            carvers.forEach((step, ids) -> carverCopy.put(
                    Objects.requireNonNull(step, "carver step"),
                    List.copyOf(ids)));
        }
        carvers = java.util.Collections.unmodifiableMap(carverCopy);

        List<List<ResourceLocation>> featureCopy = new ArrayList<>();
        if (features != null) {
            for (List<ResourceLocation> stepFeatures : features) {
                featureCopy.add(List.copyOf(stepFeatures));
            }
        }
        features = List.copyOf(featureCopy);

        Map<MobCategory, List<SpawnEntry>> spawnerCopy = new EnumMap<>(MobCategory.class);
        if (spawners != null) {
            spawners.forEach((category, entries) -> spawnerCopy.put(
                    Objects.requireNonNull(category, "mob category"),
                    List.copyOf(entries)));
        }
        spawners = java.util.Collections.unmodifiableMap(spawnerCopy);

        Map<ResourceLocation, SpawnCost> costCopy = new LinkedHashMap<>();
        if (spawnCosts != null) {
            spawnCosts.forEach((type, cost) -> costCopy.put(
                    Objects.requireNonNull(type, "spawn cost entity type"),
                    Objects.requireNonNull(cost, "spawn cost")));
        }
        spawnCosts = java.util.Collections.unmodifiableMap(costCopy);
    }

    /**
     * A minimal overworld-style skeleton: precipitation on, no temperature
     * modifier, no colour overrides, and empty carvers, features, spawners
     * and spawn costs. The caller supplies the climate numbers and the four
     * colours (24-bit RGB packed as one int each); fill the rest through
     * {@link #builder()} or by re-building from this spec's components.
     *
     * @param temperature biome base temperature (vanilla plains is {@code 0.8})
     * @param downfall rain/snow amount in {@code [0, 1]} (vanilla plains is {@code 0.4})
     * @param skyColor sky colour as a packed 24-bit RGB int
     * @param fogColor fog colour as a packed 24-bit RGB int
     * @param waterColor water colour as a packed 24-bit RGB int
     * @param waterFogColor underwater fog colour as a packed 24-bit RGB int
     * @return a spec ready to render (or extend) — never {@code null}
     * @since 3.1.0
     */
    public static BiomeScaffoldSpec overworldLike(float temperature, float downfall,
                                                  int skyColor, int fogColor,
                                                  int waterColor, int waterFogColor) {
        return new BiomeScaffoldSpec(true, temperature, Biome.TemperatureModifier.NONE, downfall,
                skyColor, fogColor, waterColor, waterFogColor,
                OptionalInt.empty(), OptionalInt.empty(),
                Map.of(), List.of(), Map.of(), Map.of());
    }

    /**
     * The bare minimum skeleton for the given climate: precipitation on, no
     * temperature modifier, every colour {@code 0} (a valid, if black, biome
     * — vanilla's nether sky is also {@code 0}), no overrides, and empty
     * carvers, features, spawners and spawn costs. Exists so a consumer can
     * start from numbers only and add colours and content explicitly.
     *
     * @param temperature biome base temperature
     * @param downfall rain/snow amount, conventionally in {@code [0, 1]}
     * @return a spec ready to render (or extend) — never {@code null}
     * @since 3.1.0
     */
    public static BiomeScaffoldSpec empty(float temperature, float downfall) {
        return overworldLike(temperature, downfall, 0, 0, 0, 0);
    }

    /** A builder seeded with the {@link #empty(float, float)} defaults at temperature {@code 0.8} and downfall {@code 0.4}. @return a new builder; never {@code null} @since 3.1.0 */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * One mob-spawn row of a biome's {@code spawners} table: an entity type
     * id, its selection weight, and the pack-size range. Mirrors the fields
     * vanilla's biome JSON carries per spawner entry.
     * @since 3.1.0
     */
    /** Require a packed 24-bit RGB colour (the range biome JSON carries). */
    private static void checkColor(String name, int rgb) {
        if (rgb < 0 || rgb > 0xFFFFFF) {
            throw new IllegalArgumentException(name + " must be a 24-bit RGB value in "
                    + "[0, 16777215], got " + rgb);
        }
    }

    public record SpawnEntry(ResourceLocation type, int weight, int minCount, int maxCount) {

        public SpawnEntry {
            Objects.requireNonNull(type, "type");
            // Mirrors vanilla's spawner codec (positive pack counts,
            // non-negative weight): a row vanilla would reject must not be
            // renderable into JSON here.
            if (weight < 0) {
                throw new IllegalArgumentException("weight must be >= 0, got " + weight);
            }
            if (minCount < 1) {
                throw new IllegalArgumentException("minCount must be >= 1, got " + minCount);
            }
            if (minCount > maxCount) {
                throw new IllegalArgumentException(
                        "minCount (" + minCount + ") must be smaller or equal to maxCount (" + maxCount + ")");
            }
        }
    }

    /**
     * The spawn cost of one entity type in a biome: the energy budget a
     * spawn attempt charges, and the charge subtracted per spawned mob.
     * Mirrors vanilla's {@code spawn_costs} values.
     * @since 3.1.0
     */
    public record SpawnCost(double energyBudget, double charge) {
    }

    /**
     * Fluent builder for {@link BiomeScaffoldSpec}. Every setter returns
     * {@code this}; {@link #build()} freezes the accumulated state into an
     * immutable spec. Unset colours default to {@code 0}, unset climate to
     * precipitation on, temperature {@code 0.8}, downfall {@code 0.4} and no
     * temperature modifier — the same neutral starting point as
     * {@link #empty(float, float)} with plains-like climate numbers.
     * @since 3.1.0
     */
    public static final class Builder {

        private boolean hasPrecipitation = true;
        private float temperature = 0.8F;
        private Biome.TemperatureModifier temperatureModifier = Biome.TemperatureModifier.NONE;
        private float downfall = 0.4F;
        private int skyColor;
        private int fogColor;
        private int waterColor;
        private int waterFogColor;
        private OptionalInt grassColorOverride = OptionalInt.empty();
        private OptionalInt foliageColorOverride = OptionalInt.empty();
        private final Map<GenerationStep.Carving, List<ResourceLocation>> carvers =
                new EnumMap<>(GenerationStep.Carving.class);
        private final List<List<ResourceLocation>> features = new ArrayList<>();
        private final Map<MobCategory, List<SpawnEntry>> spawners = new EnumMap<>(MobCategory.class);
        private final Map<ResourceLocation, SpawnCost> spawnCosts = new LinkedHashMap<>();

        private Builder() {
        }

        /**
         * Whether this biome shows precipitation (rain/snow) effects.
         * @param value {@code true} for precipitation, {@code false} for dry biomes
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder hasPrecipitation(boolean value) {
            this.hasPrecipitation = value;
            return this;
        }

        /**
         * The biome's base temperature.
         * @param value base temperature (vanilla plains is {@code 0.8})
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder temperature(float value) {
            this.temperature = value;
            return this;
        }

        /**
         * How the biome's temperature is modified by position (for example
         * frozen biomes getting colder with depth).
         * @param modifier the modifier; {@code null} means
         *                 {@link Biome.TemperatureModifier#NONE}
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder temperatureModifier(Biome.TemperatureModifier modifier) {
            this.temperatureModifier = modifier;
            return this;
        }

        /**
         * The biome's downfall (rain/snow amount), conventionally in {@code [0, 1]}.
         * @param value the downfall amount
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder downfall(float value) {
            this.downfall = value;
            return this;
        }

        /**
         * The sky colour as a packed 24-bit RGB int.
         * @param rgb the colour
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder skyColor(int rgb) {
            this.skyColor = rgb;
            return this;
        }

        /**
         * The fog colour as a packed 24-bit RGB int.
         * @param rgb the colour
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder fogColor(int rgb) {
            this.fogColor = rgb;
            return this;
        }

        /**
         * The water colour as a packed 24-bit RGB int.
         * @param rgb the colour
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder waterColor(int rgb) {
            this.waterColor = rgb;
            return this;
        }

        /**
         * The underwater fog colour as a packed 24-bit RGB int.
         * @param rgb the colour
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder waterFogColor(int rgb) {
            this.waterFogColor = rgb;
            return this;
        }

        /**
         * Override the grass colour with a fixed packed 24-bit RGB int
         * instead of the temperature/downfall tint table.
         * @param rgb the colour
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder grassColorOverride(int rgb) {
            this.grassColorOverride = OptionalInt.of(rgb);
            return this;
        }

        /**
         * Override the foliage colour with a fixed packed 24-bit RGB int
         * instead of the temperature/downfall tint table.
         * @param rgb the colour
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder foliageColorOverride(int rgb) {
            this.foliageColorOverride = OptionalInt.of(rgb);
            return this;
        }

        /**
         * Append one configured-carver id to a carving step's list.
         * @param step the carving step ({@code air} or {@code liquid})
         * @param carver the configured carver id to append
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder carver(GenerationStep.Carving step, ResourceLocation carver) {
            carvers.computeIfAbsent(Objects.requireNonNull(step, "step"), ignored -> new ArrayList<>())
                    .add(Objects.requireNonNull(carver, "carver"));
            return this;
        }

        /**
         * Replace a carving step's configured-carver list.
         * @param step the carving step ({@code air} or {@code liquid})
         * @param carverIds the ids for that step, in placement order
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder carvers(GenerationStep.Carving step, List<ResourceLocation> carverIds) {
            carvers.put(Objects.requireNonNull(step, "step"), new ArrayList<>(carverIds));
            return this;
        }

        /**
         * Append placed-feature ids to one decoration step. Steps are grown
         * on demand: appending to step 9 while steps 0–8 were never touched
         * leaves those earlier steps empty, matching vanilla's positional
         * feature table.
         * @param step the decoration step to append to
         * @param featureIds the placed-feature ids to append, in placement order
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder feature(GenerationStep.Decoration step, ResourceLocation... featureIds) {
            Objects.requireNonNull(step, "step");
            while (features.size() <= step.ordinal()) {
                features.add(new ArrayList<>());
            }
            features.get(step.ordinal()).addAll(List.of(featureIds));
            return this;
        }

        /**
         * Append one mob-spawn row to a mob category.
         * @param category the mob category this row belongs to
         * @param entry the spawn row to append
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder spawner(MobCategory category, SpawnEntry entry) {
            spawners.computeIfAbsent(Objects.requireNonNull(category, "category"),
                            ignored -> new ArrayList<>())
                    .add(Objects.requireNonNull(entry, "entry"));
            return this;
        }

        /**
         * Set one entity type's spawn cost.
         * @param entityType the entity type id the cost applies to
         * @param energyBudget the energy budget charged per spawn attempt
         * @param charge the charge subtracted per spawned mob
         * @return {@code this}
         * @since 3.1.0
         */
        public Builder spawnCost(ResourceLocation entityType, double energyBudget, double charge) {
            spawnCosts.put(Objects.requireNonNull(entityType, "entityType"),
                    new SpawnCost(energyBudget, charge));
            return this;
        }

        /**
         * Freeze the accumulated state into an immutable spec.
         * @return the built spec; never {@code null}
         * @since 3.1.0
         */
        public BiomeScaffoldSpec build() {
            return new BiomeScaffoldSpec(hasPrecipitation, temperature, temperatureModifier, downfall,
                    skyColor, fogColor, waterColor, waterFogColor,
                    grassColorOverride, foliageColorOverride,
                    carvers, features, spawners, spawnCosts);
        }
    }
}

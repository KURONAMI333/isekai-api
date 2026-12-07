package com.kuronami.isekaiapi.api.biome;

import com.kuronami.isekaiapi.api.remap.CarvingStep;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.levelgen.GenerationStep;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Renders a {@link BiomeScaffoldSpec} into the standard vanilla 1.21.1 biome
 * JSON document: one flat object with {@code has_precipitation},
 * {@code temperature}, {@code temperature_modifier} and {@code downfall} at
 * the top level, an {@code effects} object (fog, water, water-fog and sky
 * colours, plus the optional grass/foliage overrides), a {@code carvers}
 * object keyed by carving step, a {@code features} array with exactly one
 * list per {@link GenerationStep.Decoration} step, and the spawn table in
 * the {@code minecraft:gameplay/natural_mob_spawns} attribute with every
 * {@link MobCategory} key present.
 *
 * <p>The output is deliberately neutral: it is the skeleton a consumer's
 * datapack or datagen tool writes to
 * {@code data/<ns>/worldgen/biome/<name>.json} and then fills with their own
 * features, carvers and spawns. Nothing here picks a theme, a tree species
 * or a texture.
 *
 * <p>Padding rules keep the document loadable by vanilla's biome codec:
 * missing decoration steps render as empty arrays (the array always has the
 * current step count, 11 in 1.21.1, including
 * {@code TOP_LAYER_MODIFICATION}), and every mob category renders — empty
 * where the spec carries no rows for it. Carver steps with no rows are
 * omitted, as vanilla's own biome files do; an all-empty carver table
 * renders as {@code {}}.
 * @since 3.2.0
 */
public final class BiomeScaffolder {

    private BiomeScaffolder() {
    }

    /**
     * Render {@code spec} as a vanilla 1.21.1 biome JSON document.
     *
     * @param spec the skeleton to render
     * @return the biome JSON object, ready to write to
     *         {@code data/<ns>/worldgen/biome/<name>.json}; never {@code null}
     * @since 3.2.0
     */
    public static JsonObject toJson(BiomeScaffoldSpec spec) {
        Objects.requireNonNull(spec, "spec");

        JsonObject root = new JsonObject();
        root.addProperty("has_precipitation", spec.hasPrecipitation());
        root.addProperty("temperature", spec.temperature());
        root.addProperty("temperature_modifier", spec.temperatureModifier().getSerializedName());
        root.addProperty("downfall", spec.downfall());

        JsonObject effects = new JsonObject();
        effects.addProperty("water_color", hex(spec.waterColor()));
        spec.foliageColorOverride().ifPresent(rgb -> effects.addProperty("foliage_color", hex(rgb)));
        spec.grassColorOverride().ifPresent(rgb -> effects.addProperty("grass_color", hex(rgb)));
        root.add("effects", effects);

        JsonObject attributes = new JsonObject();
        attributes.addProperty("minecraft:visual/sky_color", hex(spec.skyColor()));
        attributes.addProperty("minecraft:visual/fog_color", hex(spec.fogColor()));
        attributes.addProperty("minecraft:visual/water_fog_color", hex(spec.waterFogColor()));
        root.add("attributes", attributes);

        JsonArray carvers = new JsonArray();
        for (CarvingStep step : CarvingStep.values()) {
            spec.carvers().getOrDefault(step, List.of()).forEach(id -> carvers.add(id.toString()));
        }
        root.add("carvers", carvers);

        JsonArray features = new JsonArray();
        List<List<Identifier>> specFeatures = spec.features();
        for (int step = 0; step < GenerationStep.Decoration.values().length; step++) {
            JsonArray array = new JsonArray();
            if (step < specFeatures.size()) {
                specFeatures.get(step).forEach(id -> array.add(id.toString()));
            }
            features.add(array);
        }
        root.add("features", features);

        JsonObject spawners = new JsonObject();
        for (MobCategory category : MobCategory.values()) {
            JsonArray array = new JsonArray();
            for (BiomeScaffoldSpec.SpawnEntry entry
                    : spec.spawners().getOrDefault(category, List.of())) {
                JsonObject row = new JsonObject();
                row.addProperty("type", entry.type().toString());
                row.addProperty("weight", entry.weight());
                if (entry.minCount() == entry.maxCount()) {
                    row.addProperty("count", entry.minCount());
                } else {
                    JsonObject count = new JsonObject();
                    count.addProperty("type", "minecraft:uniform");
                    count.addProperty("min_inclusive", entry.minCount());
                    count.addProperty("max_inclusive", entry.maxCount());
                    row.add("count", count);
                }
                array.add(row);
            }
            spawners.add(category.getSerializedName(), array);
        }

        JsonObject spawnCosts = new JsonObject();
        for (Map.Entry<Identifier, BiomeScaffoldSpec.SpawnCost> entry
                : spec.spawnCosts().entrySet()) {
            JsonObject cost = new JsonObject();
            cost.addProperty("energy_budget", entry.getValue().energyBudget());
            cost.addProperty("charge", entry.getValue().charge());
            spawnCosts.add(entry.getKey().toString(), cost);
        }

        // 26.3 holds the spawn table in the natural_mob_spawns environment attribute:
        // an overlay entry whose argument carries spawns_by_category + spawn_costs,
        // the same shape vanilla's own biome files use.
        JsonObject spawnArgument = new JsonObject();
        spawnArgument.add("spawns_by_category", spawners);
        spawnArgument.add("spawn_costs", spawnCosts);
        JsonObject spawnEntry = new JsonObject();
        spawnEntry.add("argument", spawnArgument);
        spawnEntry.addProperty("modifier", "overlay");
        attributes.add("minecraft:gameplay/natural_mob_spawns", spawnEntry);

        return root;
    }

    private static String hex(int rgb) {
        return String.format("#%06x", rgb & 0xFFFFFF);
    }
}

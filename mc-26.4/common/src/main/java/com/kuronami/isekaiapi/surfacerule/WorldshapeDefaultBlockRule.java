package com.kuronami.isekaiapi.surfacerule;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.Isekai;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;

import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.ApiStatus;

/**
 * Datapack-driven default-block override: a {@link MaterialRule} that, for
 * every column block currently equal to the world's default block (stone), returns the
 * {@code BlockOverrides.defaultBlock} entry for the current biome. Effectively re-skins
 * the bulk of the column with a chosen block per biome.
 *
 * <p>Place this after the surface band but <strong>before</strong> the tree's final
 * unconditional block fill. On 26.4 both the vanilla overworld tree (ending in
 * {@code minecraft:stone}) and the nether tree (ending in netherrack) always return a
 * block, so a rule sequenced after them never runs. For the overworld, pair it with
 * {@code vanilla_overworld_surface(include_default_stone=false)} and close the sequence
 * with your own stone rule:
 *
 * <pre>{@code
 * "material_rule": {
 *   "type": "minecraft:sequence",
 *   "sequence": [
 *     { "type": "isekai_api:worldshape_surface_top", "dimension": "minecraft:overworld" },
 *     { "type": "isekai_api:vanilla_overworld_surface", "include_default_stone": false },
 *     { "type": "isekai_api:worldshape_default_block", "dimension": "minecraft:overworld" },
 *     { "type": "minecraft:block", "result_state": "minecraft:stone" }
 *   ]
 * }
 * }</pre>
 *
 * <p>An {@code isekai_api:add_surface_rule} with {@code placement: append} performs that
 * insertion itself when the base rule ends in a plain block rule (and warns when it cannot).
 *
 * <p>Use case: "in my moon dimension every stone block is moon regolith"; "in this island,
 * the stone underneath is sandstone".
 */
@ApiStatus.Internal
public record WorldshapeDefaultBlockRule(ResourceKey<Level> dimension) implements MaterialRule {

    public static final MapCodec<WorldshapeDefaultBlockRule> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension")
                    .forGetter(WorldshapeDefaultBlockRule::dimension)
    ).apply(i, WorldshapeDefaultBlockRule::new));

    @Override
    public MapCodec<? extends MaterialRule> codec() {
        return CODEC;
    }

    @Override
    public RuleEvaluator compile(MaterialRuleContext context) {
        // Per-block layer resolution: layered dims have different defaultBlock per Y band, so
        // the lookup must happen at tryApply time. See WorldshapeSurfaceTopRule for the same
        // pattern + rationale.
        if (Isekai.remap().getActiveDescriptor(dimension).isEmpty()
                && Isekai.remap().getActiveLayers(dimension).isEmpty()) {
            warnMissingOnce(dimension);
            return NULL_RULE;
        }
        return (blockX, blockY, blockZ) -> {
            var biome = context.getBiome();
            var key = biome.unwrapKey().orElse(null);
            if (key == null) return null;
            var worldshape = Isekai.remap()
                    .getDescriptorAt(dimension, blockX, blockY, blockZ).orElse(null);
            if (worldshape == null) return null;
            return worldshape.blockOverrides().defaultBlock().get(key);
        };
    }

    private static final RuleEvaluator NULL_RULE = (x, y, z) -> null;

    private static final java.util.Set<ResourceKey<Level>> WARNED =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Forget the warn-once state so the next world reports its own missing descriptor. */
    public static void clearWarnings() {
        WARNED.clear();
    }

    /** Warn once per dimension when wired but no worldshape is registered (see surface_top twin). */
    private static void warnMissingOnce(ResourceKey<Level> dim) {
        if (WARNED.add(dim)) {
            IsekaiApi.LOGGER.warn(
                    "[Isekai] worldshape_default_block: no worldshape registered for {} — " +
                    "default_block override inactive. Check data/<ns>/isekai/worldshape/*.json " +
                    "declares this dimension.", dim.identifier());
        }
    }
}

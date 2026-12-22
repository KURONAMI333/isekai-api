package com.kuronami.isekaiapi.surfacerule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;

import org.jetbrains.annotations.ApiStatus;

/**
 * A {@link MaterialRule} — {@code isekai_api:vanilla_overworld_surface} —
 * that emits the full vanilla overworld surface (grass/dirt/sand/badlands-bands/snow-caps/…)
 * reconstructed by {@link VanillaOverworldSurface}.
 *
 * <p>Purpose: a consumer replacing or defining a noise_settings no longer copies the expanded
 * overworld {@code material_rule} JSON. They write one line:
 *
 * <pre>{@code "material_rule": { "type": "isekai_api:vanilla_overworld_surface" } }</pre>
 *
 * <p>The rule ends with an unconditional {@code minecraft:stone} fill, exactly like vanilla's
 * own overworld material rule on 26.4. Anything sequenced <em>after</em> it is therefore
 * unreachable. To layer per-biome overrides from an active worldshape, set
 * {@code include_default_stone} to {@code false}, put the override rule next, and close the
 * sequence with your own stone fill:
 *
 * <pre>{@code
 * "material_rule": { "type": "minecraft:sequence", "sequence": [
 *   { "type": "isekai_api:worldshape_surface_top",  "dimension": "<dim>" },
 *   { "type": "isekai_api:vanilla_overworld_surface", "include_default_stone": false },
 *   { "type": "isekai_api:worldshape_default_block", "dimension": "<dim>" },
 *   { "type": "minecraft:block", "result_state": "minecraft:stone" }
 * ]}
 * }</pre>
 *
 * <p>The rule is stateless (the tree is immutable and shared) and reads nothing from the
 * registry, so it is safe even inside a replaced {@code minecraft:overworld} — it can never
 * recurse into the very rule it is standing in for.
 */
@ApiStatus.Internal
public record VanillaOverworldSurfaceRule(boolean includeDefaultStone) implements MaterialRule {

    /** The default form: vanilla tree including the trailing stone fill. */
    public static final VanillaOverworldSurfaceRule INSTANCE = new VanillaOverworldSurfaceRule(true);

    public static final MapCodec<VanillaOverworldSurfaceRule> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.BOOL.optionalFieldOf("include_default_stone", true)
                    .forGetter(VanillaOverworldSurfaceRule::includeDefaultStone)
    ).apply(i, VanillaOverworldSurfaceRule::new));

    @Override
    public MapCodec<? extends MaterialRule> codec() {
        return CODEC;
    }

    @Override
    public RuleEvaluator compile(MaterialRuleContext context) {
        return VanillaOverworldSurface.tree(includeDefaultStone).compile(context);
    }

    @Override
    public String toString() {
        return includeDefaultStone
                ? "isekai_api:vanilla_overworld_surface"
                : "isekai_api:vanilla_overworld_surface[include_default_stone=false]";
    }
}

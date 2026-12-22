package com.kuronami.isekaiapi.surfacerule;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;

import org.jetbrains.annotations.ApiStatus;

/**
 * A zero-field {@link MaterialRule} — {@code isekai_api:vanilla_nether_surface} —
 * that emits the full vanilla nether surface reconstructed by {@link VanillaNetherSurface}.
 *
 * <p>Use it from a nether {@code noise_settings}:
 *
 * <pre>{@code "material_rule": { "type": "isekai_api:vanilla_nether_surface" } }</pre>
 *
 * <p>Or layer per-biome surface overrides from an active worldshape:
 *
 * <pre>{@code
 * "material_rule": { "type": "minecraft:sequence", "sequence": [
 *   { "type": "isekai_api:worldshape_surface_top",  "dimension": "minecraft:the_nether" },
 *   { "type": "isekai_api:vanilla_nether_surface" }
 * ]}
 * }</pre>
 *
 * <p>This tree ends with an unconditional netherrack fill, like vanilla. A
 * {@code worldshape_default_block} sequenced after it never runs; there is no
 * "without the final fill" variant for the nether yet.
 *
 * <p>The rule is a singleton (the tree is immutable and shared) and reads nothing from the
 * registry, so it is safe even inside a replaced {@code minecraft:nether}.
 * @since 3.0.0
 */
@ApiStatus.Internal
public enum VanillaNetherSurfaceRule implements MaterialRule {
    INSTANCE;

    public static final MapCodec<VanillaNetherSurfaceRule> CODEC = MapCodec.unit(INSTANCE);

    @Override
    public MapCodec<? extends MaterialRule> codec() {
        return CODEC;
    }

    @Override
    public RuleEvaluator compile(MaterialRuleContext context) {
        return VanillaNetherSurface.tree().compile(context);
    }

    @Override
    public String toString() {
        return "isekai_api:vanilla_nether_surface";
    }
}

package com.kuronami.isekaiapi.surfacerule;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;

import java.util.function.Supplier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Isekai's {@link MaterialRule} types for {@code BuiltInRegistries.MATERIAL_RULE}.
 * Datapack consumers reference them via {@code "type": "isekai_api:<name>"} inside their
 * dimension's noise_settings {@code material_rule}. The loader entry point registers
 * each supplier here into the vanilla registry.
 *
 * <p>Currently registered:
 * <ul>
 *   <li>{@code isekai_api:worldshape_surface_top} — biome-keyed top-block override read
 *       from the active worldshape's {@code block_overrides.surface_top}.</li>
 *   <li>{@code isekai_api:worldshape_default_block} — biome-keyed default-fill override.</li>
 *   <li>{@code isekai_api:strata} — ordered (block, thickness) bands measured downward from
 *       the floor surface. Collapses N-layer nested {@code stone_depth} sequences into one
 *       flat list.</li>
 *   <li>{@code isekai_api:vanilla_overworld_surface} — the full vanilla overworld surface tree,
 *       so a consumer's noise_settings can reference it in one line instead of copying the
 *       expanded {@code material_rule} JSON.</li>
 *   <li>{@code isekai_api:vanilla_nether_surface} — the same for the nether (bedrock
 *       floor/roof, netherrack, lava sea, nether biomes' surface blocks).</li>
 * </ul>
 */
@ApiStatus.Internal
public final class IsekaiSurfaceRules {

    public static final Supplier<MapCodec<? extends MaterialRule>> WORLDSHAPE_SURFACE_TOP =
            () -> WorldshapeSurfaceTopRule.CODEC;

    public static final Supplier<MapCodec<? extends MaterialRule>> WORLDSHAPE_DEFAULT_BLOCK =
            () -> WorldshapeDefaultBlockRule.CODEC;

    public static final Supplier<MapCodec<? extends MaterialRule>> STRATA =
            () -> StrataRule.CODEC;

    public static final Supplier<MapCodec<? extends MaterialRule>> VANILLA_OVERWORLD_SURFACE =
            () -> VanillaOverworldSurfaceRule.CODEC;

    public static final Supplier<MapCodec<? extends MaterialRule>> VANILLA_NETHER_SURFACE =
            () -> VanillaNetherSurfaceRule.CODEC;

    private IsekaiSurfaceRules() {}
}

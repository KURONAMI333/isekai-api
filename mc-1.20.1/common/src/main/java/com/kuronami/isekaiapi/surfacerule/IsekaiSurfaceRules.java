package com.kuronami.isekaiapi.surfacerule;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import net.minecraft.world.level.levelgen.SurfaceRules;

import java.util.function.Supplier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Isekai's {@link SurfaceRules.RuleSource} types for {@code BuiltInRegistries.MATERIAL_RULE}.
 * Datapack consumers reference them via {@code "type": "isekai_api:<name>"} inside their
 * dimension's noise_settings {@code surface_rule}. The loader entry point registers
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
 *       expanded ~30&nbsp;KB {@code surface_rule} JSON.</li>
 *   <li>{@code isekai_api:vanilla_nether_surface} — the same for the nether (bedrock
 *       floor/roof, netherrack, lava sea, nether biomes' surface blocks).</li>
 * </ul>
 */
@ApiStatus.Internal
public final class IsekaiSurfaceRules {

    public static final Supplier<Codec<? extends SurfaceRules.RuleSource>> WORLDSHAPE_SURFACE_TOP =
            () -> WorldshapeSurfaceTopRule.KEY_CODEC.codec();

    public static final Supplier<Codec<? extends SurfaceRules.RuleSource>> WORLDSHAPE_DEFAULT_BLOCK =
            () -> WorldshapeDefaultBlockRule.KEY_CODEC.codec();

    public static final Supplier<Codec<? extends SurfaceRules.RuleSource>> STRATA =
            () -> StrataRule.KEY_CODEC.codec();

    public static final Supplier<Codec<? extends SurfaceRules.RuleSource>> VANILLA_OVERWORLD_SURFACE =
            () -> VanillaOverworldSurfaceRule.KEY_CODEC.codec();

    public static final Supplier<Codec<? extends SurfaceRules.RuleSource>> VANILLA_NETHER_SURFACE =
            () -> VanillaNetherSurfaceRule.KEY_CODEC.codec();

    private IsekaiSurfaceRules() {}
}

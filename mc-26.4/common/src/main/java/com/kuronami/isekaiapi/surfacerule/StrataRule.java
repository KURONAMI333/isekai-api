package com.kuronami.isekaiapi.surfacerule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;

/**
 * Neutral surface-rule primitive: an ordered stack of (block, thickness) bands measured
 * downward from the floor surface. Replaces the deeply-nested {@code minecraft:sequence} of
 * {@code stone_depth} checks that an N-layer surface (e.g. sand → sandstone → stone) would
 * otherwise require, with a single flat list.
 *
 * <p>Behaviour. The bands are stacked in declaration order from the surface downward; the
 * first band covers depths {@code 0..t1-1}, the second covers {@code t1..t1+t2-1}, etc. The
 * rule emits {@code null} below the last band so the surrounding sequence (vanilla bulk fill
 * etc.) takes over.
 *
 * <p>Implementation. At compile()-time the rule BUILDS a vanilla {@link MaterialRules} tree from
 * its bands ({@code ifTrue(stoneDepthCheck(cumulativeDepth, false, FLOOR), state(block))}
 * inside a {@code sequence}) and delegates — so it inherits vanilla's correct stone-depth
 * handling exactly and adds no access-transformer entries. Neutral: the band blocks are plain
 * {@link BlockState} entries, no species/biome baked in.
 *
 * <p>JSON: {@code {"type":"isekai_api:strata", "bands":[{"block":{"Name":"minecraft:stone"},
 * "thickness":3}, ...]}}. {@code block} is a {@link BlockState}, so it takes the object form
 * with {@code Name} (and {@code Properties} where the block has any) — a bare block id string
 * is dropped by the codec and surfaces as {@code "strata: bands must be non-empty"}.
 */
@ApiStatus.Internal
public record StrataRule(List<Band> bands, MaterialRule inner) implements MaterialRule {

    public record Band(BlockState block, int thickness) {
        public static final Codec<Band> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("block").forGetter(Band::block),
                Codec.intRange(1, 64).fieldOf("thickness").forGetter(Band::thickness)
        ).apply(i, Band::new));
    }

    public static final MapCodec<StrataRule> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Band.CODEC.listOf().fieldOf("bands").forGetter(StrataRule::bands)
    ).apply(i, StrataRule::fromConfig));

    public static StrataRule fromConfig(List<Band> bands) {
        if (bands.isEmpty()) {
            throw new IllegalArgumentException("strata: bands must be non-empty");
        }
        List<MaterialRule> steps = new ArrayList<>(bands.size());
        int cumulative = 0;
        for (Band b : bands) {
            cumulative += b.thickness;
            // stoneDepthCheck(N, false, FLOOR) matches all depths 0..N below the floor; sequence
            // first-match-wins picks the earliest band whose cumulative ceiling covers this depth.
            steps.add(MaterialRules.ifTrue(
                    MaterialRules.stoneDepthCheck(cumulative - 1, false, CaveSurface.FLOOR),
                    MaterialRules.state(b.block)));
        }
        MaterialRule built = MaterialRules.sequence(steps.toArray(new MaterialRule[0]));
        return new StrataRule(List.copyOf(bands), built);
    }

    @Override
    public MapCodec<? extends MaterialRule> codec() {
        return CODEC;
    }

    @Override
    public RuleEvaluator compile(MaterialRuleContext context) {
        return inner.compile(context);
    }
}

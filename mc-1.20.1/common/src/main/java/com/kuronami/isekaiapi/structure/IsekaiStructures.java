package com.kuronami.isekaiapi.structure;

import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import java.util.function.Supplier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Isekai's {@link StructureType} and {@link StructurePieceType} entries for the
 * vanilla runtime registries. The actual {@code Structure} and {@code StructureSet} instances
 * are datapack JSON (a frozen registry); only the dispatch codecs / piece deserialisers
 * live in code. The loader entry point registers the singleton instances behind
 * these suppliers.
 *
 * <p>Registered types:
 * <ul>
 *   <li>{@code isekai_api:assembled} — a {@link StructureType} backed by
 *       {@link AssembledStructure}. Lets a datapack declare a locatable composite
 *       landmark whose content is a list of {@code ConfiguredFeature}s placed at the
 *       structure origin. The neutral on-ramp for {@code /locate}-able landmarks
 *       without writing Java.</li>
 *   <li>{@code isekai_api:assembled_piece} — the {@link StructurePieceType} backing
 *       {@link AssembledPiece}.</li>
 *   <li>{@code isekai_api:leaf_distances} — a {@link StructureProcessorType} backed by
 *       {@link LeafDistanceProcessor}. A datapack lists it in a processor list and points a
 *       jigsaw pool element's {@code processors} at that list, which recomputes leaf decay
 *       distances for the pasted template.</li>
 * </ul>
 */
@ApiStatus.Internal
public final class IsekaiStructures {

    private static final StructureType<AssembledStructure> ASSEMBLED_TYPE =
            () -> AssembledStructure.CODEC.codec();
    private static final StructureType<GroundedTemplateStructure> GROUNDED_TEMPLATE_TYPE =
            () -> GroundedTemplateStructure.CODEC.codec();
    private static final StructureProcessorType<LeafDistanceProcessor> LEAF_DISTANCES_TYPE =
            () -> LeafDistanceProcessor.CODEC.codec();

    public static final Supplier<StructureType<AssembledStructure>> ASSEMBLED =
            () -> ASSEMBLED_TYPE;

    public static final Supplier<StructurePieceType> ASSEMBLED_PIECE =
            AssembledPiece::pieceType;

    public static final Supplier<StructureType<GroundedTemplateStructure>> GROUNDED_TEMPLATE =
            () -> GROUNDED_TEMPLATE_TYPE;

    public static final Supplier<StructurePieceType> GROUNDED_TEMPLATE_PIECE =
            GroundedTemplatePiece::pieceType;

    /** {@code isekai_api:leaf_distances} — recomputes leaf decay data for a placed template. */
    public static final Supplier<StructureProcessorType<LeafDistanceProcessor>> LEAF_DISTANCES =
            () -> LEAF_DISTANCES_TYPE;

    private IsekaiStructures() {}
}

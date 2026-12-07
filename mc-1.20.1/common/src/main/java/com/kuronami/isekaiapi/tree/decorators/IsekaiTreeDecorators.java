package com.kuronami.isekaiapi.tree.decorators;

import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;

import java.util.function.Supplier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Isekai's tree decorators for the vanilla {@code TREE_DECORATOR_TYPE} registry, so a
 * datapack references them from a {@code minecraft:tree} configured feature's {@code decorators}
 * array as {@code "type": "isekai_api:<name>"}. The loader entry point registers the
 * singleton instances behind these suppliers.
 *
 * <p>Decorators are the second half of tree shape: the placers in
 * {@code com.kuronami.isekaiapi.tree} decide where logs and leaves go, and these add what grows on
 * them. Every field is a {@code BlockStateProvider} slot, so the primitives carry no baked species,
 * biome or theme.
 *
 * <p>Currently registered:
 * <ul>
 *   <li>{@code isekai_api:attach_to_logs} — blocks on the sides of the trunk, see
 *       {@link AttachToLogsDecorator}.</li>
 *   <li>{@code isekai_api:ground_patch} — a patch of blocks on the ground around the base, see
 *       {@link GroundPatchDecorator}.</li>
 *   <li>{@code isekai_api:hang_from_leaves} — strands hanging from the underside of leaves, see
 *       {@link HangFromLeavesDecorator}.</li>
 *   <li>{@code isekai_api:snow_cap} — snow layers on the sky-facing leaves, see
 *       {@link SnowCapDecorator}.</li>
 *   <li>{@code isekai_api:branch_stubs} — short bare branches out of the trunk's side, see
 *       {@link BranchStubsDecorator}.</li>
 *   <li>{@code isekai_api:broken_top} — snaps the highest logs off, see
 *       {@link BrokenTopDecorator}.</li>
 * </ul>
 */
@ApiStatus.Internal
public final class IsekaiTreeDecorators {

    private static final TreeDecoratorType<AttachToLogsDecorator> ATTACH_TO_LOGS_TYPE =
            new TreeDecoratorType<>(AttachToLogsDecorator.CODEC.codec());
    private static final TreeDecoratorType<GroundPatchDecorator> GROUND_PATCH_TYPE =
            new TreeDecoratorType<>(GroundPatchDecorator.CODEC.codec());
    private static final TreeDecoratorType<HangFromLeavesDecorator> HANG_FROM_LEAVES_TYPE =
            new TreeDecoratorType<>(HangFromLeavesDecorator.CODEC.codec());
    private static final TreeDecoratorType<SnowCapDecorator> SNOW_CAP_TYPE =
            new TreeDecoratorType<>(SnowCapDecorator.CODEC.codec());
    private static final TreeDecoratorType<BranchStubsDecorator> BRANCH_STUBS_TYPE =
            new TreeDecoratorType<>(BranchStubsDecorator.CODEC.codec());
    private static final TreeDecoratorType<BrokenTopDecorator> BROKEN_TOP_TYPE =
            new TreeDecoratorType<>(BrokenTopDecorator.CODEC.codec());

    public static final Supplier<TreeDecoratorType<AttachToLogsDecorator>> ATTACH_TO_LOGS =
            () -> ATTACH_TO_LOGS_TYPE;
    public static final Supplier<TreeDecoratorType<GroundPatchDecorator>> GROUND_PATCH =
            () -> GROUND_PATCH_TYPE;
    public static final Supplier<TreeDecoratorType<HangFromLeavesDecorator>> HANG_FROM_LEAVES =
            () -> HANG_FROM_LEAVES_TYPE;
    public static final Supplier<TreeDecoratorType<SnowCapDecorator>> SNOW_CAP =
            () -> SNOW_CAP_TYPE;
    public static final Supplier<TreeDecoratorType<BranchStubsDecorator>> BRANCH_STUBS =
            () -> BRANCH_STUBS_TYPE;
    public static final Supplier<TreeDecoratorType<BrokenTopDecorator>> BROKEN_TOP =
            () -> BROKEN_TOP_TYPE;

    private IsekaiTreeDecorators() {}
}

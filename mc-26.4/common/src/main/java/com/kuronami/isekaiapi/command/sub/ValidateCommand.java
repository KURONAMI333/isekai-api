package com.kuronami.isekaiapi.command.sub;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.validation.BiomeDiagnostics;
import com.kuronami.isekaiapi.validation.DimensionDiagnostics;
import com.kuronami.isekaiapi.validation.InjectionDiagnostics;
import com.kuronami.isekaiapi.validation.IsekaiValidator;
import com.kuronami.isekaiapi.validation.WoodAuditFinding;
import com.kuronami.isekaiapi.validation.WoodAuditReport;
import com.kuronami.isekaiapi.validation.WoodAuditors;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;

/**
 * {@code /isekai validate <namespace>} — datapack codec + cross-field validation, plus the wood-set
 * completeness audit (missing loot tables, tags, recipes, blockstates/models/textures and names).
 *
 * <p>{@code /isekai validate dimension <id>} — runtime diagnosis against the dimension's
 * {@code LevelStem} profile and the worldshape currently registered for it (build height,
 * sea level, {@code applies_to}, skipped features, structure-exclusion scope). Exit code is
 * 0 when there is at least one error.
 *
 * <p>{@code /isekai validate biome <namespace>} — biome diagnosis (feature-table length,
 * registry references, vanilla dimension tags, extreme climate values) for one namespace,
 * or every non-vanilla biome for {@code all}. {@code /isekai validate injections} — every
 * registered coexistence-layer declaration checked against the live registries.
 */
@ApiStatus.Internal
public final class ValidateCommand {

    private ValidateCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("validate")
                .then(Commands.literal("dimension")
                        .then(Commands.argument("dimension", IdentifierArgument.id())
                                .suggests(((ServerOnlyCustomSuggestion) (server, ctx, builder) ->
                                        SuggestionContext.suggestResource(
                                                server.levelKeys().stream()
                                                        .map(ResourceKey::identifier),
                                                builder)).toBrigadier())
                                .executes(ctx -> validateDimension(ctx.getSource(),
                                        IdentifierArgument.getId(ctx, "dimension")))))
                .then(Commands.literal("biome")
                        .then(Commands.argument("namespace", StringArgument.word())
                                .executes(ctx -> validateBiome(ctx.getSource(),
                                        StringArgument.getString(ctx, "namespace")))))
                .then(Commands.literal("injections")
                        .executes(ctx -> validateInjections(ctx.getSource())))
                .then(Commands.argument("namespace", StringArgument.word()).executes(ctx -> {
                    String ns = StringArgument.getString(ctx, "namespace");
                    var rm = ctx.getSource().getServer().getResourceManager();
                    var result = IsekaiValidator.validateNamespace(ns, rm);
                    // Report what already succeeded first: a crash in the audit must not hide it.
                    ctx.getSource().sendSuccess(() ->
                            Component.literal(String.format("Validated %d files, %d errors found",
                                    result.filesChecked(), result.errorsFound())), false);
                    for (String err : result.errors()) {
                        ctx.getSource().sendFailure(Component.literal("  " + err));
                    }
                    WoodAuditReport wood;
                    try {
                        wood = WoodAuditors.audit(ns, rm);
                    } catch (RuntimeException e) {
                        IsekaiApi.LOGGER.warn("[Isekai] the wood-set audit for {} failed", ns, e);
                        ctx.getSource().sendFailure(Component.literal(
                                "  [audit] the wood-set audit failed; the log has the cause"));
                        return 0;
                    }
                    if (wood.sets() > 0) {
                        ctx.getSource().sendSuccess(
                                () -> Component.literal(String.format(
                                        "Wood sets: %d set(s), %d checks, %d missing, %d not visible here",
                                        wood.sets(), wood.checks(), wood.findings().size(),
                                        wood.skipped())), false);
                    }
                    for (WoodAuditFinding finding : wood.findings()) {
                        ctx.getSource().sendFailure(Component.literal(
                                "  [" + finding.kind() + "] " + finding.message()));
                    }
                    return result.isOk() && wood.isOk() ? 1 : 0;
                }));
    }

    private static int validateDimension(CommandSourceStack source, Identifier id) {
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, id);
        var report = DimensionDiagnostics.validate(source.getServer(), key);

        source.sendSuccess(() -> Component.literal(String.format(
                "Dimension %s: %d error(s), %d warning(s), %d info",
                id, report.count(DimensionDiagnostics.Severity.ERROR),
                report.count(DimensionDiagnostics.Severity.WARN),
                report.count(DimensionDiagnostics.Severity.INFO))), false);
        report.profile().ifPresent(profile -> source.sendSuccess(() -> Component.literal(
                "  build " + profile.minY() + ".." + profile.maxY()
                + " (" + profile.height() + "), sea_level "
                + (profile.seaLevel() == Integer.MIN_VALUE ? "unknown" : profile.seaLevel())
                + ", ceiling=" + profile.hasCeiling()
                + ", default_block=" + profile.defaultBlock()
                    .map(block -> BuiltInRegistries.BLOCK.getKey(block).toString())
                    .orElse("none")), false));

        for (var issue : report.issues()) {
            Component line = Component.literal("  [" + issue.severity() + "] " + issue.message());
            if (issue.severity() == DimensionDiagnostics.Severity.ERROR) {
                source.sendFailure(line);
            } else {
                source.sendSuccess(() -> line, false);
            }
        }
        return report.isOk() ? 1 : 0;
    }

    private static int validateBiome(CommandSourceStack source, String namespace) {
        var report = BiomeDiagnostics.validate(source.getServer(), namespace);

        source.sendSuccess(() -> Component.literal(String.format(
                "Biomes in %s: %d checked, %d error(s), %d warning(s), %d info",
                namespace, report.biomesChecked(),
                report.count(BiomeDiagnostics.Severity.ERROR),
                report.count(BiomeDiagnostics.Severity.WARN),
                report.count(BiomeDiagnostics.Severity.INFO))), false);
        for (var issue : report.issues()) {
            Component line = Component.literal("  [" + issue.severity() + "] " + issue.message());
            if (issue.severity() == BiomeDiagnostics.Severity.ERROR) {
                source.sendFailure(line);
            } else {
                source.sendSuccess(() -> line, false);
            }
        }
        return report.isOk() ? 1 : 0;
    }

    private static int validateInjections(CommandSourceStack source) {
        var report = InjectionDiagnostics.validate(source.getServer());

        source.sendSuccess(() -> Component.literal(String.format(
                "Injections: %d declaration(s), %d error(s), %d warning(s), %d info",
                report.declarationsChecked(),
                report.count(InjectionDiagnostics.Severity.ERROR),
                report.count(InjectionDiagnostics.Severity.WARN),
                report.count(InjectionDiagnostics.Severity.INFO))), false);
        for (var issue : report.issues()) {
            Component line = Component.literal("  [" + issue.severity() + "] " + issue.message());
            if (issue.severity() == InjectionDiagnostics.Severity.ERROR) {
                source.sendFailure(line);
            } else {
                source.sendSuccess(() -> line, false);
            }
        }
        return report.isOk() ? 1 : 0;
    }
}

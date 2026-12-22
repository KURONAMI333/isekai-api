package com.kuronami.isekaiapi.platform.neoforge;

import com.kuronami.isekaiapi.impl.wood.validation.WoodSetAudit;
import com.kuronami.isekaiapi.validation.WoodAuditFinding;
import com.kuronami.isekaiapi.validation.WoodAuditReport;
import com.kuronami.isekaiapi.validation.WoodAuditor;
import java.util.Locale;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.ApiStatus;

/**
 * NeoForge backing for {@link WoodAuditor}: runs the wood-set audit and maps its
 * findings onto the loader-neutral report shape ({@code /isekai validate} prints
 * the kind label lowercased, exactly as it did when it called the audit directly).
 */
@ApiStatus.Internal
public final class NeoForgeWoodAuditor implements WoodAuditor {

    @Override
    public WoodAuditReport audit(String namespace, ResourceManager resources) {
        WoodSetAudit.Report report = WoodSetAudit.audit(namespace, resources);
        return new WoodAuditReport(
                report.sets(),
                report.checks(),
                report.skipped(),
                report.findings().stream()
                        .map(finding -> new WoodAuditFinding(
                                finding.kind().name().toLowerCase(Locale.ROOT),
                                finding.message()))
                        .toList());
    }
}

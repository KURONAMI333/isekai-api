package com.kuronami.isekaiapi.validation;

import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.ApiStatus;

/**
 * The wood-set completeness audit behind {@code /isekai validate}. The audit itself
 * depends on the wood-set datagen surface, which is loader-specific, so it lives
 * behind this seam: the loader entry point installs the implementation through
 * {@link WoodAuditors#set(WoodAuditor)}.
 */
@ApiStatus.Internal
public interface WoodAuditor {

    WoodAuditReport audit(String namespace, ResourceManager resources);
}

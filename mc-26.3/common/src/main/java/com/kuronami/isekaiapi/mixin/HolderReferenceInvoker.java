package com.kuronami.isekaiapi.mixin;

import net.minecraft.core.Holder;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Binds a value into a stand-alone {@link Holder.Reference}. The coexistence
 * applier rebuilds a dimension's noise settings but keeps the original
 * registry key, so the rebuilt object travels in a fresh stand-alone holder
 * carrying that key; {@code bindValue} is protected in vanilla, hence this
 * invoker instead of widening the method in the access transformer /
 * access widener.
 */
@ApiStatus.Internal
@Mixin(Holder.Reference.class)
public interface HolderReferenceInvoker {

    /** Bind {@code value} into this holder (the rebuilt settings object). */
    @Invoker("bindValue")
    void isekai$bindValue(Object value);
}

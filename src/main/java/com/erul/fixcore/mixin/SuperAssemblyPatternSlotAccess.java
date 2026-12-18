package com.erul.fixcore.mixin;

import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEStack;
import com.tenkeitech.inventory.LongFluidStore;
import com.tenkeitech.inventory.LongItemStore;
import com.tenkeitech.machine.MTESuperCraftingInputME.PatternSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = PatternSlot.class, remap = false)
public interface SuperAssemblyPatternSlotAccess {
    @Invoker("getProcessingInputs")
    IAEStack<?>[] erulfixcore$getProcessingInputs(ICraftingPatternDetails details);

    @Accessor("itemInventory")
    LongItemStore erulfixcore$getOrderItems();

    @Accessor("fluidInventory")
    LongFluidStore erulfixcore$getOrderFluids();
}

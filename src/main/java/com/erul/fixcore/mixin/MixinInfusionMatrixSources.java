package com.erul.fixcore.mixin;

import com.erul.fixcore.editor.InfusionProjections;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import thaumcraft.api.ThaumcraftApi;
import thaumcraft.api.crafting.InfusionRecipe;

@Mixin(targets = "com.Nxer.TwistSpaceTechnology.system.Thaumcraft.TCRecipeTools", remap = false)
abstract class MixinInfusionMatrixSources {
    @Unique private static final ThreadLocal<InfusionRecipe> erul$source = new ThreadLocal<>();

    @Redirect(method = "getInfusionCraftingRecipe", at = @At(value = "INVOKE",
        target = "Lthaumcraft/api/ThaumcraftApi;getCraftingRecipes()Ljava/util/List;"))
    private static List<Object> erul$recipes() {
        return InfusionProjections.matrixSources(ThaumcraftApi.getCraftingRecipes());
    }

    @Redirect(method = "getInfusionCraftingRecipe", at = @At(value = "INVOKE", ordinal = 1,
        target = "Lthaumcraft/api/crafting/InfusionRecipe;getRecipeInput()Lnet/minecraft/item/ItemStack;"))
    private static ItemStack erul$rememberSource(InfusionRecipe source) {
        erul$source.set(source);
        return source.getRecipeInput();
    }

    @Redirect(method = "getInfusionCraftingRecipe", at = @At(value = "INVOKE",
        target = "Ljava/util/ArrayList;add(Ljava/lang/Object;)Z"))
    private static boolean erul$append(ArrayList<Object> rows, Object entry) {
        InfusionRecipe source = erul$source.get();
        erul$source.remove();
        if (source != null) InfusionProjections.matrixSource(source, rows.size());
        return rows.add(entry);
    }
}

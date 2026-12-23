package com.erul.fixcore.nac;

import codechicken.nei.api.API;
import com.erul.fixcore.nac.NacUpgrades.Node;
import gregtech.api.recipe.*;
import com.gtnewhorizons.modularui.api.math.Size;
import com.gtnewhorizons.modularui.api.math.Pos2d;
import com.gtnewhorizons.modularui.api.screen.ModularWindow;
import gregtech.nei.GTNEIDefaultHandler.CachedDefaultRecipe;
import gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack;
import gregtech.nei.GTNEIDefaultHandler.NEITemplateContext;
import gregtech.api.util.GTRecipe;
import gregtech.nei.RecipeDisplayInfo;
import java.util.Comparator;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** Client-only processing templates. The named output is a request key for AE fake crafting. */
public final class ResearchNei extends RecipeMapFrontend {
    public static final String ID="erul.recipe.nac_research";
    private static RecipeMap<?> display;
    private static final Size SIZE=new Size(244,196);
    public ResearchNei(BasicUIPropertiesBuilder ui,NEIRecipePropertiesBuilder nei) {
        super(ui.useProgressBar(false),nei.recipeBackgroundSize(SIZE).recipeBackgroundOffset(new Pos2d(5,11)));
    }
    static void init() {
        display=RecipeMapBuilder.of(ID).maxIO(3,1,0,0).minInputs(1,0)
            .frontend(ResearchNei::new).neiRecipeComparator(Comparator.comparingInt(r->r.mSpecialValue))
            .neiHandlerInfo(b->b.setDisplayStack(new ItemStack(NacModule.block))
                .setShowOverlayButton(true).setMaxRecipesPerPage(1)
                .setWidth(244).setHeight(196).setWindowWidth(278)).build();
    }
    static void publish() {
        for(Node n:Node.PATH) {
            int step=n.ordinal()+1;
            ItemStack key=new ItemStack(Items.field_151121_aF).func_151001_c("NAC 备料 "+step+" · "+n.title);
            GTRecipe recipe=new GTRecipe(false,n.price.materials(),new ItemStack[]{key},null,null,null,null,null,
                new FluidStack[0],new FluidStack[0],1,0,step);
            recipe.setNeiDesc(String.format(java.util.Locale.ROOT,"%02d  %s    %,d 科研点",step,n.title,n.price.cost));
            display.addFakeRecipe(false,recipe);
        }
        API.addRecipeCatalyst(new ItemStack(NacModule.block),ID);
    }
    @Override public ModularWindow.Builder createNEITemplate(NEITemplateContext context) {
        ModularWindow.Builder window=ModularWindow.builder(SIZE).setBackground((x,y,w,h,t)->{
            CachedDefaultRecipe cached=context.recipeSupplier.get();
            if(cached!=null) DispatchBoardView.research(cached);
        });
        DispatchNei.slots(window,context.itemInputsInventory);
        DispatchNei.slots(window,context.itemOutputsInventory);
        return window;
    }
    @Override public void prepareRecipe(CachedDefaultRecipe cached) {
        for(int i=0;i<cached.mInputs.size();i++) {
            cached.mInputs.get(i).relx=42+i*72;
            cached.mInputs.get(i).rely=41;
        }
        cached.mOutputs.set(0,new Badge(cached,cached.mOutputs.get(0).items));
    }
    // Only replace the rendered icon. Keep GT's output stack, name and NBT for AE.
    private static final class Badge extends FixedPositionedStack {
        Badge(CachedDefaultRecipe recipe,ItemStack[] stacks) {
            super(recipe,stacks,true,106,118,false);
            width=height=32;
        }
        @Override public void draw(int mouseX,int mouseY) {
            // The high-resolution badge is already drawn behind this native hit area.
        }
    }
    @Override public void drawDescription(RecipeDisplayInfo info) {}
}

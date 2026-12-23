package com.erul.fixcore.nac;

import codechicken.nei.PositionedStack;
import codechicken.nei.event.NEIConfigsLoadedEvent;
import codechicken.nei.recipe.IRecipeHandler;
import com.github.vfyjxf.nee.processor.GregTech5RecipeProcessor;
import com.github.vfyjxf.nee.processor.IRecipeProcessor;
import com.github.vfyjxf.nee.processor.RecipeProcessor;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import java.util.*;

/** Client-only. A separate identifier keeps GT, TenkeiTech and Halo transfers unchanged. */
public final class DispatchPatterns implements IRecipeProcessor {
    // Halo installs itself before the first GT processor. Keep NAC independent of
    // that order, including when the player enables circuit or catalyst handling.
    private final GregTech5RecipeProcessor gt=new GregTech5RecipeProcessor(true);

    @Override public String getRecipeProcessorId() { return gt.getRecipeProcessorId(); }

    @Override public List<PositionedStack> getRecipeOutput(IRecipeHandler handler,int index,String id) {
        return gt.getRecipeOutput(handler,index,id);
    }

    @Override public boolean mergeStacks(IRecipeHandler handler,int index,String id) {
        return false; // The planner has already combined all identical inputs.
    }

    public static final class Listener {
        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void register(NEIConfigsLoadedEvent event) {
            RecipeProcessor.recipeProcessors.removeIf(p->p instanceof DispatchPatterns);
            RecipeProcessor.recipeProcessors.add(0,new DispatchPatterns());
        }
    }

    @Override public Set<String> getAllOverlayIdentifier() {
        return new HashSet<>(Arrays.asList(DispatchNei.ID,ResearchNei.ID));
    }

    @Override public List<PositionedStack> getRecipeInput(IRecipeHandler handler,int index,String id) {
        if(!DispatchNei.ID.equals(id) && !ResearchNei.ID.equals(id)) return Collections.emptyList();
        // NEE otherwise reselects a preferred permutation while packing a processing pattern.
        List<PositionedStack> chosen=new ArrayList<>();
        for(PositionedStack stack:handler.getIngredientStacks(index))
            chosen.add(new PositionedStack(stack.item.func_77946_l(),stack.relx,stack.rely,false));
        return chosen;
    }
}

package com.erul.fixcore.nac;

import java.util.*;
import codechicken.nei.api.API;
import gregtech.api.recipe.*;
import com.gtnewhorizons.modularui.api.drawable.IDrawable;
import com.gtnewhorizons.modularui.api.forge.IItemHandlerModifiable;
import com.gtnewhorizons.modularui.api.math.Pos2d;
import com.gtnewhorizons.modularui.api.math.Size;
import com.gtnewhorizons.modularui.api.screen.ModularWindow;
import com.gtnewhorizons.modularui.common.widget.SlotWidget;
import gregtech.nei.GTNEIDefaultHandler.CachedDefaultRecipe;
import gregtech.nei.GTNEIDefaultHandler.NEITemplateContext;
import gregtech.api.util.GTRecipe;
import gregtech.nei.RecipeDisplayInfo;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** Client only. GT's standard handler provides real item/fluid slots to pattern terminals. */
public final class DispatchNei extends RecipeMapFrontend {
    public static final String ID="erul.recipe.nac_dispatch";
    public static RecipeMap<?> display;
    private static final Map<GTRecipe,DispatchBoard> boards=new IdentityHashMap<>();
    private static final Size SIZE=new Size(244,268);
    public DispatchNei(BasicUIPropertiesBuilder ui, NEIRecipePropertiesBuilder nei) {
        super(ui.useProgressBar(false),nei.recipeBackgroundSize(SIZE).recipeBackgroundOffset(new Pos2d(5,11)));
    }
    public static void init() {
        NacGoldArea.init();
        RoomPreview.register();
        ResearchNei.init();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new RoomLocator());
        cpw.mods.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(DispatchTile.class,new RoomRenderer());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new DispatchPatterns.Listener());
        display=RecipeMapBuilder.of(ID).maxIO(32,1,12,0).minInputs(1,0)
            .frontend(DispatchNei::new).neiHandlerInfo(b->b.setDisplayStack(new ItemStack(NacModule.block))
                .setShowOverlayButton(true).setMaxRecipesPerPage(1)
                .setWidth(244).setHeight(268).setWindowWidth(278)).build();
    }
    public static void publish() {
        ResearchNei.publish();
        Map<Object,List<OpticalPlan>> groups=new LinkedHashMap<>();
        for(OpticalPlan p:DispatchTile.plans)
            groups.computeIfAbsent(p.product,k->new ArrayList<>()).add(p);
        for(List<OpticalPlan> group:groups.values()) publishGroup(group);
        API.addRecipeCatalyst(new ItemStack(NacModule.block),ID);
    }

    // Only collapse a full Cartesian product. Never advertise an unsupported mix.
    private static void publishGroup(List<OpticalPlan> plans) {
        OpticalPlan first=plans.get(0);
        ItemStack[] inputs=first.items();
        FluidStack[] fluids=first.liquids.stream().map(FluidStack::copy).toArray(FluidStack[]::new);
        List<List<ItemStack>> items=new ArrayList<>();
        List<List<FluidStack>> liquids=new ArrayList<>();
        for(ItemStack ignored:inputs) items.add(new ArrayList<>());
        for(FluidStack ignored:fluids) liquids.add(new ArrayList<>());
        Set<List<Integer>> combinations=new HashSet<>();
        for(OpticalPlan p:plans) {
            ItemStack[] row=p.items();
            if(row.length!=inputs.length || p.liquids.size()!=fluids.length) { separate(plans); return; }
            List<Integer> key=new ArrayList<>();
            for(int i=0;i<row.length;i++) key.add(choice(items.get(i),row[i],ItemStack::func_77989_b));
            for(int i=0;i<fluids.length;i++)
                key.add(choice(liquids.get(i),p.liquids.get(i).copy(),FluidStack::isFluidStackIdentical));
            combinations.add(key);
        }
        long total=1;
        for(List<?> a:items) total*=a.size();
        for(List<?> a:liquids) total*=a.size();
        if(total!=combinations.size()) { separate(plans); return; }
        ItemStack[] out=first.results();
        GTRecipe recipe=new GTRecipe.GTRecipe_WithAlt(false,inputs,out,null,null,null,null,null,
            fluids,new FluidStack[0],1,0,0,
            items.stream().map(a->a.toArray(new ItemStack[0])).toArray(ItemStack[][]::new),
            liquids.stream().map(a->a.toArray(new FluidStack[0])).toArray(FluidStack[][]::new));
        boards.put(display.addFakeRecipe(false,recipe),new DispatchBoard(first));
    }

    private static <T> int choice(List<T> choices,T value,java.util.function.BiPredicate<T,T> same) {
        for(int i=0;i<choices.size();i++) if(same.test(choices.get(i),value)) return i;
        choices.add(value);
        return choices.size()-1;
    }

    private static void separate(List<OpticalPlan> plans) {
        for(OpticalPlan plan:plans) publishGroup(Collections.singletonList(plan));
    }
    // GT builds its actual ingredient and result stacks from these inventories. Layout is
    // recipe-specific, so only move the resulting stacks once the GT cache is assembled.
    @Override public ModularWindow.Builder createNEITemplate(NEITemplateContext context) {
        ModularWindow.Builder window=ModularWindow.builder(SIZE).setBackground((x,y,w,h,t)->{
            CachedDefaultRecipe cached=context.recipeSupplier.get();
            if(cached==null) return;
            DispatchBoard board=boards.get(cached.mRecipe);
            if(board!=null) DispatchBoardView.draw(board,cached);
        });
        slots(window,context.itemInputsInventory);
        slots(window,context.fluidInputsInventory);
        slots(window,context.itemOutputsInventory);
        return window;
    }
    static void slots(ModularWindow.Builder window,IItemHandlerModifiable inventory) {
        for(int i=0;i<inventory.getSlots();i++)
            window.widget(SlotWidget.phantom(inventory,i).setBackground(IDrawable.EMPTY).setPos(0,0).setSize(18,18));
    }
    @Override public void prepareRecipe(CachedDefaultRecipe cached) {
        DispatchBoard board=boards.get(cached.mRecipe);
        if(board!=null) DispatchBoardView.position(board,cached);
    }
    @Override public void drawNEIOverlays(CachedDefaultRecipe cached) {
        super.drawNEIOverlays(cached);
        DispatchBoardView.fluidAmounts(cached);
    }
    @Override public void drawDescription(RecipeDisplayInfo info) { /* Integrated into the board footer. */ }
}

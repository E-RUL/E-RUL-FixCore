package com.erul.fixcore.compat;

import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import com.erul.fixcore.mixin.SuperAssemblyPatternSlotAccess;
import com.tenkeitech.inventory.FluidInputKey;
import com.tenkeitech.inventory.ILongFluidInputInventory;
import com.tenkeitech.inventory.ILongItemInputInventory;
import com.tenkeitech.inventory.ItemInputKey;
import com.tenkeitech.machine.MTESuperCraftingInputME;
import com.tenkeitech.machine.MTESuperCraftingInputME.PatternSlot;
import com.tenkeitech.machine.MTESuperCraftingInputProxy;
import com.tenkeitech.machine.SharedConsumableFluidStock;
import com.tenkeitech.machine.SharedConsumableItemStock;
import gregtech.api.util.GTRecipe.RecipeAssemblyLine;
import gregtech.common.tileentities.machines.IDualInputHatch;
import gregtech.common.tileentities.machines.IDualInputInventory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** Supplies the stock for one researched recipe from one Tenkei processing inventory. */
public final class SuperAssemblyInputs {
    private final List<Order> orders = new ArrayList<>();
    private Plan selected;
    private boolean debitFailed;

    public static SuperAssemblyInputs find(List<IDualInputHatch> hatches) {
        SuperAssemblyInputs inputs = null;
        Set<PatternSlot<?>> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (IDualInputHatch hatch : hatches) {
            MTESuperCraftingInputME assembly;
            if (hatch instanceof MTESuperCraftingInputME) {
                assembly = (MTESuperCraftingInputME) hatch;
            } else if (hatch instanceof MTESuperCraftingInputProxy) {
                assembly = ((MTESuperCraftingInputProxy) hatch).getMaster();
            } else {
                continue;
            }
            if (inputs == null) inputs = new SuperAssemblyInputs();
            if (assembly == null) continue;
            inputs.addOrders(hatch, assembly, seen);
        }
        return inputs;
    }

    private void addOrders(IDualInputHatch hatch, MTESuperCraftingInputME assembly, Set<PatternSlot<?>> seen) {
        Map<IDualInputInventory, PatternSlot<?>> slots = new IdentityHashMap<>();
        for (PatternSlot<?> slot : assembly.getPatternModeSlots()) {
            if (!slot.isEmpty()) slots.put(slot.getProcessingInventory(), slot);
        }
        // The hatch orders and filters its slots. Its appended shared-only inventory has no order.
        Iterator<? extends IDualInputInventory> inventories = hatch.inventories();
        while (inventories.hasNext()) {
            IDualInputInventory inventory = inventories.next();
            PatternSlot<?> slot = slots.get(inventory);
            if (slot != null && inventory instanceof ILongItemInputInventory
                && inventory instanceof ILongFluidInputInventory && seen.add(slot)) {
                orders.add(new Order(assembly, slot, inventory));
            }
        }
    }

    public boolean select(RecipeAssemblyLine recipe) {
        selected = null;
        for (Order order : orders) {
            Plan plan = order.match(recipe);
            if (plan != null && plan.parallel() > 0) {
                selected = plan;
                return true;
            }
        }
        return false;
    }

    public int parallel() {
        return selected.parallel();
    }

    public void consume(int parallel) {
        // Both inventories must still have the full debit before either is changed.
        debitFailed = selected == null || parallel <= 0 || selected.parallel() < parallel;
        if (debitFailed) return;
        selected.items.forEach((key, amount) ->
            selected.itemsStock.consumeLongItem(key.createStack(1), amount * parallel));
        selected.fluids.forEach((key, amount) ->
            selected.fluidStock.consumeLongFluid(key.createStack(1), amount * parallel));
    }

    public boolean debitFailed() {
        return debitFailed;
    }

    private static final class Order {
        private final MTESuperCraftingInputME assembly;
        private final PatternSlot<?> slot;
        private final IDualInputInventory inventory;

        Order(MTESuperCraftingInputME assembly, PatternSlot<?> slot, IDualInputInventory inventory) {
            this.assembly = assembly;
            this.slot = slot;
            this.inventory = inventory;
        }

        Plan match(RecipeAssemblyLine recipe) {
            ICraftingPatternDetails details = slot.getPatternDetails();
            if (details == null || details.isCraftable() || details.isInputOnly()) return null;
            IAEStack<?>[] outputs = details.getCondensedAEOutputs();
            int recipeOutput = recipe.mOutput.field_77994_a;
            if (outputs.length != 1 || !(outputs[0] instanceof IAEItemStack) || recipeOutput <= 0
                || !ItemInputKey.of(recipe.mOutput).equals(ItemInputKey.of(((IAEItemStack) outputs[0]).getItemStack()))) {
                return null;
            }
            long produced = outputs[0].getStackSize();
            if (produced <= 0 || produced % recipeOutput != 0) return null;
            long copies = produced / recipeOutput;
            SuperAssemblyPatternSlotAccess access = (SuperAssemblyPatternSlotAccess) slot;
            IAEStack<?>[] encoded = access.erulfixcore$getProcessingInputs(details);
            if (encoded == null) return null;

            Map<ItemInputKey, Long> declaredItems = new LinkedHashMap<>();
            Map<FluidInputKey, Long> declaredFluids = new LinkedHashMap<>();
            for (IAEStack<?> input : encoded) {
                if (input == null || input.getStackSize() == 0) continue;
                long amount = input.getStackSize();
                if (amount < 0 || amount % copies != 0) return null;
                if (input instanceof IAEItemStack) {
                    declaredItems.merge(ItemInputKey.of(((IAEItemStack) input).getItemStack()), amount / copies,
                        Math::addExact);
                } else if (input instanceof IAEFluidStack) {
                    declaredFluids.merge(FluidInputKey.of(((IAEFluidStack) input).getFluidStack()), amount / copies,
                        Math::addExact);
                } else {
                    return null;
                }
            }

            Plan plan = new Plan(inventory, access);
            if (!matchFluids(recipe, plan, declaredFluids) || !matchItems(recipe, plan, declaredItems)) return null;
            return plan;
        }

        private boolean matchFluids(RecipeAssemblyLine recipe, Plan plan, Map<FluidInputKey, Long> declared) {
            for (FluidStack stack : recipe.mFluidInputs) {
                if (stack == null) continue;
                FluidInputKey key = FluidInputKey.of(stack);
                if (stack.amount > 0) {
                    plan.fluids.merge(key, (long) stack.amount, Long::sum);
                } else if (!containsFluid(inventory.getFluidInputs(), key)) {
                    return false;
                }
            }
            for (Map.Entry<FluidInputKey, Long> input : declared.entrySet()) {
                if (!input.getValue().equals(plan.fluids.get(input.getKey()))) return false;
            }
            Set<FluidInputKey> shared = new HashSet<>();
            for (int index = 0; index < SharedConsumableFluidStock.SLOT_COUNT; index++) {
                FluidStack config = assembly.getSharedConsumableFluidConfig(index);
                if (config != null) shared.add(FluidInputKey.of(config));
            }
            for (Map.Entry<FluidInputKey, Long> input : plan.fluids.entrySet()) {
                if (!declared.containsKey(input.getKey()) && !shared.contains(input.getKey())) {
                    return false;
                }
            }
            return true;
        }

        private boolean matchItems(RecipeAssemblyLine recipe, Plan plan, Map<ItemInputKey, Long> declared) {
            Set<ItemInputKey> shared = new LinkedHashSet<>();
            Set<ItemInputKey> candidates = new LinkedHashSet<>(declared.keySet());
            for (int index = 0; index < SharedConsumableItemStock.SLOT_COUNT; index++) {
                ItemStack config = assembly.getSharedConsumableConfig(index);
                if (config != null) shared.add(ItemInputKey.of(config));
            }
            candidates.addAll(shared);
            ItemStack[] visible = inventory.getItemInputs();
            ItemStack[] sharedItems = assembly.getSharedItems();
            List<List<ItemChoice>> rows = new ArrayList<>();
            Set<ItemInputKey> matched = new HashSet<>();
            for (int index = 0; index < recipe.mInputs.length; index++) {
                ItemStack expected = recipe.mInputs[index];
                if (expected == null) continue;
                ItemStack[] alternatives = recipe.mOreDictAlt != null && index < recipe.mOreDictAlt.length
                    ? recipe.mOreDictAlt[index] : null;
                List<ItemChoice> row = new ArrayList<>();
                for (ItemInputKey key : candidates) {
                    ItemStack actual = key.createStack(1);
                    int needed = RecipeAssemblyLine.getMatchedIngredientAmount(actual, expected, alternatives);
                    if (needed <= 0) continue;
                    long limit = Math.min(plan.itemsStock.getLongItemAmount(actual),
                        declared.getOrDefault(key, Long.MAX_VALUE));
                    if (needed <= limit) {
                        row.add(new ItemChoice(key, needed, limit));
                        matched.add(key);
                    }
                }
                if (containsCatalyst(visible, expected, alternatives) || containsCatalyst(sharedItems, expected, alternatives)) {
                    row.add(ItemChoice.CATALYST);
                }
                if (row.isEmpty()) return false;
                rows.add(row);
            }
            if (!matched.containsAll(declared.keySet())) return false;
            // Resolve overlapping ore alternatives while debiting repeated identities only once.
            rows.sort(Comparator.comparingInt(List::size));
            return assign(rows, 0, declared, plan);
        }
    }

    private static boolean containsFluid(FluidStack[] stacks, FluidInputKey key) {
        for (FluidStack stack : stacks) {
            if (stack != null && key.equals(FluidInputKey.of(stack))) return true;
        }
        return false;
    }

    private static boolean containsCatalyst(ItemStack[] stacks, ItemStack expected, ItemStack[] alternatives) {
        for (ItemStack stack : stacks) {
            if (stack != null && RecipeAssemblyLine.getMatchedIngredientAmount(stack, expected, alternatives) == 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean assign(List<List<ItemChoice>> rows, int index, Map<ItemInputKey, Long> declared, Plan plan) {
        if (index == rows.size()) {
            return declared.entrySet().stream()
                .allMatch(input -> input.getValue().equals(plan.items.get(input.getKey())))
                && plan.parallel() > 0;
        }
        for (ItemChoice choice : rows.get(index)) {
            if (choice == ItemChoice.CATALYST) {
                if (assign(rows, index + 1, declared, plan)) return true;
                continue;
            }
            long previous = plan.items.getOrDefault(choice.key, 0L);
            long total = previous + choice.amount;
            if (total > choice.limit) continue;
            plan.items.put(choice.key, total);
            if (assign(rows, index + 1, declared, plan)) return true;
            if (previous == 0) plan.items.remove(choice.key);
            else plan.items.put(choice.key, previous);
        }
        return false;
    }

    private static final class ItemChoice {
        static final ItemChoice CATALYST = new ItemChoice(null, 0, 0);

        final ItemInputKey key;
        final int amount;
        final long limit;

        ItemChoice(ItemInputKey key, int amount, long limit) {
            this.key = key;
            this.amount = amount;
            this.limit = limit;
        }
    }

    private static final class Plan {
        final ILongItemInputInventory itemsStock;
        final ILongFluidInputInventory fluidStock;
        final Map<ItemInputKey, Long> items = new LinkedHashMap<>();
        final Map<FluidInputKey, Long> fluids = new LinkedHashMap<>();
        final SuperAssemblyPatternSlotAccess order;

        Plan(IDualInputInventory inventory, SuperAssemblyPatternSlotAccess order) {
            itemsStock = (ILongItemInputInventory) inventory;
            fluidStock = (ILongFluidInputInventory) inventory;
            this.order = order;
        }

        int parallel() {
            long limit = Integer.MAX_VALUE;
            long backedByOrder = 0;
            for (Map.Entry<ItemInputKey, Long> entry : items.entrySet()) {
                ItemStack stack = entry.getKey().createStack(1);
                long amount = entry.getValue();
                limit = Math.min(limit, itemsStock.getLongItemAmount(stack) / amount);
                backedByOrder = Math.max(backedByOrder, craftsWithOrderStock(order.erulfixcore$getOrderItems()
                    .getAmount(stack), amount));
            }
            for (Map.Entry<FluidInputKey, Long> entry : fluids.entrySet()) {
                FluidStack stack = entry.getKey().createStack(1);
                long amount = entry.getValue();
                limit = Math.min(limit, fluidStock.getLongFluidAmount(stack) / amount);
                backedByOrder = Math.max(backedByOrder, craftsWithOrderStock(order.erulfixcore$getOrderFluids()
                    .getAmount(stack), amount));
            }
            return (int) Math.min(limit, backedByOrder);
        }

        private static long craftsWithOrderStock(long stock, long perCraft) {
            return stock == 0 ? 0 : 1 + (stock - 1) / perCraft;
        }
    }
}

package com.erul.fixcore.editor;

import com.dreammaster.recipes.CustomItem;
import com.dreammaster.recipes.ShapedUniversalRecipe;
import com.dreammaster.recipes.ShapelessUniversalRecipe;
import cpw.mods.fml.relauncher.ReflectionHelper;
import gregtech.api.util.GTShapedRecipe;
import gregtech.api.util.GTShapelessRecipe;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

/** A normalized 3×3 editor grid. Ingredients are item stacks or live ore dictionary keys. */
final class CraftingDraft {
    final Object[] grid = new Object[9];
    ItemStack output;
    boolean shapeless;
    boolean mirrored = true;

    static Map<List<?>, String> oreNames() {
        Map<List<?>, String> names = new IdentityHashMap<>();
        for (String name : OreDictionary.getOreNames()) {
            names.put(OreDictionary.getOres(name, false), name);
        }
        return names;
    }

    static CraftingDraft read(IRecipe recipe, Map<List<?>, String> ores) {
        Class<?> type = recipe.getClass();
        Object[] inputs;
        int width;
        int height;
        CraftingDraft draft = new CraftingDraft();
        if (type == ShapedRecipes.class) {
            inputs = ReflectionHelper.getPrivateValue(ShapedRecipes.class, (ShapedRecipes) recipe,
                "field_77574_d", "recipeItems");
            width = ReflectionHelper.getPrivateValue(ShapedRecipes.class, (ShapedRecipes) recipe,
                "field_77576_b", "recipeWidth");
            height = ReflectionHelper.getPrivateValue(ShapedRecipes.class, (ShapedRecipes) recipe,
                "field_77577_c", "recipeHeight");
        } else if (type == ShapedUniversalRecipe.class) {
            ShapedUniversalRecipe shaped = (ShapedUniversalRecipe) recipe;
            // getInput() substitutes a display stack for CustomItem, losing its matching predicate.
            Object[][] matchers = ReflectionHelper.getPrivateValue(ShapedUniversalRecipe.class, shaped, "recipe");
            for (Object[] row : matchers) {
                for (Object matcher : row) if (matcher instanceof CustomItem) return null;
            }
            inputs = shaped.getInput();
            width = height = 3;
            draft.mirrored = false;
        } else if (type == ShapedOreRecipe.class || type == GTShapedRecipe.class) {
            ShapedOreRecipe shaped = (ShapedOreRecipe) recipe;
            inputs = shaped.getInput();
            width = ReflectionHelper.getPrivateValue(ShapedOreRecipe.class, shaped, "width");
            height = ReflectionHelper.getPrivateValue(ShapedOreRecipe.class, shaped, "height");
            draft.mirrored = ReflectionHelper.getPrivateValue(ShapedOreRecipe.class, shaped, "mirrored");
        } else if (type == ShapelessRecipes.class || type == ShapelessOreRecipe.class
            || type == GTShapelessRecipe.class || type == ShapelessUniversalRecipe.class) {
            if (type == ShapelessUniversalRecipe.class) {
                List<?> matchers = ReflectionHelper.getPrivateValue(ShapelessUniversalRecipe.class,
                    (ShapelessUniversalRecipe) recipe, "recipe");
                for (Object matcher : matchers) if (matcher instanceof CustomItem) return null;
            }
            List<?> list = type == ShapelessRecipes.class
                ? ReflectionHelper.getPrivateValue(ShapelessRecipes.class, (ShapelessRecipes) recipe,
                    "field_77579_b", "recipeItems")
                : ((ShapelessOreRecipe) recipe).getInput();
            inputs = list.toArray();
            width = 3;
            height = (inputs.length + 2) / 3;
            draft.shapeless = true;
            draft.mirrored = false;
        } else return null;
        ItemStack result = recipe.func_77571_b();
        if (width < 1 || height < 1 || width > 3 || height > 3 || inputs.length > width * height
            || result == null || CraftingDraft.invalid(result)) return null;
        draft.output = result.func_77946_l();
        for (int i = 0; i < inputs.length; i++) {
            Object value = inputs[i];
            if (value == null) continue;
            if (value instanceof ItemStack && !invalid((ItemStack) value)) value = ((ItemStack) value).func_77946_l();
            else if (value instanceof List<?>) value = ores.get(value);
            else return null;
            if (value == null) return null;
            draft.grid[i % width + i / width * 3] = value;
        }
        return draft;
    }

    private static boolean invalid(ItemStack stack) {
        return stack.func_77973_b() == null || RecipeDraft.registeredName(stack) == null;
    }

    NBTTagCompound toTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.func_74757_a("shapeless", shapeless);
        tag.func_74757_a("mirrored", mirrored);
        NBTTagList ingredients = new NBTTagList();
        for (int i = 0; i < grid.length; i++) {
            Object value = grid[i];
            if (value == null) continue;
            NBTTagCompound row = new NBTTagCompound();
            row.func_74768_a("slot", i);
            if (value instanceof String) row.func_74778_a("ore", (String) value);
            else row.func_74782_a("stack", RecipeDraft.writeItems(Collections.singletonList((ItemStack) value)));
            ingredients.func_74742_a(row);
        }
        tag.func_74782_a("grid", ingredients);
        tag.func_74782_a("output", RecipeDraft.writeItems(Collections.singletonList(output)));
        return tag;
    }

    static CraftingDraft fromTag(NBTTagCompound tag) {
        CraftingDraft draft = new CraftingDraft();
        draft.shapeless = tag.func_74767_n("shapeless");
        draft.mirrored = tag.func_74767_n("mirrored");
        NBTTagList grid = tag.func_150295_c("grid", 10);
        for (int i = 0; i < grid.func_74745_c(); i++) {
            NBTTagCompound row = grid.func_150305_b(i);
            int slot = row.func_74762_e("slot");
            if (slot < 0 || slot >= 9 || draft.grid[slot] != null) throw new IllegalArgumentException("无效的合成槽位");
            draft.grid[slot] = row.func_150297_b("ore", 8) ? row.func_74779_i("ore") : stack(row, "stack");
        }
        draft.output = stack(tag, "output");
        return draft;
    }

    private static ItemStack stack(NBTTagCompound tag, String key) {
        List<ItemStack> values = new ArrayList<>(1);
        RecipeDraft.readItems(tag.func_150295_c(key, 10), values);
        return values.isEmpty() ? null : values.get(0);
    }

    static boolean fixedType(IRecipe original) {
        return original instanceof GTShapedRecipe || original instanceof GTShapelessRecipe
            || original instanceof ShapedUniversalRecipe || original instanceof ShapelessUniversalRecipe;
    }

    IRecipe build(IRecipe original) {
        if (output == null || invalid(output) || output.field_77994_a < 1
            || output.field_77994_a > output.func_77976_d()) throw new IllegalArgumentException("请设置有效的产物和数量");
        if (Arrays.stream(grid).allMatch(value -> value == null)) throw new IllegalArgumentException("至少放入一种材料");
        for (Object input : grid) {
            if (input instanceof String && !OreDictionary.doesOreNameExist((String) input)) {
                throw new IllegalArgumentException("找不到矿物词典条目 " + input);
            }
        }
        if (fixedType(original) && shapeless != (original instanceof ShapelessOreRecipe)) {
            throw new IllegalArgumentException("此配方需要保留原有的合成类型");
        }
        ItemStack result = output.func_77946_l();
        if (shapeless) {
            Object[] inputs = Arrays.stream(grid).filter(value -> value != null).toArray();
            if (original instanceof ShapelessUniversalRecipe) return new ShapelessUniversalRecipe(result, inputs);
            if (!(original instanceof GTShapelessRecipe)) return new ShapelessOreRecipe(result, inputs);
            GTShapelessRecipe gt = (GTShapelessRecipe) original;
            // The normal constructor accepts the original predicate and NBT handling flags.
            Predicate<InventoryCrafting> validator = ReflectionHelper.getPrivateValue(GTShapelessRecipe.class, gt,
                "mInputValidator");
            return new GTShapelessRecipe(result, gt.mRemovableByGT, gt.mKeepingNBT, gt.overwriteNBT,
                ReflectionHelper.<Enchantment[], GTShapelessRecipe>getPrivateValue(GTShapelessRecipe.class, gt,
                    "mEnchantmentsAdded"),
                ReflectionHelper.<int[], GTShapelessRecipe>getPrivateValue(GTShapelessRecipe.class, gt,
                    "mEnchantmentLevelsAdded"), validator, inputs);
        }
        int left = 2, top = 2, right = 0, bottom = 0;
        for (int i = 0; i < grid.length; i++) {
            if (grid[i] == null) continue;
            left = Math.min(left, i % 3);
            right = Math.max(right, i % 3);
            top = Math.min(top, i / 3);
            bottom = Math.max(bottom, i / 3);
        }
        if (original instanceof ShapedUniversalRecipe) {
            if (mirrored) throw new IllegalArgumentException("此 GTNH 配方只支持固定方向");
            return buildUniversal((ShapedUniversalRecipe) original, result, right, bottom);
        }
        List<Object> args = new ArrayList<>();
        List<Object> keys = new ArrayList<>();
        for (int y = top; y <= bottom; y++) {
            StringBuilder line = new StringBuilder();
            for (int x = left; x <= right; x++) {
                int slot = x + y * 3;
                Object ingredient = grid[slot];
                char key = ingredient == null ? ' ' : (char) ('a' + slot);
                line.append(key);
                if (ingredient != null) {
                    keys.add(key);
                    keys.add(ingredient);
                }
            }
            args.add(line.toString());
        }
        args.addAll(keys);
        if (original instanceof GTShapedRecipe) {
            GTShapedRecipe gt = (GTShapedRecipe) original;
            return new GTShapedRecipe(result, gt.mRemovableByGT, gt.mKeepingNBT,
                ReflectionHelper.<Enchantment[], GTShapedRecipe>getPrivateValue(GTShapedRecipe.class, gt,
                    "mEnchantmentsAdded"),
                ReflectionHelper.<int[], GTShapedRecipe>getPrivateValue(GTShapedRecipe.class, gt,
                    "mEnchantmentLevelsAdded"), args.toArray()).setMirrored(mirrored);
        }
        if (original instanceof ShapedRecipes) {
            boolean copyNbt = ReflectionHelper.getPrivateValue(ShapedRecipes.class, (ShapedRecipes) original,
                "field_92101_f", "copyIngredientNBT");
            if (copyNbt) {
                if (!mirrored || Arrays.stream(grid).anyMatch(String.class::isInstance)) {
                    throw new IllegalArgumentException("这条复制材料 NBT 的原版配方需要保留镜像和具体物品");
                }
                ItemStack[] items = new ItemStack[(right - left + 1) * (bottom - top + 1)];
                int i = 0;
                for (int y = top; y <= bottom; y++) {
                    for (int x = left; x <= right; x++) items[i++] = (ItemStack) grid[x + y * 3];
                }
                return new ShapedRecipes(right - left + 1, bottom - top + 1, items, result).func_92100_c();
            }
        }
        return new ShapedOreRecipe(result, args.toArray()).setMirrored(mirrored);
    }

    private ShapedUniversalRecipe buildUniversal(ShapedUniversalRecipe original, ItemStack result,
        int right, int bottom) {
        // The pattern form is unambiguous even if the first three ore names are three letters long.
        ShapedUniversalRecipe recipe = new ShapedUniversalRecipe(result, "abc", "def", "ghi",
            'a', grid[0], 'b', grid[1], 'c', grid[2],
            'd', grid[3], 'e', grid[4], 'f', grid[5],
            'g', grid[6], 'h', grid[7], 'i', grid[8]);
        // GTNH uses these bounds to shift smaller patterns. Never shift an ingredient off the grid.
        int maxX = ReflectionHelper.getPrivateValue(ShapedUniversalRecipe.class, original, "maxX");
        int maxY = ReflectionHelper.getPrivateValue(ShapedUniversalRecipe.class, original, "maxY");
        ReflectionHelper.setPrivateValue(ShapedUniversalRecipe.class, recipe, Math.max(maxX, right), "maxX");
        ReflectionHelper.setPrivateValue(ShapedUniversalRecipe.class, recipe, Math.max(maxY, bottom), "maxY");
        return recipe;
    }

    static ItemStack sample(Object value) {
        if (value instanceof ItemStack) return (ItemStack) value;
        if (!(value instanceof String)) return null;
        List<ItemStack> ores = OreDictionary.getOres((String) value, false);
        return ores.isEmpty() ? null : ores.get(0);
    }
}

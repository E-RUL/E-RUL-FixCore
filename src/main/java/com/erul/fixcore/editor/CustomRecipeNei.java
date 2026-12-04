package com.erul.fixcore.editor;

import com.gtnewhorizon.structurelib.ChannelDescription;
import gregtech.common.misc.GTStructureChannels;
import gregtech.nei.RecipeDisplayInfo;
import java.util.Map;
import net.minecraft.item.ItemStack;

public final class CustomRecipeNei {
    static final String LABEL = "E-RUL 自定义配方";

    private CustomRecipeNei() {}

    public static void drawConditions(RecipeDisplayInfo display) {
        String[] description = display.recipe.getNeiDesc();
        if (description == null || description.length != 1 || !LABEL.equals(description[0])
            || display.recipe.mSpecialValue <= 0) return;

        // The precise assembler's original formatter shows the internal tier number.
        if ("gg.recipe.precise_assembler".equals(display.recipeMap.unlocalizedName) && drawPreciseCasing(display)) return;
        display.drawTextMultipleLines(display.recipeMap.getFrontend().getNEIProperties().neiSpecialInfoFormatter.format(display));
    }

    private static boolean drawPreciseCasing(RecipeDisplayInfo display) {
        String channel = GTStructureChannels.PRASS_UNIT_CASING.get();
        if (ChannelDescription.has(channel)) {
            for (Map.Entry<ItemStack, Integer> entry : ChannelDescription.get(channel).getItems().entrySet()) {
                if (entry.getValue() == display.recipe.mSpecialValue) {
                    display.drawText("需要 " + entry.getKey().func_82833_r());
                    return true;
                }
            }
        }
        return false;
    }
}

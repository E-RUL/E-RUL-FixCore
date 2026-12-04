package com.erul.fixcore.editor;

import blockrenderer6343.client.utils.ConstructableData;
import blockrenderer6343.client.utils.GuiSlider;
import com.gtnewhorizon.structurelib.ChannelDescription;
import com.gtnewhorizon.structurelib.alignment.constructable.IConstructable;
import com.gtnewhorizon.structurelib.structure.IChannelDefinition;
import com.gtnewhorizon.structurelib.structure.ITierConverter;
import gregtech.api.GregTechAPI;
import gregtech.api.interfaces.IHeatingCoil;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.recipe.RecipeMap;
import gregtech.common.misc.GTStructureChannels;
import gregtech.common.tileentities.machines.multi.MTENaquadahFuelRefinery;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntConsumer;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

/** Uses the same channel items, scanned ranges and slider as the NEI multiblock preview. */
final class RecipeConditionSlider extends GuiSlider {
    RecipeConditionSlider(RecipeCondition condition, int x, int y, int width, int value, List<Choice> choices,
        IntConsumer listener) {
        super(condition.heat ? "线圈" : condition.label, x, y, width, 16, initialIndex(choices, value), 0,
            choices.size() - 1);
        scalePosition(0, 1);
        field_146129_i = y;
        setTextSupplier(index -> choices.get(index).label);
        setValueListener(index -> listener.accept(choices.get(index).value));
    }

    private static int initialIndex(List<Choice> choices, int value) {
        for (int i = 0; i < choices.size(); i++) {
            if (value <= choices.get(i).value) return i;
        }
        return choices.size() - 1;
    }

    static List<Choice> choices(RecipeMap<?> map, RecipeCondition condition) {
        List<Choice> choices = new ArrayList<>();
        if (condition == RecipeCondition.RINGS) {
            for (int tier = condition.minimum + 1; tier <= condition.maximum; tier++) {
                choices.add(new Choice(tier, tier, tier + " 环"));
            }
            return choices;
        }
        String name = channel(map, condition);
        if (name == null) return choices;
        Map<Integer, Choice> byValue = new TreeMap<>();
        if (ChannelDescription.has(name)) for (Map.Entry<ItemStack, Integer> entry : ChannelDescription.get(name).getItems().entrySet()) {
            ItemStack stack = entry.getKey();
            int tier = entry.getValue();
            int value = tier;
            if (condition.heat) {
                Block block = Block.func_149634_a(stack.func_77973_b());
                if (!(block instanceof IHeatingCoil)) continue;
                long heat = ((IHeatingCoil) block).getCoilHeat(stack).getHeat();
                if (heat <= 0 || heat > Integer.MAX_VALUE) continue;
                value = (int) heat;
            }
            if (value <= condition.minimum || value > condition.maximum) continue;
            String label = stack.func_82833_r();
            if (condition.heat) label += " · " + value + " K";
            byValue.putIfAbsent(value, new Choice(tier, value, label));
        }
        if (byValue.isEmpty() && (condition == RecipeCondition.REFINERY_COIL || condition == RecipeCondition.FIELD_COIL)) {
            // GTNR's structure uses these GT coil options without registering indicator items for them.
            ITierConverter<Integer> converter = MTENaquadahFuelRefinery.fieldCoilTierConverter();
            MTENaquadahFuelRefinery.getAllFieldCoilTiers().forEach(block -> {
                int tier = converter.convert(block.getLeft(), block.getRight());
                ItemStack stack = new ItemStack(block.getLeft(), 1, block.getRight());
                if (tier > condition.minimum) byValue.put(tier, new Choice(tier, tier, stack.func_82833_r()));
            });
        }
        List<ConstructableData> scans = scans(map, name);
        for (Choice option : byValue.values()) {
            if (scans.isEmpty() || scans.stream().anyMatch(scan -> includes(scan, name, option.tier))) {
                choices.add(option);
            }
        }
        return choices;
    }

    private static String channel(RecipeMap<?> map, RecipeCondition condition) {
        // A preview channel only supplies choices for a condition already read by the machine.
        // The glass channel and the combined maximum structure tier are deliberately excluded.
        if (condition.heat) return GTStructureChannels.HEATING_COIL.get();
        if (condition == RecipeCondition.REFINERY_COIL || condition == RecipeCondition.FIELD_COIL) {
            return GTStructureChannels.FIELD_RESTRICTION_COIL.get();
        }
        if (condition == RecipeCondition.CASING && "gg.recipe.componentassemblyline".equals(map.unlocalizedName)) {
            return GTStructureChannels.COMPONENT_ASSEMBLYLINE_CASING.get();
        }
        if (condition == RecipeCondition.CASING && "gg.recipe.precise_assembler".equals(map.unlocalizedName)) {
            return GTStructureChannels.PRASS_UNIT_CASING.get();
        }
        if (condition == RecipeCondition.COMPRESSION_FIELD) return GTStructureChannels.EOH_COMPRESSION.get();
        if (condition == RecipeCondition.DILATION_FIELD) return GTStructureChannels.EOH_DILATION.get();
        if (condition == RecipeCondition.STABILISATION_FIELD) return GTStructureChannels.EOH_STABILISATION.get();
        return null;
    }

    private static List<ConstructableData> scans(RecipeMap<?> map, String name) {
        List<ConstructableData> scans = new ArrayList<>();
        for (IMetaTileEntity tile : GregTechAPI.METATILEENTITIES) {
            if (!(tile instanceof MTEMultiBlockBase) || !(tile instanceof IConstructable)) continue;
            ConstructableData scan = ConstructableData.getTierData((IConstructable) tile);
            if (!scan.hasTierData() || !scan.getChannelMaxTierMap().containsKey(name)) continue;
            if (((MTEMultiBlockBase) tile).getRecipeMap() == map) scans.add(scan);
        }
        return scans;
    }

    private static boolean includes(ConstructableData scan, String channel, int tier) {
        IChannelDefinition definition = scan.getChannelDefinitions().get(channel);
        return tier <= scan.getChannelMaxTierMap().getInt(channel)
            && (definition == null || definition.isValueValid(tier));
    }

    static final class Choice {
        final int tier;
        final int value;
        final String label;

        Choice(int tier, int value, String label) {
            this.tier = tier;
            this.value = value;
            this.label = label;
        }
    }
}

package com.erul.fixcore.item;

import com.erul.fixcore.FixCoreMod;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.Item;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

/** Client only. Only actual registry entries owned by this core get a credit. */
public final class CoreTooltips {
    private final Map<Item,String> entries=new IdentityHashMap<>();
    private static final String PREFIX="erul.guide.";

    public static void register() {
        CoreTooltips guide=new CoreTooltips();
        for(String id:new String[]{"test_item","test_item_fx","creative_crafting_test_module","mana_distributor","nac_dispatch"}) {
            Item item=GameRegistry.findItem(FixCoreMod.MODID,id);
            if(item!=null) guide.entries.put(item,id);
        }
        MinecraftForge.EVENT_BUS.register(guide);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void tooltip(ItemTooltipEvent event) {
        String id=entries.get(event.itemStack.func_77973_b());
        if(id!=null) describe(id,GuiScreen.func_146272_n(),event.toolTip);
    }
    private static String local(String key) { return StatCollector.func_74838_a(PREFIX+key); }
    private static void describe(String id,boolean shift,List<String> lines) {
        lines.add("§b"+local(id));
        if(shift) {
            for(String line:local(id+".help").split("[|]")) lines.add("§7"+line);
        } else lines.add("§7"+local("shift"));
        lines.add("§3「§b厄-瑞寰宇联结重工复合体§3」§7赞助");
    }
}

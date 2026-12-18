package com.erul.fixcore.halo;

import gregtech.api.enums.Materials;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.BaseMetaPipeEntity;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.util.GTModHandler;
import gregtech.api.util.GTUtility;
import gregtech.common.items.IDMetaTool01;
import gregtech.common.items.MetaGeneratedTool01;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/** Use the same GT tool IDs for the client grid and the server machine handlers. */
public final class GtTools {
    static ItemStack create(Ability tool) {
        IDMetaTool01 id;
        switch (tool) {
            case WRENCH: id=IDMetaTool01.WRENCH; break;
            case WIRE: id=IDMetaTool01.WIRECUTTER; break;
            case SCREWDRIVER: id=IDMetaTool01.SCREWDRIVER; break;
            case CROWBAR: id=IDMetaTool01.CROWBAR; break;
            case SOLDERING: id=IDMetaTool01.SOLDERING_IRON_LV; break;
            default: throw new IllegalArgumentException(tool.name());
        }
        MetaGeneratedTool01 items=MetaGeneratedTool01.INSTANCE;
        long[] electric=tool==Ability.SOLDERING ? new long[]{100000,32,1,-1} : null;
        ItemStack stack=items.getToolWithStats(id.ID,1,Materials.Steel,Materials.Steel,electric);
        if (electric!=null) items.setCharge(stack,electric[0]);
        return stack;
    }

    // Only the GT machine, pipe and cable tool lookups see the scoped stack.
    public static ItemStack current(InventoryPlayer inventory) {
        Halo.Session session=Halo.session(inventory.field_70458_d);
        return session!=null && session.activeTool!=null ? session.activeTool : inventory.func_70448_g();
    }

    public static boolean solder(EntityPlayer player) {
        Halo.Session session=Halo.session(player);
        if (session!=null && session.activeTool!=null && session.settings.gtTool()==Ability.SOLDERING) return true;
        return GTModHandler.consumeSolderingMaterial(player);
    }

    static boolean use(EntityPlayerMP player,Halo.Session session,int x,int y,int z,int side,
                       float fx,float fy,float fz,boolean sneak) {
        World world=player.field_70170_p;
        TileEntity tile=world.func_147438_o(x,y,z);
        Ability tool=session.settings.gtTool();
        if (tool==null || !session.settings.usable(tool,player)) return false;
        ItemStack stack=create(tool);
        ForgeDirection face=ForgeDirection.getOrientation(side);
        boolean wasSneaking=player.func_70093_af();
        try (HaloHand ignored=HaloHand.empty(player)) {
            // A quick Shift press can reach the server one tick apart from the click.
            if (wasSneaking!=sneak) player.func_70095_a(sneak);
            if (!(tile instanceof BaseMetaTileEntity || tile instanceof BaseMetaPipeEntity)) {
                return MetaGeneratedTool01.INSTANCE.onItemUseFirst(stack,player,world,x,y,z,side,fx,fy,fz);
            }
            IGregTechTileEntity gt=(IGregTechTileEntity)tile;
            if (gt.getTimer()<1 || !gt.func_70300_a(player)) return false;
            if (tile instanceof BaseMetaTileEntity && ((BaseMetaTileEntity)tile).privateAccess()
                    && !player.func_110124_au().equals(gt.getOwnerUuid())) return false;
            // GT otherwise lets a crowbar click fall through to the cover or machine GUI.
            if (tool==Ability.CROWBAR && (!sneak || !gt.hasCoverAtSide(face)
                    && !gt.hasCoverAtSide(GTUtility.determineWrenchingSide(face,fx,fy,fz)))) return false;
            session.activeTool=stack;
            return gt.onRightclick(player,face,fx,fy,fz);
        } finally {
            session.activeTool=null;
            if (wasSneaking!=sneak) player.func_70095_a(wasSneaking);
        }
    }
}

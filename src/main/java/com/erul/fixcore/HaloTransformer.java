package com.erul.fixcore;

import static org.objectweb.asm.Opcodes.*;

import makamys.mixingasm.api.MixinSafeTransformer;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;

/** Direct Halo integrations for GT, Forestry, Galacticraft and optional client overlays. */
@MixinSafeTransformer
public final class HaloTransformer implements IClassTransformer {
    private static final String PLAYER="Lnet/minecraft/entity/player/EntityPlayer;";
    private static final String LIVING="Lnet/minecraft/entity/EntityLivingBase;";
    private static final String INV="Lnet/minecraft/entity/player/InventoryPlayer;";
    private static final String STACK="Lnet/minecraft/item/ItemStack;";
    private static final String GT_OVERLAY="gregtech.client.BlockOverlayRenderer";
    private static final String GT_MACHINE="gregtech.api.metatileentity.BaseMetaTileEntity";
    private static final String GT_PIPE="gregtech.api.metatileentity.BaseMetaPipeEntity";
    private static final String GT_CABLE="gregtech.api.metatileentity.implementations.MTECable";
    private static final String GT_HANDLER="gregtech.api.util.GTModHandler";
    private static final String UI_SETTINGS="com.cleanroommc.modularui.screen.UISettings";
    private static final String HIGHLIGHT="Lnet/minecraftforge/client/event/DrawBlockHighlightEvent;";

    @Override public byte[] transform(String name,String target,byte[] bytes) {
        if (bytes==null || target==null || !matches(target) && !mayCheckContainer(target,bytes)) return bytes;
        ClassReader reader=new ClassReader(bytes);
        ClassNode node=new ClassNode();
        reader.accept(node,0);
        boolean changed=false;
        for (MethodNode method:node.methods) {
            if (target.equals(GT_OVERLAY) && method.name.equals("onDrawBlockHighlight")
                    && method.desc.equals("("+HIGHLIGHT+")V")) {
                InsnList call=new InsnList();
                call.add(new VarInsnNode(ALOAD,1));
                call.add(new MethodInsnNode(INVOKESTATIC,"com/erul/fixcore/halo/HaloClient","gtHighlight",
                    "("+HIGHLIGHT+")"+HIGHLIGHT,false));
                call.add(new VarInsnNode(ASTORE,1));
                method.instructions.insert(call);
                changed=true;
            }

            boolean gtClick=(target.equals(GT_MACHINE) || target.equals(GT_PIPE))
                && method.name.equals("onRightclick")
                && method.desc.equals("("+PLAYER+"Lnet/minecraftforge/common/util/ForgeDirection;FFF)Z");
            if (target.equals(GT_CABLE))
                gtClick=method.name.equals("consumeDurabilityForConnection")
                    || method.name.equals("onSolderingToolRightClick");
            boolean solder=(target.equals(GT_HANDLER) && method.name.equals("useSolderingIron"))
                || (target.equals(GT_CABLE) && method.name.equals("onSolderingToolRightClick"));
            boolean goggles=target.startsWith("thaumcraft.client.");
            boolean container = method.desc.equals("("+PLAYER+")Z") && (method.name.equals("func_70300_a")
                || method.name.equals("func_75145_c") || method.name.equals("isUseableByPlayer")
                || method.name.equals("canInteractWith"))
                || target.equals(UI_SETTINGS) && method.name.startsWith("lambda$canInteractWithinRange$");

            for (AbstractInsnNode instruction:method.instructions.toArray()) {
                if (instruction instanceof MethodInsnNode) {
                    MethodInsnNode call=(MethodInsnNode)instruction;
                    if (container && call.owner.equals("net/minecraft/entity/player/EntityPlayer")
                            && call.name.equals("func_70092_e") && call.desc.equals("(DDD)D")
                            && call.getOpcode()==INVOKEVIRTUAL) {
                        method.instructions.set(instruction,new MethodInsnNode(INVOKESTATIC,
                            "com/erul/fixcore/halo/HaloHooks","containerDistance","("+PLAYER+"DDD)D",false));
                        changed=true;
                    } else if (solder && call.owner.equals("gregtech/api/util/GTModHandler")
                            && call.name.equals("consumeSolderingMaterial") && call.desc.equals("("+PLAYER+")Z")) {
                        method.instructions.set(instruction,new MethodInsnNode(INVOKESTATIC,
                            "com/erul/fixcore/halo/GtTools","solder",call.desc,false));
                        changed=true;
                    } else if (gtClick && call.owner.equals("net/minecraft/entity/player/InventoryPlayer")
                            && call.name.equals("func_70448_g") && call.desc.equals("()"+STACK)) {
                        method.instructions.set(instruction,new MethodInsnNode(INVOKESTATIC,
                            "com/erul/fixcore/halo/GtTools","current","("+INV+")"+STACK,false));
                        changed=true;
                        gtClick=false;
                    } else if (goggles && call.owner.equals("net/minecraft/entity/player/InventoryPlayer")
                            && call.name.equals("func_70440_f") && call.desc.equals("(I)"+STACK)) {
                        method.instructions.set(instruction,new MethodInsnNode(INVOKESTATIC,
                            "com/erul/fixcore/halo/HaloHooks","goggles","("+INV+"I)"+STACK,false));
                        changed=true;
                    }
                } else if (instruction.getOpcode()==IRETURN || instruction.getOpcode()==FRETURN) {
                    InsnList filter=filter(target,method);
                    if (filter!=null) {
                        method.instructions.insertBefore(instruction,filter);
                        changed=true;
                    }
                }
            }
        }
        if (!changed) return bytes;
        ClassWriter writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    // Avoid parsing every tile and inventory in the pack. The distance method name is
    // an ASCII constant in the class file, even for containers supplied by other mods.
    private static boolean mayCheckContainer(String type, byte[] bytes) {
        if (type.startsWith("net.minecraft.")) return false;
        if (!type.contains("Container") && !type.contains("Tile") && !type.contains("Inventory")
                && !type.contains("Machine") && !type.contains("Gui")) return false;
        String name = "func_70092_e";
        for (int i=0; i<=bytes.length-name.length(); i++) {
            if (bytes[i]!='f') continue;
            int j=1;
            while (j<name.length() && bytes[i+j]==name.charAt(j)) j++;
            if (j==name.length()) return true;
        }
        return false;
    }

    private static boolean matches(String type) {
        return type.equals(GT_OVERLAY) || type.equals(GT_MACHINE) || type.equals(GT_PIPE)
            || type.equals(UI_SETTINGS)
            || type.equals(GT_CABLE) || type.equals(GT_HANDLER)
            || type.equals("gregtech.api.hazards.HazardProtection")
            || type.equals("micdoodle8.mods.galacticraft.core.util.OxygenUtil")
            || type.equals("forestry.apiculture.ArmorApiaristHelper")
            || type.equals("net.dries007.holoInventory.items.HoloGlasses")
            || type.equals("thaumcraft.common.items.wands.WandManager")
            || type.equals("thaumcraft.client.lib.RenderEventHandler")
            || type.equals("thaumcraft.client.renderers.tile.TileNodeRenderer");
    }

    private static InsnList filter(String type,MethodNode method) {
        InsnList code=new InsnList();
        code.add(new VarInsnNode(ALOAD,(method.access & ACC_STATIC)==0 ? 1 : 0));
        if (type.equals("gregtech.api.hazards.HazardProtection")
                && method.name.equals("isWearingFullHazmatAgainst")
                && method.desc.equals("("+LIVING+"Lgregtech/api/hazards/Hazard;)Z")) {
            code.add(new VarInsnNode(ALOAD,1));
            code.add(new MethodInsnNode(INVOKESTATIC,"com/erul/fixcore/halo/HaloHooks","hazard",
                "(Z"+LIVING+"Ljava/lang/Object;)Z",false));
        } else if (type.equals("forestry.apiculture.ArmorApiaristHelper") && method.name.equals("wearsItems")
                && method.desc.equals("("+LIVING+"Ljava/lang/String;Z)I")) {
            code.add(new MethodInsnNode(INVOKESTATIC,"com/erul/fixcore/halo/HaloHooks","bees",
                "(I"+LIVING+")I",false));
        } else if (type.equals("thaumcraft.common.items.wands.WandManager")
                && method.name.equals("getTotalVisDiscount")
                && method.desc.equals("("+PLAYER+"Lthaumcraft/api/aspects/Aspect;)F")) {
            code.add(new MethodInsnNode(INVOKESTATIC,"com/erul/fixcore/halo/HaloHooks","vis",
                "(F"+PLAYER+")F",false));
        } else {
            String key;
            if (type.endsWith(".HoloGlasses") && method.name.equals("shouldRender")
                    && method.desc.equals("("+PLAYER+")Z")) key="INVENTORY";
            else if (type.endsWith(".OxygenUtil") && method.name.equals("hasValidOxygenSetup")
                    && method.desc.equals("(Lnet/minecraft/entity/player/EntityPlayerMP;)Z")) key="SPACE";
            else return null;
            code.add(new LdcInsnNode(key));
            code.add(new MethodInsnNode(INVOKESTATIC,"com/erul/fixcore/halo/HaloHooks","passive",
                "(Z"+LIVING+"Ljava/lang/String;)Z",false));
        }
        return code;
    }
}

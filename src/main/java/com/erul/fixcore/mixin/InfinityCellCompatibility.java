package com.erul.fixcore.mixin;

import java.util.List;
import java.util.Set;
import net.minecraft.launchwrapper.Launch;
import org.spongepowered.asm.lib.Opcodes;
import org.spongepowered.asm.lib.Type;
import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.lib.tree.InsnNode;
import org.spongepowered.asm.lib.tree.MethodInsnNode;
import org.spongepowered.asm.lib.tree.MethodNode;
import org.spongepowered.asm.lib.tree.VarInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Infinity Cell 1.0.7 inherits four methods that Apeiron alpha0.0.8 injects into by name.
 * Restore the declared entry points before Mixin prepares those injections. Ordinary calls
 * still go through AE2's inherited implementations and retain their filtering behavior.
 */
public final class InfinityCellCompatibility implements IMixinConfigPlugin {
    static final String TARGET = "cn.dancingsnow.aeinfinitycell.ae.AbstractInfinityInventoryHandler";
    private static final String PARENT = "appeng/me/storage/CellInventoryHandler";
    private static final String STACK = "Lappeng/api/storage/data/IAEStack;";
    private static final String LIST = "Lappeng/api/storage/data/IItemList;";
    private static final String TRANSFER = "(" + STACK + "Lappeng/api/config/Actionable;"
        + "Lappeng/api/networking/security/BaseActionSource;)" + STACK;

    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.endsWith(".SuperAssemblyPatternSlotAccess")) {
            return Launch.classLoader.getResource("com/tenkeitech/machine/MTESuperCraftingInputME$PatternSlot.class") != null;
        }
        if (mixin.endsWith(".MixinSuperAssemblyLine")) {
            return Launch.classLoader.getResource("elinarcurios/machine/MTEHighTierAssemblyLine.class") != null
                && Launch.classLoader.getResource("com/tenkeitech/machine/MTESuperCraftingInputME$PatternSlot.class") != null
                && Launch.classLoader.getResource("com/tenkeitech/machine/MTESuperCraftingInputProxy.class") != null;
        }
        if (mixin.contains(".MixinCreativeCraft") || mixin.endsWith(".CreativeFastJobAccess")
            || mixin.endsWith(".MixinSavedRecipeNei") || mixin.endsWith(".MixinCraftingRecipeNei")
            || mixin.contains(".MixinInfusion")
            || mixin.endsWith(".MixinElinarMachineIdMigration")) {
            return Launch.classLoader.getResource(target.replace('.', '/') + ".class") != null;
        }
        if (GtnlStorageBusCompatibility.TARGET.equals(target)) {
            return GtnlStorageBusCompatibility.needsPatch();
        }
        if (TARGET.equals(target) || mixin.endsWith(".MixinPumpQueueParallel")
            || mixin.endsWith(".MixinGtnlRecipeChances")) {
            return Launch.classLoader.getResource("mixins.apeiron.json") != null;
        }
        if (mixin.endsWith(".MixinMultiblockTooltipBuilder")) {
            return Launch.classLoader.getResource("com/shenfnx/fissionevolved/MTEFissionReactor.class") != null;
        }
        return true;
    }
    @Override public void acceptTargets(Set<String> own, Set<String> other) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
        if (!TARGET.equals(target) || !PARENT.equals(node.superName)) {
            return;
        }
        declareForwarder(node, "injectItems", TRANSFER);
        declareForwarder(node, "extractItems", TRANSFER);
        declareForwarder(node, "getAvailableItems", "(" + LIST + "I)" + LIST);
        declareForwarder(node, "getAvailableItem", "(" + STACK + "I)" + STACK);
    }

    private static void declareForwarder(ClassNode node, String name, String descriptor) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(descriptor)) {
                return;
            }
        }
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int local = 1;
        for (Type arg : Type.getArgumentTypes(descriptor)) {
            method.instructions.add(new VarInsnNode(arg.getOpcode(Opcodes.ILOAD), local));
            local += arg.getSize();
        }
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, PARENT, name, descriptor, false));
        method.instructions.add(new InsnNode(Opcodes.ARETURN));
        method.maxStack = local;
        method.maxLocals = local;
        node.methods.add(method);
    }
}

package com.erul.fixcore.mixin;

import java.io.IOException;
import net.minecraft.launchwrapper.Launch;
import org.apache.logging.log4j.LogManager;
import org.spongepowered.asm.lib.ClassReader;
import org.spongepowered.asm.lib.tree.AbstractInsnNode;
import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.lib.tree.MethodInsnNode;
import org.spongepowered.asm.lib.tree.MethodNode;

final class GtnlStorageBusCompatibility {
    static final String TARGET = "com.science.gtnl.common.part.PartUniversalStorageBus";
    static final String HANDLER = "appeng/me/storage/StorageBusInventoryHandler";
    static final String LEGACY_ARGUMENTS = "(Lappeng/api/storage/IMEInventory;Lappeng/api/storage/data/IAEStackType;"
        + "Ljava/util/function/Supplier;";

    private GtnlStorageBusCompatibility() {}

    static boolean needsPatch() {
        try {
            ClassNode handler = readClass(HANDLER.replace('/', '.'), ClassReader.SKIP_CODE);
            ClassNode bus = readClass(TARGET, 0);
            if (handler == null || bus == null) return false;

            boolean hasTileTargetConstructor = false;
            for (MethodNode method : handler.methods) {
                if (!"<init>".equals(method.name)) continue;
                if ((LEGACY_ARGUMENTS + ")V").equals(method.desc)) return false;
                if ((LEGACY_ARGUMENTS + "Lappeng/util/target/TileTarget;)V").equals(method.desc)) {
                    hasTileTargetConstructor = true;
                }
            }
            if (!hasTileTargetConstructor) return false;

            for (MethodNode method : bus.methods) {
                if (!"refreshChannels".equals(method.name) || !"()V".equals(method.desc)) continue;
                for (AbstractInsnNode instruction : method.instructions) {
                    if (!(instruction instanceof MethodInsnNode)) continue;
                    MethodInsnNode call = (MethodInsnNode) instruction;
                    if (HANDLER.equals(call.owner) && "<init>".equals(call.name)
                        && (LEGACY_ARGUMENTS + ")V").equals(call.desc)) {
                        return true;
                    }
                }
            }
            return false;
        } catch (IOException failure) {
            LogManager.getLogger("erulfixcore").warn("Cannot inspect GTNL storage bus compatibility", failure);
            return false;
        }
    }

    private static ClassNode readClass(String name, int flags) throws IOException {
        byte[] bytes = Launch.classLoader.getClassBytes(name);
        if (bytes == null) return null;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, flags | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return node;
    }
}

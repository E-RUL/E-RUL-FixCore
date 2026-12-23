package com.erul.fixcore;

import static org.objectweb.asm.Opcodes.*;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import makamys.mixingasm.api.MixinSafeTransformer;
import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;
import org.apache.logging.log4j.LogManager;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.*;

/** Compose the two redirects on AE2's encoded-pattern slot, without rewriting the mod jars. */
@MixinSafeTransformer
public final class PatternEncodingTransformer implements IClassTransformer {
    private static final String MESS = "com.MessTech.common.mixin.late.MixinPatternEncoding_RecipeMap";
    private static final String TT = "com.tenkeitech.mixin.ae2.PatternEncodingModeMixin";
    private static final String STAMP = "com/MessTech/common/pattern/MachinePatternMetadata";
    private static final String STAMP_DESC = "(Lappeng/api/parts/IPatternTerminal;Lnet/minecraft/item/ItemStack;)V";

    @Override
    public byte[] transform(String name, String target, byte[] bytes) {
        if (bytes == null || (!MESS.equals(target) && !TT.equals(target))) return bytes;
        // Check both original handlers before changing either. New versions may have their own fix.
        if (!matches(MESS, "f8be980825c2b8e84957f64a8175693d6b8b4921eaa699ac54f5bff83785f664")
            || !matches(TT, "94f18a522eddf7177ddccd6ed53f1e91738be9d8bb8c5a19c091f4bde0aeb6be")) return bytes;

        ClassReader reader = new ClassReader(bytes);
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        if (MESS.equals(target)) {
            // This handler only stamps slot 1 and forwards the write. Leave slot 0 to AE2.
            if (!node.methods.removeIf(m -> "messtech$stamp".equals(m.name))) return bytes;
        } else {
            if (!addStamp(node)) return bytes;
        }
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        LogManager.getLogger("erulfixcore").info("AE2 pattern encoding compatibility applied to {}", target);
        return writer.toByteArray();
    }

    private static boolean addStamp(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!"tenkeitech$writeEncodedPattern".equals(method.name)) continue;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) insn;
                if (STAMP.equals(call.owner) && "stamp".equals(call.name)) return false;
                if (!"net/minecraft/inventory/IInventory".equals(call.owner)
                    || !"(ILnet/minecraft/item/ItemStack;)V".equals(call.desc)) continue;
                // TT may replace the stack for a resonating pattern. Stamp the actual final
                // argument on the operand stack, before the inventory fires its listeners.
                InsnList stamp = new InsnList();
                stamp.add(new InsnNode(DUP));
                stamp.add(new VarInsnNode(ALOAD, 3)); // IPatternTerminal
                stamp.add(new InsnNode(SWAP));
                stamp.add(new MethodInsnNode(INVOKESTATIC, STAMP, "stamp", STAMP_DESC, false));
                method.instructions.insertBefore(call, stamp);
                return true;
            }
        }
        return false;
    }

    private static boolean matches(String type, String expected) {
        try (InputStream in = Launch.classLoader.getResourceAsStream(type.replace('.', '/') + ".class")) {
            if (in == null) return false;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) != -1;) digest.update(buf, 0, n);
            return new java.math.BigInteger(expected, 16).equals(new java.math.BigInteger(1, digest.digest()));
        } catch (IOException | NoSuchAlgorithmException e) {
            LogManager.getLogger("erulfixcore").warn("Cannot verify pattern mixin " + type, e);
            return false;
        }
    }
}

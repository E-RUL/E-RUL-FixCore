package com.erul.fixcore;

import makamys.mixingasm.api.MixinSafeTransformer;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;

import org.apache.logging.log4j.LogManager;
import org.spongepowered.asm.lib.ClassReader;
import org.spongepowered.asm.lib.ClassWriter;
import org.spongepowered.asm.lib.tree.AnnotationNode;
import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.lib.tree.MethodNode;

/** Lets Apeiron own the shared Eye of Harmony redirect when both mods are present. */
@MixinSafeTransformer
public final class TenkeiEyeOfHarmonyTransformer implements IClassTransformer {
    private static final String TARGET = "com.tenkeitech.mixin.gt5u.EyeOfHarmonyMixin";
    private static final String HANDLER = "tenkeitech$appendSuperInputItems";
    private static final String HANDLER_DESCRIPTOR =
        "(Lgregtech/api/metatileentity/implementations/MTEHatchInputBus;)[Lnet/minecraft/item/ItemStack;";
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || !TARGET.equals(transformedName)
            || Launch.classLoader.getResource("mixins.apeiron.json") == null) {
            return bytes;
        }

        ClassReader reader = new ClassReader(bytes);
        ClassNode mixin = new ClassNode();
        reader.accept(mixin, 0);
        for (MethodNode method : mixin.methods) {
            if (!HANDLER.equals(method.name) || !HANDLER_DESCRIPTOR.equals(method.desc)
                || method.visibleAnnotations == null) {
                continue;
            }
            for (AnnotationNode annotation : method.visibleAnnotations) {
                if (REDIRECT.equals(annotation.desc) && annotation.values != null
                    && !annotation.values.contains("require")) {
                    annotation.visit("require", 0);
                    ClassWriter writer = new ClassWriter(reader, 0);
                    mixin.accept(writer);
                    LogManager.getLogger("erulfixcore").info("TenkeiTech Eye of Harmony redirect is optional with Apeiron");
                    return writer.toByteArray();
                }
            }
        }
        return bytes;
    }
}

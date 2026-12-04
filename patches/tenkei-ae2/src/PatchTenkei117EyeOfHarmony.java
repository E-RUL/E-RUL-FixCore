import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.ZipFile;
import org.spongepowered.asm.lib.ClassReader;
import org.spongepowered.asm.lib.ClassWriter;
import org.spongepowered.asm.lib.tree.AnnotationNode;
import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.lib.tree.MethodNode;

/** TenkeiTech 1.1.7 on B 2.9.2: allow Apeiron to own the shared EOH redirect. */
public final class PatchTenkei117EyeOfHarmony {
    private static final String ENTRY = "com/tenkeitech/mixin/gt5u/EyeOfHarmonyMixin.class";
    private static final String METHOD = "tenkeitech$appendSuperInputItems";
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";

    private static ClassNode parse(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static byte[] encode(ClassNode node) {
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static AnnotationNode redirect(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!method.name.equals(METHOD) || method.visibleAnnotations == null) {
                continue;
            }
            for (AnnotationNode annotation : method.visibleAnnotations) {
                if (annotation.desc.equals(REDIRECT)) {
                    return annotation;
                }
            }
        }
        throw new IllegalStateException("Expected Tenkei EOH redirect");
    }

    public static void main(String[] args) throws Exception {
        byte[] original;
        try (ZipFile jar = new ZipFile(args[0])) {
            original = jar.getInputStream(jar.getEntry(ENTRY)).readAllBytes();
        }
        ClassNode node = parse(original);
        AnnotationNode target = redirect(node);
        if (target.values.contains("require")) {
            throw new IllegalStateException("Expected inherited injector requirement");
        }
        target.values.add("require");
        target.values.add(0);
        byte[] patched = encode(node);
        ClassNode reloaded = parse(patched);
        AnnotationNode patchedRedirect = redirect(reloaded);
        int index = patchedRedirect.values.indexOf("require");
        if (index < 0 || !Integer.valueOf(0).equals(patchedRedirect.values.get(index + 1))) {
            throw new IllegalStateException("Expected optional redirect");
        }
        patchedRedirect.values.subList(index, index + 2).clear();
        if (!Arrays.equals(encode(parse(original)), encode(reloaded))) {
            throw new IllegalStateException("Unexpected bytecode changes");
        }
        Path output = Path.of(args[1]).resolve(ENTRY);
        Files.createDirectories(output.getParent());
        Files.write(output, patched);
        System.out.println("Tenkei EOH redirect softened, bytecode preserved");
    }
}

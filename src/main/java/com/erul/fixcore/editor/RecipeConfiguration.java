package com.erul.fixcore.editor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Identifies the recipe definitions shared by the two installations. */
public final class RecipeConfiguration {
    public static final int FINGERPRINT_BYTES = 32;
    private static final String[] FILES = {
        "erul-recipe-overrides.dat", "erul-infusion-overrides.dat", "erul-crafting-overrides.dat",
    };
    private static final String BIOLAB = "erul-biolab-guaranteed-outputs.flag";

    private RecipeConfiguration() {}

    public static byte[] fingerprint(Path folder) throws IOException {
        MessageDigest result = sha256();
        byte[] buffer = new byte[8192];
        for (String name : FILES) {
            Path file = folder.resolve(name);
            boolean present = Files.isRegularFile(file);
            result.update((byte) (present ? 1 : 0));
            if (!present) continue;
            MessageDigest contents = sha256();
            try (InputStream stream = Files.newInputStream(file)) {
                for (int size; (size = stream.read(buffer)) >= 0;) contents.update(buffer, 0, size);
            }
            result.update(contents.digest());
        }
        result.update((byte) (Files.isRegularFile(folder.resolve(BIOLAB)) ? 1 : 0));
        return result.digest();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}

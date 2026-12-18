package com.erul.fixcore.compat;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.util.StringTranslate;

/** Bridges GTNL's translation accessor on the dedicated server, where Forge loads its target early. */
public final class ServerTranslation {
    private ServerTranslation() {}

    public static String[] withoutEarlyAccessor(String[] mixins) {
        return Arrays.stream(mixins).filter(name -> !"minecraft.AccessorStringTranslate".equals(name))
            .toArray(String[]::new);
    }

    @SuppressWarnings("unchecked")
    public static Map<String, String> translations() {
        try {
            Class<StringTranslate> type = StringTranslate.class;
            Field instance = type.getDeclaredField("field_74817_a");
            Field values = type.getDeclaredField("field_74816_c");
            instance.setAccessible(true);
            values.setAccessible(true);
            return (Map<String, String>) values.get(instance.get(null));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot read the dedicated server language map", failure);
        }
    }
}

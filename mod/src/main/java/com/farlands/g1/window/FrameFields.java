package com.farlands.g1.window;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import sun.misc.Unsafe;

/** Cached access to frame-local Minecraft fields. */
public final class FrameFields {
    private static final Unsafe UNSAFE = loadUnsafe();
    private static final Set<Field> LOGGED = ConcurrentHashMap.newKeySet();
    private static final ClassValue<ConcurrentHashMap<String, Access>> FIELDS = new ClassValue<>() {
        @Override
        protected ConcurrentHashMap<String, Access> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };

    record Access(Field field, long offset) {}

    private FrameFields() {}

    public static Field findField(Class<?> type, String name) {
        return access(type, name).field();
    }

    static Access access(Class<?> type, String name) {
        return FIELDS.get(type).computeIfAbsent(name, key -> resolve(type, key));
    }

    private static Access resolve(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return new Access(field, offset(field));
            } catch (NoSuchFieldException ignored) {
                // Search the declaring superclass.
            }
        }
        throw new IllegalStateException("Missing frame field " + type.getName() + "." + name);
    }

    private static Unsafe loadUnsafe() {
        try {
            Field singleton = Unsafe.class.getDeclaredField("theUnsafe");
            singleton.setAccessible(true);
            return (Unsafe) singleton.get(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static long offset(Field field) {
        int modifiers = field.getModifiers();
        if (UNSAFE == null || Modifier.isStatic(modifiers) || !Modifier.isFinal(modifiers)) {
            return -1;
        }
        try {
            return UNSAFE.objectFieldOffset(field);
        } catch (RuntimeException | LinkageError unavailable) {
            return -1;
        }
    }

    public static void writeField(Object owner, Field field, Object value) throws IllegalAccessException {
        writeField(owner, access(field.getDeclaringClass(), field.getName()), value);
    }

    static void writeField(Object owner, Access access, Object value) throws IllegalAccessException {
        Field field = access.field();
        Class<?> type = field.getType();
        long offset = access.offset();
        if (offset >= 0 && field.getDeclaringClass().isInstance(owner)) {
            try {
                if (!type.isPrimitive() && (value == null || type.isInstance(value))) {
                    UNSAFE.putObject(owner, offset, value);
                    return;
                }
                if (type == int.class && value instanceof Integer integer) {
                    UNSAFE.putInt(owner, offset, integer);
                    return;
                }
                if (type == long.class && value instanceof Long number) {
                    UNSAFE.putLong(owner, offset, number);
                    return;
                }
                if (type == double.class && value instanceof Double number) {
                    UNSAFE.putDouble(owner, offset, number);
                    return;
                }
            } catch (RuntimeException | LinkageError unavailable) {
                // Try reflection if this runtime disallows the Unsafe write.
            }
        }
        field.set(owner, value);
    }

    public static void logSkip(Field field) {
        if (LOGGED.add(field)) {
            LogUtils.getLogger().warn("[Frame] skip field={}.{}", field.getDeclaringClass().getName(), field.getName());
        }
    }
}

package dev.backpackarena.core.content;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Чтение значений из разобранного YAML: чего нет — берётся по умолчанию, вместо не-раздела — пустой раздел. */
final class ConfigValues {

    private ConfigValues() {
    }

    /** Раздел с ключами-строками в порядке файла; не раздел — пусто. */
    @NotNull
    static Map<String, Object> map(@Nullable Object raw) {
        if (!(raw instanceof Map<?, ?> source)) return Map.of();

        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }

    @NotNull
    static Map<String, Object> section(@Nullable Map<String, Object> root, @NotNull String key) {
        return root == null ? Map.of() : map(root.get(key));
    }

    /** Файл, которого нет, читается как пустой. */
    @NotNull
    static Map<String, Object> orEmpty(@Nullable Map<String, Object> file) {
        return file == null ? Map.of() : file;
    }

    @SuppressWarnings("unchecked")
    @NotNull
    static List<Object> list(@Nullable Object raw) {
        return raw instanceof List<?> list ? (List<Object>) list : List.of();
    }

    @NotNull
    static List<String> strings(@Nullable Object raw) {
        List<String> result = new ArrayList<>();
        for (Object element : list(raw)) {
            result.add(String.valueOf(element));
        }
        return result;
    }

    @NotNull
    static List<Integer> integers(@Nullable Object raw) {
        List<Integer> result = new ArrayList<>();
        for (Object element : list(raw)) {
            result.add((int) num(element));
        }
        return result;
    }

    static double num(@Nullable Object raw) {
        if (raw instanceof Number number) return number.doubleValue();

        return Double.parseDouble(String.valueOf(raw));
    }

    static double num(@NotNull Map<String, Object> section, @NotNull String key, double fallback) {
        Object raw = section.get(key);
        return raw == null ? fallback : num(raw);
    }

    static int integer(@NotNull Map<String, Object> section, @NotNull String key, int fallback) {
        return (int) num(section, key, fallback);
    }

    @NotNull
    static String str(@NotNull Map<String, Object> section, @NotNull String key, @NotNull String fallback) {
        Object raw = section.get(key);
        return raw == null ? fallback : String.valueOf(raw);
    }

    static boolean bool(@NotNull Map<String, Object> section, @NotNull String key, boolean fallback) {
        Object raw = section.get(key);
        return raw == null ? fallback : Boolean.parseBoolean(String.valueOf(raw));
    }

    /** Значение перечисления без учёта регистра; неизвестное — IllegalArgumentException. */
    @NotNull
    static <E extends Enum<E>> E enumOf(@NotNull Class<E> type, @NotNull String name) {
        return Enum.valueOf(type, name.toUpperCase(Locale.ROOT));
    }
}

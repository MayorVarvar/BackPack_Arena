package dev.backpackarena.ui;

/** Название экрана для клиента и ссылка частей одной кнопки на её настоящий слот. */
public record MenuIdentity(String kind, String title) {
    public static final String MARKER = "backpackarena:menu/1/";
    public static final String CELL = "backpackarena:cell/1/";
}

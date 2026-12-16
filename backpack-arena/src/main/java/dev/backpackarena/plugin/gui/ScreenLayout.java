package dev.backpackarena.plugin.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Раскладка экрана во весь экран из ресурса плагина screen/*.json. Его пишет
 * tools/reference_screen/build_screen.py вместе со шрифтами и картинками пака, поэтому символы,
 * шрифты и ширины здесь всегда совпадают с тем, что нарисует клиент.
 *
 * Координаты — px GUI холста 640x360 (окно сундука в его центре); заголовок окна начинается на
 * {@link #titleX()}. Высота каждой строки зашита в её шрифт (ascent), здесь только x.
 */
final class ScreenLayout {

    private static final Logger LOG = Logger.getLogger("BackpackArena");
    private static final String BACKPACK_RESOURCE = "/screen/backpack.json";
    /** Буквы с пустотой под правым краем: следующая к ним подходит ближе. */
    private static final String OPEN_RIGHT = "ТГTYVWFfr";

    enum Align { LEFT, CENTER, RIGHT }

    /**
     * Лист букв: сдвиг курсора после каждого символа (px GUI) и ширина пробела.
     *
     * @param kern     сдвиг между соседними буквами (клиент ставит после каждой лишний 1 px)
     * @param kernChar символ-пробел шрифта строки с этим сдвигом; пусто — без сдвига
     */
    record Sheet(int space, @NotNull Map<Integer, Integer> widths, int kern, @NotNull String kernChar) {

        boolean has(int codePoint) {
            return codePoint == ' ' || widths.containsKey(codePoint);
        }

        int width(int codePoint) {
            return codePoint == ' ' ? space : widths.getOrDefault(codePoint, 0);
        }

        /** Ширина строки так, как её нарисует {@link #kerned}. */
        int width(@NotNull String text) {
            int[] cps = text.codePoints().toArray();
            int sum = 0;
            for (int i = 0; i < cps.length; i++) {
                sum += width(cps[i]) + kern * kerns(cps, i);
            }
            return sum;
        }

        /** Строка для шрифта: между соседними буквами — символ сдвига. */
        @NotNull
        String kerned(@NotNull String text) {
            int[] cps = text.codePoints().toArray();
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < cps.length; i++) {
                out.appendCodePoint(cps[i]);
                out.append(kernChar.repeat(kerns(cps, i)));
            }
            return out.toString();
        }

        /** Сколько сдвигов после буквы: между буквами один, после «открытых справа» (Т, Г…) — два. */
        int kerns(int[] cps, int i) {
            if (kernChar.isEmpty() || i + 1 >= cps.length || cps[i] == ' ' || cps[i + 1] == ' ') return 0;
            return OPEN_RIGHT.indexOf(cps[i]) >= 0 ? 2 : 1;
        }
    }

    /** Строка экрана: шрифт (в нём высота строки), лист букв, место и выравнивание, предельная ширина. */
    record Slot(@NotNull Key font, @NotNull Sheet sheet, double x, @NotNull Align align, int maxWidth) {
    }

    /**
     * Полоска: заливка набирается сегментами-степенями двойки (ширина → символ).
     *
     * @param track подложка во всю ширину; пусто — подложка нарисована на фоне
     */
    record Bar(@NotNull Key font, int x, int width, @NotNull NavigableMap<Integer, String> segments,
               @NotNull String track, @NotNull Map<String, Integer> advances) {

        int advance(@NotNull String glyph) {
            return advances.getOrDefault(glyph, 0);
        }
    }

    /** Значки реликвий: x клеток, символ по id реликвии (без своей картинки — общий значок). */
    record Relics(@NotNull Key font, @NotNull List<Integer> cells, @NotNull Map<String, String> chars,
                  @NotNull String fallback, @NotNull Map<String, Integer> advances) {

        @NotNull
        String glyph(@NotNull String relicId) {
            return chars.getOrDefault(relicId, fallback);
        }

        int advance(@NotNull String glyph) {
            return advances.getOrDefault(glyph, 0);
        }
    }

    /**
     * Рамка вокруг слота окна (выбранная карточка): по шрифту на ряд, x левого края у колонки 0 и шаг.
     *
     * @param rows шрифт рамки для каждого ряда, сверху вниз
     */
    record Mark(int x, int step, @NotNull String glyph, int advance, @NotNull List<Key> rows) {

        Mark {
            Objects.requireNonNull(glyph, "glyph");
            rows = List.copyOf(rows);
        }
    }

    /** Окно сундука на холсте, px GUI. */
    record Window(int x, int y, int width, int height) {
    }

    /**
     * Кнопка полосы сверху.
     *
     * @param id     как {@link Controls.Control}
     * @param glyphs глиф плашки на каждое состояние (normal, active, ready)
     * @param label  строка экрана для подписи; пусто — кнопка со значком
     */
    record Button(@NotNull String id, int x, int width, @NotNull Map<String, String> glyphs, int advance,
                  @NotNull String label) {

        static final String NORMAL = "normal";

        Button {
            Objects.requireNonNull(id, "id");
            glyphs = Map.copyOf(glyphs);
            if (!glyphs.containsKey(NORMAL)) throw new IllegalArgumentException("у кнопки " + id + " нет вида normal");
            Objects.requireNonNull(label, "label");
        }

        /** Глиф состояния; состояния без своей картинки рисуются обычной плашкой. */
        @NotNull
        String glyph(@NotNull String state) {
            return glyphs.getOrDefault(state, glyphs.get(NORMAL));
        }
    }

    /**
     * Полоса кнопок над окном и крышка ряда хотбара — для игроков с клиентским модом ({@link TopBar}).
     *
     * @param y           верх плашек, px GUI холста
     * @param cover       глифы картинки ряда хотбара без клеток (шрифт {@code coverFont}), с x {@code coverX}
     */
    record ButtonBar(@NotNull Key font, int y, int height, @NotNull List<Button> buttons, @NotNull Key coverFont,
                     int coverX, @NotNull String cover, int coverAdvance, @NotNull Window window) {

        ButtonBar {
            buttons = List.copyOf(buttons);
        }
    }

    /**
     * Крышка свёрнутого хранилища (игрокам с модом): кадры сдвига от полоски до целой крышки, стрелка ярлыка
     * «Хранилище» и места зон мода — ярлык и сама крышка (px GUI холста).
     *
     * @param frames кадры с x {@code x}: нижние части крышки растущей высоты, последний — крышка целиком
     */
    record Lid(@NotNull Key font, int x, @NotNull List<Frame> frames, int arrowX, @NotNull String up,
               @NotNull String down, int arrowAdvance, @NotNull Area tab, @NotNull Area area) {

        Lid {
            frames = List.copyOf(frames);
            if (frames.isEmpty()) throw new IllegalArgumentException("у крышки хранилища нет кадров");
        }
    }

    record Frame(@NotNull String glyphs, int advance) {
    }

    record Area(int x, int y, int width, int height) {
    }

    private final int titleX;
    private final Key spaceFont;
    private final Map<Integer, String> spaces;
    private final Key backgroundFont;
    private final Map<String, String> variants;
    private final Map<String, Slot> slots;
    private final Map<String, Bar> bars;
    private final Relics relics;
    @Nullable
    private final ButtonBar buttonBar;
    private final Map<String, Mark> marks;
    @Nullable
    private final Lid lid;

    private ScreenLayout(int titleX, Key spaceFont, Map<Integer, String> spaces, Key backgroundFont,
                         Map<String, String> variants, Map<String, Slot> slots, Map<String, Bar> bars, Relics relics,
                         @Nullable ButtonBar buttonBar, Map<String, Mark> marks, @Nullable Lid lid) {
        this.titleX = titleX;
        this.spaceFont = spaceFont;
        this.spaces = spaces;
        this.backgroundFont = backgroundFont;
        this.variants = variants;
        this.slots = slots;
        this.bars = bars;
        this.relics = relics;
        this.buttonBar = buttonBar;
        this.marks = marks;
        this.lid = lid;
    }

    /** Экран рюкзака; пусто, если ресурса нет или он испорчен — тогда меню берёт обычный заголовок. */
    @NotNull
    static Optional<ScreenLayout> backpack() {
        return Holder.BACKPACK;
    }

    /** Ленивая загрузка: раскладка читается один раз при первом открытии рюкзака. */
    private static final class Holder {
        private static final Optional<ScreenLayout> BACKPACK = read(BACKPACK_RESOURCE);
    }

    @NotNull
    private static Optional<ScreenLayout> read(String resource) {
        try (InputStream in = ScreenLayout.class.getResourceAsStream(resource)) {
            if (in == null) {
                LOG.warning("Нет раскладки экрана " + resource + " — рюкзак откроется с обычным фоном");
                return Optional.empty();
            }
            return Optional.of(load(in));
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Раскладка экрана " + resource + " не читается — рюкзак откроется с обычным фоном", e);
            return Optional.empty();
        }
    }

    @NotNull
    static ScreenLayout load(@NotNull InputStream in) throws IOException {
        Objects.requireNonNull(in, "in");
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            Map<Integer, String> spaces = new HashMap<>();
            root.getAsJsonObject("space").entrySet()
                    .forEach(e -> spaces.put(Integer.parseInt(e.getKey()), e.getValue().getAsString()));

            JsonObject background = root.getAsJsonObject("background");
            Map<String, String> variants = strings(background.getAsJsonObject("variants"));

            Map<String, Sheet> sheets = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("sheets").entrySet()) {
                JsonObject sheet = e.getValue().getAsJsonObject();
                Map<Integer, Integer> widths = new HashMap<>();
                sheet.getAsJsonObject("widths").entrySet()
                        .forEach(w -> widths.put(w.getKey().codePointAt(0), w.getValue().getAsInt()));
                sheets.put(e.getKey(), new Sheet(sheet.get("space").getAsInt(), Map.copyOf(widths),
                        sheet.has("kern") ? sheet.get("kern").getAsInt() : 0,
                        sheet.has("kernChar") ? sheet.get("kernChar").getAsString() : ""));
            }

            Map<String, Slot> slots = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("slots").entrySet()) {
                JsonObject slot = e.getValue().getAsJsonObject();
                Sheet sheet = Objects.requireNonNull(sheets.get(slot.get("sheet").getAsString()),
                        "нет листа букв для строки " + e.getKey());
                slots.put(e.getKey(), new Slot(key(slot.get("font")), sheet, slot.get("x").getAsDouble(),
                        Align.valueOf(slot.get("align").getAsString().toUpperCase(Locale.ROOT)),
                        slot.get("maxWidth").getAsInt()));
            }

            Map<String, Bar> bars = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("bars").entrySet()) {
                JsonObject bar = e.getValue().getAsJsonObject();
                NavigableMap<Integer, String> segments = new TreeMap<>();
                bar.getAsJsonObject("chars").entrySet()
                        .forEach(c -> segments.put(Integer.parseInt(c.getKey()), c.getValue().getAsString()));
                String track = bar.has("track") ? bar.get("track").getAsString() : "";
                bars.put(e.getKey(), new Bar(key(bar.get("font")), bar.get("x").getAsInt(), bar.get("width").getAsInt(),
                        Collections.unmodifiableNavigableMap(segments), track, ints(bar.getAsJsonObject("advances"))));
            }

            JsonObject relic = root.getAsJsonObject("relics");
            List<Integer> cells = new ArrayList<>();
            for (JsonElement cell : relic.getAsJsonArray("cells")) {
                cells.add(cell.getAsInt());
            }
            Relics relics = new Relics(key(relic.get("font")), List.copyOf(cells), strings(relic.getAsJsonObject("chars")),
                    relic.get("fallback").getAsString(), ints(relic.getAsJsonObject("advances")));

            ButtonBar buttonBar = root.has("buttons") && root.has("cover") && root.has("window") ? buttonBar(root) : null;
            if (buttonBar != null) {
                for (Button button : buttonBar.buttons()) {
                    if (!button.label().isEmpty() && !slots.containsKey(button.label())) {
                        throw new IllegalArgumentException("нет строки подписи кнопки " + button.id());
                    }
                }
            }

            Map<String, Mark> marks = new HashMap<>();
            if (root.has("marks")) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("marks").entrySet()) {
                    JsonObject mark = e.getValue().getAsJsonObject();
                    List<Key> rows = new ArrayList<>();
                    mark.getAsJsonArray("rows").forEach(font -> rows.add(key(font)));
                    marks.put(e.getKey(), new Mark(mark.get("x").getAsInt(), mark.get("step").getAsInt(),
                            mark.get("glyph").getAsString(), mark.get("advance").getAsInt(), rows));
                }
            }

            Lid lid = root.has("storage") ? lid(root.getAsJsonObject("storage")) : null;
            return new ScreenLayout(root.get("titleX").getAsInt(), key(root.get("spaceFont")), Map.copyOf(spaces),
                    key(background.get("font")), variants, Map.copyOf(slots), Map.copyOf(bars), relics, buttonBar,
                    Map.copyOf(marks), lid);
        }
    }

    private static Lid lid(JsonObject storage) {
        List<Frame> frames = new ArrayList<>();
        for (JsonElement element : storage.getAsJsonArray("frames")) {
            JsonObject frame = element.getAsJsonObject();
            frames.add(new Frame(frame.get("glyphs").getAsString(), frame.get("advance").getAsInt()));
        }
        return new Lid(key(storage.get("font")), storage.get("x").getAsInt(), frames, storage.get("arrowX").getAsInt(),
                storage.get("up").getAsString(), storage.get("down").getAsString(),
                storage.get("arrowAdvance").getAsInt(), area(storage.getAsJsonArray("tab")),
                area(storage.getAsJsonArray("lid")));
    }

    private static Area area(com.google.gson.JsonArray xywh) {
        return new Area(xywh.get(0).getAsInt(), xywh.get(1).getAsInt(), xywh.get(2).getAsInt(), xywh.get(3).getAsInt());
    }

    private static ButtonBar buttonBar(JsonObject root) {
        JsonObject buttons = root.getAsJsonObject("buttons");
        List<Button> list = new ArrayList<>();
        for (JsonElement element : buttons.getAsJsonArray("list")) {
            JsonObject button = element.getAsJsonObject();
            list.add(new Button(button.get("id").getAsString(), button.get("x").getAsInt(), button.get("width").getAsInt(),
                    strings(button.getAsJsonObject("glyphs")), button.get("advance").getAsInt(),
                    button.has("label") ? button.get("label").getAsString() : ""));
        }
        JsonObject cover = root.getAsJsonObject("cover");
        JsonObject window = root.getAsJsonObject("window");
        return new ButtonBar(key(buttons.get("font")), buttons.get("y").getAsInt(), buttons.get("height").getAsInt(), list,
                key(cover.get("font")), cover.get("x").getAsInt(), cover.get("glyphs").getAsString(),
                cover.get("advance").getAsInt(), new Window(window.get("x").getAsInt(), window.get("y").getAsInt(),
                window.get("width").getAsInt(), window.get("height").getAsInt()));
    }

    private static Key key(JsonElement value) {
        return Key.key(value.getAsString());
    }

    private static Map<String, String> strings(JsonObject object) {
        Map<String, String> out = new HashMap<>();
        object.entrySet().forEach(e -> out.put(e.getKey(), e.getValue().getAsString()));
        return Map.copyOf(out);
    }

    private static Map<String, Integer> ints(JsonObject object) {
        Map<String, Integer> out = new HashMap<>();
        if (object != null) object.entrySet().forEach(e -> out.put(e.getKey(), e.getValue().getAsInt()));
        return Map.copyOf(out);
    }

    int titleX() {
        return titleX;
    }

    @NotNull
    Key spaceFont() {
        return spaceFont;
    }

    @NotNull
    Key backgroundFont() {
        return backgroundFont;
    }

    boolean hasVariant(@NotNull String variant) {
        return variants.containsKey(variant);
    }

    /** Строка фона: от места заголовка к левому краю холста, плитки, обратно к месту заголовка. */
    @NotNull
    String background(@NotNull String variant) {
        String glyphs = variants.get(variant);
        if (glyphs == null) throw new IllegalArgumentException("Нет варианта фона: " + variant);
        return glyphs;
    }

    boolean hasSlot(@NotNull String name) {
        return slots.containsKey(name);
    }

    @NotNull
    Slot slot(@NotNull String name) {
        Slot slot = slots.get(name);
        if (slot == null) throw new IllegalArgumentException("Нет строки экрана: " + name);
        return slot;
    }

    @NotNull
    Bar bar(@NotNull String name) {
        Bar bar = bars.get(name);
        if (bar == null) throw new IllegalArgumentException("Нет полоски экрана: " + name);
        return bar;
    }

    @NotNull
    Relics relics() {
        return relics;
    }

    /** Рамка {@code name}; пусто — в раскладке её нет. */
    @NotNull
    Optional<Mark> mark(@NotNull String name) {
        return Optional.ofNullable(marks.get(name));
    }

    /** Полоса кнопок сверху; пусто — в раскладке её нет. */
    @NotNull
    Optional<ButtonBar> buttonBar() {
        return Optional.ofNullable(buttonBar);
    }

    /** Крышка хранилища; пусто — в раскладке её нет (хранилище тогда не сворачивается). */
    @NotNull
    Optional<Lid> lid() {
        return Optional.ofNullable(lid);
    }

    /** Символы-пробелы шрифта {@link #spaceFont()}, сдвигающие курсор на {@code dx} px GUI. */
    @NotNull
    String spaces(int dx) {
        StringBuilder out = new StringBuilder();
        int sign = dx < 0 ? -1 : 1;
        int left = Math.abs(dx);
        for (int step = 512; step >= 1; step >>= 1) {
            String glyph = spaces.get(sign * step);
            if (glyph == null) continue;
            while (left >= step) {
                out.append(glyph);
                left -= step;
            }
        }
        if (left != 0) throw new IllegalStateException("Нет пробела на " + sign * left + " px");
        return out.toString();
    }
}

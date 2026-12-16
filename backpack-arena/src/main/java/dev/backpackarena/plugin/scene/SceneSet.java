package dev.backpackarena.plugin.scene;

import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Декорации экрана боя в стиле текущей арены игрока (arenas.yml): пол с кругом арены, стена-задник,
 * реквизит по бокам, невидимый свет (бой идёт и ночью) и невидимая стена по краю пола. Координаты —
 * от начала слота: y = 0 — уровень ног героев (пол на y = −1), герои стоят у (0.5 ± 2, 0.5), игрок
 * между боями ходит по полу, камера боя — над точкой появления (0.5, 7.5) и смотрит на −Z. Сцена
 * симметрична относительно x = 0.5: блок x отражается в −x. Блоки — строки состояний
 * ("lantern[hanging=false]"), поэтому раскладку проверяют тесты без сервера.
 */
public final class SceneSet {

    /** Куда кладётся блок: в мир или, в тестах, в таблицу. Позже поставленный блок заменяет прежний. */
    public interface Sink {
        void set(int x, int y, int z, String block);
    }

    /** Область сцены: перед постройкой очищается. */
    public static final int MIN_X = -30;
    public static final int MAX_X = 30;
    public static final int MIN_Y = -1;
    public static final int MAX_Y = 16;
    public static final int MIN_Z = -18;
    public static final int MAX_Z = 12;

    /** Пол арены, по которому игрок ходит между боями; вокруг — невидимая стена до {@link #MAX_Y}. */
    public static final int FLOOR_MIN_X = -28;
    public static final int FLOOR_MAX_X = 28;
    public static final int FLOOR_MIN_Z = -16;
    public static final int FLOOR_MAX_Z = 10;

    /** Где игрок появляется между боями: на полу перед ареной, лицом к ней (на −Z). */
    public static final double SPAWN_X = 0.5;
    public static final double SPAWN_Y = 0;
    public static final double SPAWN_Z = 7.5;
    /** Камера боя — над точкой появления, на блок выше глаз стоящего игрока; смотрит на −Z и чуть вниз. */
    public static final double CAMERA_Y = 2.62;
    public static final float CAMERA_YAW = 180;
    public static final float CAMERA_PITCH = 13.8f;
    /** Середина арены — между героями. */
    public static final double CENTER_X = 0.5;
    public static final double CENTER_Z = 0.5;

    private static final String DEFAULT_ARENA = "training";
    private static final String LIGHT = "light[level=15]";
    private static final String BARRIER = "barrier";
    private static final int LEFT = -1;
    private static final int RIGHT = 1;

    private SceneSet() {
    }

    /** Раскладывает декорации арены {@code arena} (id из arenas.yml; неизвестная — тренировочная). */
    public static void layout(@Nullable String arena, @NotNull Sink sink) {
        Objects.requireNonNull(sink, "sink");
        String id = arena == null ? DEFAULT_ARENA : arena;
        SceneCanvas canvas = new SceneCanvas(sink);
        SceneTheme theme = SceneTheme.of(id);
        SceneBackdrop backdrop = new SceneBackdrop(canvas, theme);
        SceneProps props = new SceneProps(id, canvas, theme);

        backdrop.floor();
        backdrop.wall();
        props.scatter();
        props.pillars();
        props.props(LEFT);
        props.props(RIGHT);
        lights(canvas);
        border(canvas);
    }

    /** Ноги игрока (от начала слота) над полом арены. За краем или ниже пола — нет. */
    public static boolean walkable(double x, double y, double z) {
        return x >= FLOOR_MIN_X && x < FLOOR_MAX_X + 1 && z >= FLOOR_MIN_Z && z < FLOOR_MAX_Z + 1 && y >= MIN_Y;
    }

    /** Невидимые источники света над ареной и у реквизита: ночью сцену видно. */
    private static void lights(SceneCanvas canvas) {
        int[][] at = {{-6, 4, 3}, {6, 4, 3}, {0, 5, -4}, {0, 4, 6}, {-13, 4, -6}, {13, 4, -6},
                {-21, 5, -9}, {21, 5, -9}, {-6, 5, -11}, {6, 5, -11}};
        for (int[] p : at) {
            if (!canvas.isUsed(p[0], p[1], p[2])) {
                canvas.put(p[0], p[1], p[2], LIGHT);
            }
        }
    }

    /** Невидимая стена вокруг пола: по арене можно ходить, но не упасть в пустоту и не перепрыгнуть с реквизита. */
    private static void border(SceneCanvas canvas) {
        for (int y = 0; y <= MAX_Y; y++) {
            for (int x = FLOOR_MIN_X - 1; x <= FLOOR_MAX_X + 1; x++) {
                canvas.put(x, y, FLOOR_MIN_Z - 1, BARRIER);
                canvas.put(x, y, FLOOR_MAX_Z + 1, BARRIER);
            }
            for (int z = FLOOR_MIN_Z; z <= FLOOR_MAX_Z; z++) {
                canvas.put(FLOOR_MIN_X - 1, y, z, BARRIER);
                canvas.put(FLOOR_MAX_X + 1, y, z, BARRIER);
            }
        }
    }
}

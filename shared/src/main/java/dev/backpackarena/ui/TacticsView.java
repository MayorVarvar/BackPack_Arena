package dev.backpackarena.ui;

import java.util.List;

/** Только представление. Правила, запас выносливости и предлагаемая пара вариантов вычисляются сервером. */
public record TacticsView(String kind, int round, String title, String subtitle, List<Card> cards,
                          List<Row> rows, List<Double> levels, double capacity, int page, int pages,
                          int failures, double firstFail, double firstMissing) {
    public static final String MARKER = "ba:plan:1:";
    public static final int PAGE_SIZE = 5, LEFT = 20, RIGHT = 24, BACK = 45, RESET = 47,
            PREVIOUS = 48, NEXT = 50, START = 53;
    public record Card(String icon, String name, String detail, String effect, String reward) {}
    public record Point(double time, double missing) {}
    public record Row(String icon, String name, String cell, int steps, String first, List<Point> events) {}
}

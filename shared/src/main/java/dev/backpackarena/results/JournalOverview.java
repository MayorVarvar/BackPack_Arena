package dev.backpackarena.results;

import java.util.List;

public record JournalOverview(int round, String outcome, String duration, String mine, String enemy,
                              List<Row> rows) {
    public static final String MARKER = "backpackarena:journal/1/";
    public static final String SOURCE = "journal:source/";
    public static final String MINE = "journal:mine", ENEMY = "journal:enemy", END = "journal:end";
    public record Row(String label, String mine, String enemy, String hint) {}
}

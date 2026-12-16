package dev.backpackarena.results;

public record RunSummary(String hero, String mode, int rounds, int wins, int losses) {
    public static final String MARKER = "backpackarena:run/1/";
}

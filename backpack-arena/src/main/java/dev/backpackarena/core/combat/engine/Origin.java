package dev.backpackarena.core.combat.engine;

/** Откуда сработал эффект: начало боя и удар сводятся в одну строку журнала, таймер и защита — свои строки. */
enum Origin {
    START(true),
    TIMER(false),
    HIT(true),
    ATTACKED(false);

    private final boolean quiet;

    Origin(boolean quiet) {
        this.quiet = quiet;
    }

    /** Эффект уже виден в сводной строке начала боя или в строке удара: отдельной строкой не идёт. */
    boolean quiet() {
        return quiet;
    }
}

package dev.backpackarena.results;

import java.util.List;

/** Канал передаёт снимок обеих сторон; пустое сообщение закрывает панели. */
public record BattleHudState(Side left, Side right) {
    public static final String CHANNEL = "backpackarena:battle_hud_v1";
    public static final int EVENT_COUNT = 3;

    public record Item(String icon, String material, List<Integer> cells, String signal) {}
    public record Backpack(List<Integer> cells, List<Item> items, String caption) {}

    public record Side(String hero, String portrait, String player, double health, double maxHealth, double armor,
                       double stamina, double maxStamina, double mana, double maxMana,
                       String buffs, String debuffs, List<String> events, Backpack backpack) {
        public Side(String hero, String portrait, String player, double health, double maxHealth, double armor,
                    double stamina, double maxStamina, double mana, double maxMana,
                    String buffs, String debuffs, List<String> events) {
            this(hero, portrait, player, health, maxHealth, armor, stamina, maxStamina, mana, maxMana,
                    buffs, debuffs, events, null);
        }
    }
}

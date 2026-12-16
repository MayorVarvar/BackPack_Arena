package dev.backpackarena.core.meta;

import java.util.List;

/**
 * Арена из arenas.yml: открывается при {@code trophies} кубках и открывает свои предметы.
 *
 * @param shortName   подпись на плитке экрана «Арены»
 * @param rewardChest сундук за открытие арены (null — без награды)
 */
public record ArenaDef(String id, String name, String shortName, int trophies, String rewardChest, List<String> items) {

    public ArenaDef {
        items = List.copyOf(items);
    }
}

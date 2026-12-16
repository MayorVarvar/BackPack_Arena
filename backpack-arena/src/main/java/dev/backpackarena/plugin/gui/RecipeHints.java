package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.RecipeDef;
import dev.backpackarena.core.run.RunDecisions;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Индикаторы рецептов из ТЗ на карточке предмета: «●» перед названием и строка рецепта.
 * Белый — предмет может войти в рецепт, жёлтый — часть рецепта уже есть, зелёный — рецепт готов.
 */
public final class RecipeHints {

    public static final TextColor WHITE = TextColor.color(0xFFFFFF);
    public static final TextColor YELLOW = TextColor.color(0xFFE45C);
    public static final TextColor GREEN = TextColor.color(0x3DDC84);

    private RecipeHints() {
    }

    public static TextColor color(CraftingEngine.HintLevel level) {
        return switch (level) {
            case POSSIBLE -> WHITE;
            case PARTIAL -> YELLOW;
            case READY -> GREEN;
        };
    }

    /** «Железный меч + Алмаз → Алмазный меч». */
    public static String formula(GameContent content, RecipeDef recipe) {
        return recipe.ingredients().stream().map(id -> name(content, id)).collect(Collectors.joining(" + "))
                + " → " + resultName(content, recipe, false);
    }

    static String resultName(GameContent content, RecipeDef recipe, boolean shortTitle) {
        String normal = name(content, recipe.result());
        if (!RunDecisions.hasShieldChoice(content, recipe)) return normal;
        return shortTitle ? "Щит на выбор" : normal + " или " + name(content, "reinforced_shield");
    }

    private static String name(GameContent content, String id) {
        ItemDef def = content.items().get(id);
        return def != null ? def.name() : id;
    }

    /** Добавляет индикатор к карточке предмета; null — предмет не входит в рецепты. */
    public static ItemStack apply(ItemStack stack, GameContent content, CraftingEngine.Hint hint) {
        if (hint == null) return stack;
        TextColor color = color(hint.level());
        ItemMeta meta = stack.getItemMeta();
        Component name = meta.displayName();
        meta.displayName(Msg.plain("● ", color).append(name != null ? name : Component.empty()));
        List<Component> lore = meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
        String formula = formula(content, hint.recipe());
        switch (hint.level()) {
            case READY -> {
                lore.add(Msg.plain("● Рецепт готов: " + formula, color));
                lore.add(Msg.plain("  Объединится после боя (или ускоренный крафт)", Palette.MUTED));
                meta.setEnchantmentGlintOverride(true);
            }
            case PARTIAL -> {
                lore.add(Msg.plain("● Рецепт: " + formula, color));
                lore.add(Msg.plain(hint.missing().isEmpty()
                        ? "  Всё есть — положите в рюкзак рядом, касаясь сторонами"
                        : "  Не хватает: " + hint.missing().stream().map(id -> name(content, id))
                        .collect(Collectors.joining(", ")), Palette.MUTED));
            }
            case POSSIBLE -> lore.add(Msg.plain("● Входит в рецепт: " + formula, color));
        }
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }
}

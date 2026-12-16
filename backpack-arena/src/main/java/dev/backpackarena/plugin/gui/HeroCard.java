package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.progression.ProgressionConfig;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Карточка героя в меню выбора: портрет, уровень с бонусами и полоски характеристик. */
final class HeroCard {

    private HeroCard() {
    }

    /** Доля опыта до следующего уровня героя; на максимальном уровне — 1. */
    static double progress(PlayerProfile profile, HeroDef h, ProgressionConfig prog) {
        int xp = profile.heroXp(h.id());
        int level = prog.heroLevel(xp);
        if (level >= prog.maxHeroLevel()) return 1;
        int from = prog.xpForLevel(level);
        return (double) (xp - from) / Math.max(1, prog.xpForLevel(level + 1) - from);
    }

    /** Уровень героя: полоска опыта, полученные бонусы и следующий бонус. */
    static ItemStack level(PlayerProfile profile, HeroDef h, ProgressionConfig prog) {
        int xp = profile.heroXp(h.id());
        int level = prog.heroLevel(xp);
        boolean max = level >= prog.maxHeroLevel();
        int from = prog.xpForLevel(level);
        int to = prog.xpForLevel(level + 1);
        ItemStack stack = new ItemStack(Material.EXPERIENCE_BOTTLE);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain("Уровень героя " + level + (max ? " · максимум" : ""), Palette.GOLD)
                .decoration(TextDecoration.BOLD, true));
        List<Component> lore = new ArrayList<>();
        if (!max) {
            lore.add(Palette.bar(xp - from, to - from, 20, Palette.LIME));
            lore.add(Msg.plain((xp - from) + " / " + (to - from) + " опыта до " + (level + 1) + " уровня", Palette.SOFT));
        }
        for (ProgressionConfig.HeroLevel l : prog.heroLevels()) {
            if (l.text().isEmpty()) continue;
            boolean got = l.level() <= level;
            String text = l.mastery() && !h.mastery().isEmpty()
                    ? l.text() + ": " + h.mastery().get(0).describe() : l.text();
            lore.add(Msg.plain((got ? "✔ " : "· ") + "Ур. " + l.level() + " — " + text, got ? Palette.LIME : Palette.MUTED));
        }
        lore.add(Msg.plain("Опыт героя — как опыт аккаунта за матчи этим героем", Palette.MUTED));
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    /** Портрет: имя, роль, описание и стартовый набор. */
    static ItemStack portrait(GameContent content, HeroDef h, TextColor accent) {
        ItemStack stack = ItemCards.heroIcon(h);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain(h.name().toUpperCase(Locale.ROOT), accent).decoration(TextDecoration.BOLD, true));
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.plain(h.title(), accent));
        lore.add(Msg.plain(h.description(), Palette.SOFT));
        List<String> kit = new ArrayList<>();
        h.startingBags().forEach(id -> kit.add(content.item(id).name()));
        h.startingItems().forEach(id -> kit.add(content.item(id).name()));
        if (!kit.isEmpty()) {
            lore.add(Msg.plain("Стартовый набор: " + String.join(", ", kit), Palette.MUTED));
        }
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    static ItemStack stat(Material icon, String label, double value, double max, TextColor color, String text) {
        ItemStack stack = new ItemStack(icon);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain(label + "  ", Palette.SOFT).append(Palette.bar(value, max, 10, color))
                .append(Msg.plain("  " + text, Palette.TEXT)));
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    static String fmt(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v);
    }
}

package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.model.GiftDef;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.RelicDef;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Карточки героев, реликвий и даров для меню. */
public final class ItemCards {

    private ItemCards() {
    }

    /** Ванильный предмет героя с пиксельной иконкой hero_&lt;id&gt;. */
    public static ItemStack heroIcon(HeroDef hero) {
        return Icons.icon(new ItemStack(ItemRenderer.material(hero.material())), "hero_" + hero.id());
    }

    /** Карточка героя в верхней строке выбора: имя и титул цветом героя, уровень или цена открытия. */
    public static ItemStack hero(HeroDef hero, boolean selected, String status) {
        ItemStack stack = heroIcon(hero);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain(hero.name(), Palette.TEXT).decoration(TextDecoration.BOLD, true));
        meta.lore(List.of(
                Msg.plain(hero.title(), TextColor.color(hero.color())),
                Msg.plain(status, Palette.SOFT),
                Msg.plain(selected ? "Выбран" : "ЛКМ — посмотреть", selected ? Palette.GOLD : Palette.MUTED)));
        meta.setEnchantmentGlintOverride(selected);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    /** Карточка реликвии: «РЕЛИКВИЯ · ЭПИЧЕСКАЯ» и описание. */
    public static ItemStack relic(RelicDef relic, boolean selected, String hint) {
        ItemStack stack = Icons.icon(new ItemStack(ItemRenderer.material(relic.material())), "relic_" + relic.id());
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain(relic.name(), Palette.TEXT).decoration(TextDecoration.BOLD, true));
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.plain("РЕЛИКВИЯ · " + relic.rarity().displayName().toUpperCase(Locale.ROOT),
                TextColor.color(relic.rarity().color())));
        if (relic.hero() != null) {
            lore.add(Msg.plain("Только у героя: " + heroName(relic.hero()), Palette.GOLD));
        }
        lore.add(Msg.plain(relic.description(), Palette.SOFT));
        if (hint != null) {
            lore.add(Msg.plain(hint, selected ? Palette.CYAN : Palette.MUTED));
        }
        meta.lore(lore);
        meta.setEnchantmentGlintOverride(selected);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    static Map<String, String> heroNames = Map.of();

    /** Имена героев для строк «Только у героя: …» (обновляется при загрузке контента). */
    public static void setHeroes(Collection<HeroDef> heroes) {
        Map<String, String> m = new HashMap<>();
        for (HeroDef h : heroes) {
            m.put(h.id(), h.name());
        }
        heroNames = Map.copyOf(m);
    }

    static String heroName(String id) {
        return heroNames.getOrDefault(id, id);
    }

    /** «★★☆» — уровень дара из максимального. */
    public static String stars(int level, int max) {
        return "★".repeat(Math.max(0, level)) + "☆".repeat(Math.max(0, max - level));
    }

    /** Карточка дара сезона: уровень звёздами, что даёт сейчас и что даст следующий уровень. */
    public static ItemStack gift(GiftDef gift, int level, boolean selected, String hint) {
        int lvl = Math.max(1, Math.min(gift.maxLevel(), level));
        ItemStack stack = Icons.icon(new ItemStack(ItemRenderer.material(gift.material())), "gift_" + gift.id());
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain(gift.name() + "  " + stars(lvl, gift.maxLevel()), Palette.GOLD)
                .decoration(TextDecoration.BOLD, true));
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.plain("ДАР СЕЗОНА · УРОВЕНЬ " + lvl + " ИЗ " + gift.maxLevel(), Palette.GOLD));
        for (String line : gift.level(lvl).describe()) {
            lore.add(Msg.plain(line, Palette.LIME));
        }
        if (lvl < gift.maxLevel()) {
            lore.add(Msg.plain("Уровень " + (lvl + 1) + " (1 жетон):", Palette.MUTED));
            for (String line : gift.level(lvl + 1).describe()) {
                lore.add(Msg.plain("  " + line, Palette.MUTED));
            }
        }
        if (hint != null) {
            lore.add(Msg.plain(hint, selected ? Palette.CYAN : Palette.MUTED));
        }
        meta.lore(lore);
        meta.setEnchantmentGlintOverride(selected);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }
}

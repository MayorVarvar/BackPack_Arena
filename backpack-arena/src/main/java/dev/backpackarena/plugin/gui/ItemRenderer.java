package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.model.StarBonus;
import dev.backpackarena.core.model.WeaponStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Превращает определения из core в ItemStack с названием и описанием. */
public final class ItemRenderer {

    private ItemRenderer() {
    }

    public static Material material(String name) {
        Material m = Material.matchMaterial(name.toUpperCase(Locale.ROOT));
        return m != null && m.isItem() ? m : Material.PAPER;
    }

    public static ItemStack button(Material material, String name, TextColor color, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain(name, color).decoration(TextDecoration.BOLD, true));
        List<Component> lines = new ArrayList<>();
        for (String l : lore) {
            lines.add(Msg.plain(l, Palette.SOFT));
        }
        meta.lore(lines);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    /** Кнопка «← Главное меню» на экранах вне матча. */
    /**
     * Число на иконке (1–99). У предметов, которые не складываются (кирка, меч), поднимает предел
     * стака — иначе такой стак считается неправильным.
     */
    public static ItemStack amount(ItemStack stack, int n) {
        int a = Math.max(1, Math.min(99, n));
        if (a > stack.getMaxStackSize()) {
            ItemMeta meta = stack.getItemMeta();
            meta.setMaxStackSize(99);
            stack.setItemMeta(meta);
        }
        stack.setAmount(a);
        return stack;
    }

    public static ItemStack back() {
        return button("menu_logo", Material.ARROW, "← Главное меню", Palette.TEXT, "Вернуться в /ba menu");
    }

    /** Кнопка с пиксельной иконкой из ресурс-пака (см. {@link Icons}). */
    public static ItemStack button(String icon, Material material, String name, TextColor color, String... lore) {
        return Icons.icon(button(material, name, color, lore), icon);
    }

    /** Предмет с полной подсказкой. {@code extra} — строки-подсказки управления. */
    public static ItemStack item(ItemDef def, ItemInstance inst, int price, boolean glint, List<String> extra) {
        ItemStack stack = Icons.icon(new ItemStack(material(def.material())), def.id());
        ItemMeta meta = stack.getItemMeta();
        TextColor color = TextColor.color(def.rarity().color());
        Component name = Msg.plain(def.name(), color);
        if (inst != null && inst.craftLocked()) {
            name = Msg.plain("✕ ", NamedTextColor.RED).append(name);
        }
        meta.displayName(name);

        List<Component> lore = new ArrayList<>();
        lore.add(Msg.plain(def.rarity().displayName() + " · " + def.category().displayName()
                + " · " + def.shape().describe(), color));
        if (def.hero() != null) {
            lore.add(Msg.plain("Только у героя: " + ItemCards.heroName(def.hero()), Palette.GOLD));
        }
        if (def.tags().contains("catch")) {
            lore.add(Msg.plain("Улов · можно поймать удочкой после боя", Palette.CYAN));
        } else if (!def.inShop()) {
            lore.add(Msg.plain("Крафт — нет в магазине, только рецептом", Palette.PURPLE));
        } else if (def.rarity() == Rarity.UNIQUE) {
            lore.add(Msg.plain("Не продаётся — выбор уникального предмета по ходу матча", Palette.PURPLE));
        }
        if (inst != null && inst.level() > 1) {
            lore.add(Msg.plain("Уровень " + inst.level() + " · улучшен карточками", Palette.CYAN));
        }
        WeaponStats w = def.weapon();
        if (w != null) {
            String crit = w.critChance() > 0 ? String.format(Locale.ROOT, " · крит %.0f%%", w.critChance() * 100) : "";
            lore.add(Msg.plain(String.format(Locale.ROOT, "%.0f–%.0f урона · КД %.1f с · %.0f%%%s",
                    w.minDamage(), w.maxDamage(), w.cooldown(), w.accuracy() * 100, crit), Palette.TEXT));
            String stamina = w.pet() ? "не тратит выносливость" : String.format(Locale.ROOT,
                    "выносливость %.2f за удар (%.2f/с)", w.stamina(), w.stamina() / Math.max(0.1, w.cooldown()));
            lore.add(Msg.plain((w.pet() ? "Питомец" : w.ranged() ? "Дальний бой" : "Ближний бой") + " · " + stamina
                    + String.format(Locale.ROOT, " · DPS %.1f", w.dps()), Palette.MUTED));
        }
        for (EffectDef e : def.effects()) {
            lore.add(Msg.plain(e.describe(), Palette.LIME));
        }
        for (StarBonus b : def.starBonuses()) {
            lore.add(Msg.plain(b.describe(), Palette.GOLD));
        }
        if (!def.description().isEmpty()) {
            lore.add(Msg.plain(def.description(), Palette.MUTED));
        }
        if (price >= 0) {
            lore.add(Msg.plain("Цена: " + price + " зол.", Palette.GOLD));
        }
        if (inst != null && inst.craftLocked()) {
            lore.add(Msg.plain("✕ Запрет крафта — предмет не будет использован", Palette.RED));
        }
        if (glint) {
            lore.add(Msg.plain("Рецепт готов — объединится после боя", Palette.PURPLE));
        }
        for (String x : extra) {
            lore.add(Msg.plain(x, Palette.MUTED));
        }
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.values());
        if (glint) {
            meta.setEnchantmentGlintOverride(true);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    // ---------------------------------------------------------------- дары и герои

}

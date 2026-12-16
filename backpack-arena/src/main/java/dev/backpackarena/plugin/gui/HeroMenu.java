package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.meta.ArenaDef;
import dev.backpackarena.core.meta.Arenas;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.progression.ProgressionConfig;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.match.Match;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Выбор героя: крупно выбранный герой, справа — опыт героя, способность, уникальные предметы и
 * характеристики; ниже — кубик «случайный герой» и плитки героев, внизу «Назад», «Играть» и
 * текущая арена. Закрытого героя здесь же открывают за самоцветы. Фон — hero_screen() в
 * tools/gui_bg.py (свой на каждого героя, открытого и закрытого).
 *
 * <pre>
 * [  герой 4×3  ][ур][опыт героя ×4  ]
 * [             ][способность ×3][уник ×2]
 * [             ][хп][броня][вын][мана][крит]
 * [куб][герой ×2][герой ×2][герой ×2][герой ×2]
 * [         новые герои ×9         ]
 * [назад ×2][     ИГРАТЬ ×5     ][арена ×2]
 * </pre>
 */
public final class HeroMenu extends Menu {

    private static final int[] HERO = Tiles.rect(0, 0, 3, 2);
    private static final int HERO_ICON = 10;
    private static final int LEVEL = 4;
    private static final int[] XP = {5, 6, 7, 8};
    private static final int[] ABILITY = {13, 14, 15};
    private static final int[] UNIQUE = {16, 17};
    private static final int[] STATS = {22, 23, 24, 25, 26};
    private static final int DICE = 27;
    // плитки героев 2×1 начиная с колонок 1, 3, 5, 7 строки 3 (как HERO_COLS в tools/gui_bg.py)
    private static final int[] HERO_COLS = {1, 3, 5, 7};
    private static final int[] SOON = Tiles.rect(0, 4, 8, 4);
    private static final int[] BACK = {45, 46};
    private static final int[] PLAY = {47, 48, 49, 50, 51};
    private static final int[] ARENA = {52, 53};

    private final BackpackArenaPlugin plugin;
    private final Match.Mode mode;
    private final PlayerProfile profile;
    private final List<HeroDef> heroes;
    private final int selected;
    private final boolean lobby;

    public HeroMenu(BackpackArenaPlugin plugin, Player viewer, Match.Mode mode, PlayerProfile profile) {
        this(plugin, viewer, mode, profile, selectedIndex(plugin, viewer, profile), false);
    }

    static void openInLobby(BackpackArenaPlugin plugin, Player viewer, Match.Mode mode, PlayerProfile profile) {
        new HeroMenu(plugin, viewer, mode, profile, selectedIndex(plugin, viewer, profile), true).open();
    }

    private static int selectedIndex(BackpackArenaPlugin plugin, Player viewer, PlayerProfile profile) {
        HeroDef hero = LobbyChoices.hero(plugin, viewer, profile);
        return new ArrayList<>(plugin.content().heroes().values()).indexOf(hero);
    }

    /** Фон зависит от выбранного героя и того, открыт ли он, поэтому выбор открывает меню заново. */
    private HeroMenu(BackpackArenaPlugin plugin, Player viewer, Match.Mode mode, PlayerProfile profile, int selected,
                     boolean lobby) {
        super(viewer, 6, Component.text("Выбор героя · " + mode.displayName(), Palette.GOLD),
                background(plugin, profile, selected));
        this.plugin = plugin;
        this.mode = mode;
        this.profile = profile;
        this.heroes = new ArrayList<>(plugin.content().heroes().values());
        this.selected = selected;
        this.lobby = lobby;
    }

    private static String background(BackpackArenaPlugin plugin, PlayerProfile profile, int selected) {
        List<HeroDef> list = new ArrayList<>(plugin.content().heroes().values());
        if (list.size() > HERO_COLS.length) return GuiTheme.HERO;
        return GuiTheme.hero(selected, !profile.hasHero(list.get(selected)));
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        Palette.fill(inv, Palette.PANEL);
        boolean themed = GuiTheme.themed(viewer);
        ProgressionConfig prog = plugin.content().progression();
        HeroDef h = heroes.get(selected);
        TextColor accent = TextColor.color(h.color());

        ItemStack portrait = HeroCard.portrait(plugin.content(), h, accent);
        Tiles.tile(inv, themed, Icons.icon(portrait, "tile_hero_" + h.id() + "_big_w2"), HERO_ICON, HERO);

        ItemStack level = HeroCard.level(profile, h, prog);
        ItemStack levelIcon = level.clone();
        levelIcon.setAmount(Math.max(1, Math.min(99, prog.heroLevel(profile.heroXp(h.id())))));
        inv.setItem(LEVEL, levelIcon);
        Tiles.bar(inv, themed, level, HeroCard.progress(profile, h, prog), "lime", XP);

        Tiles.tile(inv, themed, ItemRenderer.button(Material.ENCHANTED_BOOK,
                h.ability().name() + " · КД " + HeroCard.fmt(h.ability().cooldown()) + " с", Palette.BLUE,
                "Способность героя", h.ability().description()), ABILITY[1], ABILITY);

        List<ItemDef> own = plugin.content().allItems().stream()
                .filter(d -> h.id().equals(d.hero()))
                .sorted(Comparator.comparing(ItemDef::rarity).reversed())
                .toList();
        if (own.isEmpty()) {
            Tiles.tile(inv, themed, ItemRenderer.button(Material.NAME_TAG, "Уникальных предметов нет", Palette.MUTED),
                    UNIQUE[0], UNIQUE);
        } else {
            List<String> lore = new ArrayList<>();
            lore.add("Предметы героя — в магазине только у него:");
            own.forEach(d -> lore.add("· " + d.name()));
            lore.add("ЛКМ — карточка предмета");
            Tiles.tile(inv, themed, ItemRenderer.item(own.get(0), null, own.get(0).price(), false, lore), UNIQUE[0], UNIQUE);
        }

        inv.setItem(STATS[0], HeroCard.stat(Material.RED_DYE, "Здоровье", h.maxHp(), 90, Palette.HP, HeroCard.fmt(h.maxHp())));
        inv.setItem(STATS[1], HeroCard.stat(Material.IRON_CHESTPLATE, "Броня", h.startArmor(), 40, Palette.ARMOR, HeroCard.fmt(h.startArmor())));
        inv.setItem(STATS[2], HeroCard.stat(Material.SUGAR, "Выносливость", h.maxStamina(), 5, Palette.STAMINA,
                HeroCard.fmt(h.maxStamina()) + " · +" + HeroCard.fmt(h.staminaRegen()) + "/с"));
        inv.setItem(STATS[3], HeroCard.stat(Material.LAPIS_LAZULI, "Мана", h.maxMana(), 20, Palette.MANA,
                h.maxMana() > 0 ? HeroCard.fmt(h.maxMana()) + " · +" + HeroCard.fmt(h.manaRegen()) + "/с" : "—"));
        inv.setItem(STATS[4], HeroCard.stat(Material.FLINT, "Крит", h.critChance() * 100, 20, Palette.CRIT,
                HeroCard.fmt(h.critChance() * 100) + "%"));

        inv.setItem(DICE, ItemRenderer.button("tile_dice", Material.TARGET, "Случайный герой", Palette.TEXT,
                "ЛКМ — выбрать любого из открытых"));
        for (int i = 0; i < heroes.size() && i < HERO_COLS.length; i++) {
            HeroDef hero = heroes.get(i);
            String status = profile.hasHero(hero)
                    ? "Уровень " + prog.heroLevel(profile.heroXp(hero.id()))
                    : "Закрыт · " + hero.unlockGems() + " самоцветов";
            if (lobby && profile.hasHero(hero)) status += " · ЛКМ — выбрать для лагеря";
            ItemStack card = ItemCards.hero(hero, i == selected, status);
            int c = HERO_COLS[i];
            Tiles.tile(inv, themed, Icons.icon(card, "tile_hero_" + hero.id() + "_w2"), 27 + c, new int[]{27 + c, 28 + c});
        }
        // надписи «Новые герои», «Назад», «Играть» / «Открыть» рисует фон
        Tiles.tile(inv, themed, ItemRenderer.button(Material.GRAY_DYE, "Новые герои", Palette.MUTED,
                "Появятся с обновлениями"), SOON);

        Tiles.tile(inv, themed, ItemRenderer.button(Material.ARROW, "← Назад", Palette.TEXT, "Главное меню"), BACK);
        ItemStack play;
        if (profile.hasHero(h)) {
            play = ItemRenderer.button("tile_play", Material.LIME_STAINED_GLASS_PANE,
                    "ИГРАТЬ ЗА: " + h.name().toUpperCase(Locale.ROOT), Palette.GREEN,
                    mode == Match.Mode.TRAINING ? "Тренировка против бота" : "Встать в очередь дуэлей");
        } else {
            boolean enough = profile.gems() >= h.unlockGems();
            play = ItemRenderer.button("tile_gems", Material.YELLOW_STAINED_GLASS_PANE,
                    "ОТКРЫТЬ ЗА " + h.unlockGems() + " САМОЦВЕТОВ", enough ? Palette.GREEN : Palette.RED,
                    "У вас " + profile.gems() + " самоцветов",
                    enough ? "ЛКМ — открыть героя навсегда" : "Самоцветы дают за победы в матчах");
        }
        Tiles.tile(inv, themed, play, PLAY);

        Arenas arenas = plugin.content().arenas();
        ArenaDef arena = arenas.list().get(arenas.current(profile.wallet().trophies()));
        Tiles.tile(inv, themed, ItemRenderer.button("arena_" + arena.id() + "_w2", Material.STONE_BRICKS, "Арена: " + arena.name(),
                Palette.RED, profile.wallet().trophies() + " кубков", "ЛКМ — все арены"), ARENA[0], ARENA);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (BigTiles.in(slot, BACK)) {
            MainMenu.open(plugin, viewer);
            return;
        }
        if (BigTiles.in(slot, ARENA)) {
            ArenasMenu.open(plugin, viewer);
            return;
        }
        if (BigTiles.in(slot, PLAY)) {
            HeroDef hero = heroes.get(selected);
            if (profile.hasHero(hero)) {
                plugin.matches().pickHero(viewer, mode, hero);
            } else {
                plugin.matches().unlockHero(viewer, profile, hero);
                if (lobby && profile.hasHero(hero)) {
                    LobbyChoices.selectHero(plugin, viewer, profile, hero);
                } else {
                    new HeroMenu(plugin, viewer, mode, profile, selected, lobby).open();
                }
            }
            return;
        }
        if (BigTiles.in(slot, UNIQUE)) {
            String hero = heroes.get(selected).id();
            plugin.content().allItems().stream()
                    .filter(d -> hero.equals(d.hero()))
                    .max(Comparator.comparing(ItemDef::rarity))
                    .ifPresent(d -> new ItemCardMenu(plugin, viewer, d).open());
            return;
        }
        if (slot == DICE) {
            List<Integer> owned = new ArrayList<>();
            for (int i = 0; i < heroes.size() && i < HERO_COLS.length; i++) {
                if (profile.hasHero(heroes.get(i))) {
                    owned.add(i);
                }
            }
            if (!owned.isEmpty()) {
                viewer.playSound(viewer.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.4f);
                select(owned.get(ThreadLocalRandom.current().nextInt(owned.size())));
            }
            return;
        }
        for (int i = 0; i < heroes.size() && i < HERO_COLS.length; i++) {
            int s = 27 + HERO_COLS[i];
            if ((slot == s || slot == s + 1) && (i != selected || lobby)) {
                viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
                select(i);
                return;
            }
        }
    }

    private void select(int index) {
        HeroDef hero = heroes.get(index);
        if (lobby && profile.hasHero(hero)) {
            LobbyChoices.selectHero(plugin, viewer, profile, hero);
        } else {
            new HeroMenu(plugin, viewer, mode, profile, index, lobby).open();
        }
    }
}

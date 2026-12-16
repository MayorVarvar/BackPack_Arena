package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.meta.ArenaDef;
import dev.backpackarena.core.meta.Arenas;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.quest.QuestConfig;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ScreenZone;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

/** Главное меню лагеря. Вкладки с модом рисует полоса матча, без мода им отвечают слоты первого ряда. */
public final class MainMenu extends Menu {

    private enum Section {
        PLAY("Играть", Material.IRON_SWORD, 0, 1, "BACKPACK"),
        HEROES("Герои", Material.ARMOR_STAND, 2, 3, "SHOP"),
        PROFILE("Профиль", Material.PLAYER_HEAD, 4, 5, "RECIPES"),
        UPGRADES("Улучшения", Material.ANVIL, 6, 8, "BUILDS");

        final String label;
        final Material fallback;
        final int[] slots;
        final String frame;

        Section(String label, Material fallback, int first, int last, String frame) {
            this.label = label;
            this.fallback = fallback;
            this.slots = Tiles.rect(first, 0, last, 0);
            this.frame = frame;
        }

        static Section forFrame(String frame) {
            for (Section section : values()) {
                if (section.frame.equals(frame)) return section;
            }
            return null;
        }
    }

    private static final int ARENAS = 9, QUESTS = 10, CHESTS = 11, SEASON = 12, LEADERS = 13,
            BUILDS = 14, SHOP = 15, COLLECTIONS = 16, ARTIFACTS = 17;
    private static final int HERO_ICON = 29;
    private static final int[] HERO_PORTRAIT = Tiles.rect(1, 2, 3, 4);
    private static final int WALLET = 45;
    private static final Key TABS_FONT = Key.key("backpackarena", "lobby_tabs");

    private final BackpackArenaPlugin plugin;
    private PlayerProfile profile;

    public MainMenu(BackpackArenaPlugin plugin, Player viewer) {
        super(viewer, 6, Component.text("Backpack Arena", Palette.GOLD), GuiTheme.MAIN_MENU);
        this.plugin = plugin;
    }

    public static void open(BackpackArenaPlugin plugin, Player viewer) {
        new MainMenu(plugin, viewer).open();
    }

    /** Экран показывает кошелёк и прогресс, поэтому сначала загружается профиль. */
    @Override
    public void open() {
        if (plugin.lobbyChannel().supported(viewer)) {
            plugin.lobbyChannel().open(viewer);
            return;
        }
        plugin.database().loadProfile(viewer.getUniqueId(), viewer.getName(), p -> {
            if (viewer.isOnline()) {
                profile = p;
                profile.quests().rollDay(plugin.content().quests(), QuestTexts.today(), profile.questSalt());
                MainMenu.super.open();
            }
        });
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        Palette.fill(inv, Palette.PANEL);
        Hud.top(plugin, inv, themed, profile, WALLET);
        if (barLayout().isEmpty()) {
            for (Section section : Section.values()) {
                Tiles.tile(inv, themed, ItemRenderer.button(section.fallback, section.label, Palette.LEATHER_TEXT),
                        section.slots);
            }
        }

        Arenas arenas = plugin.content().arenas();
        int trophies = profile.wallet().trophies();
        List<ArenaDef> list = arenas.list();
        int idx = arenas.current(trophies);
        ArenaDef arena = list.get(idx);
        ArenaDef next = idx + 1 < list.size() ? list.get(idx + 1) : null;
        inv.setItem(ARENAS, ItemRenderer.button("arena_" + arena.id(), Material.STONE_BRICKS, "Арены: " + arena.name(),
                Palette.RED, next == null ? "Открыты все арены" : "До арены «" + next.name() + "»: "
                        + (next.trophies() - trophies) + " кубков", "ЛКМ — все арены и их предметы"));

        QuestConfig qc = plugin.content().quests();
        int questsReady = profile.quests().readyCount(qc);
        inv.setItem(QUESTS, ItemRenderer.button("tile_quests", Material.PAPER, "Квесты", Palette.BLUE,
                questsReady > 0 ? "Наград можно забрать: " + questsReady : "Задания дня и испытания сезона",
                "ЛКМ — открыть"));

        HeroDef hero = favourite();
        int heroLevel = plugin.content().progression().heroLevel(profile.heroXp(hero.id()));
        Tiles.tile(inv, themed, Icons.icon(ItemRenderer.button(Material.ARMOR_STAND, hero.name() + " · ур. " + heroLevel,
                Palette.GOLD, hero.title(), "Герои: " + owned() + " из " + plugin.content().heroes().size(),
                "ЛКМ — выбор героя и тренировка"), "tile_hero_" + hero.id() + "_big"), HERO_ICON, HERO_PORTRAIT);

        long now = System.currentTimeMillis();
        boolean free = profile.wallet().freeChestReady(now);
        int mine = profile.wallet().chests().values().stream().mapToInt(Integer::intValue).sum();
        inv.setItem(CHESTS, ItemRenderer.button("tile_chests", Material.CHEST, "Сундуки", Palette.GOLD,
                free ? "Бесплатный сундук готов!" : "Бесплатный через " + minutes(profile.wallet().freeChestIn(now)),
                "Мои сундуки: " + mine, "ЛКМ — открыть"));

        QuestConfig.Season season = qc.season();
        int level = season.level(profile.quests().seasonXp());
        int levelsReady = profile.quests().levelsReady(qc);
        inv.setItem(SEASON, ItemRenderer.button("season_star", Material.NETHER_STAR, "Сезон · ур. " + level + " / "
                        + season.levels().size(), Palette.PURPLE, season.name(),
                levelsReady > 0 ? "Наград можно забрать: " + levelsReady : "ЛКМ — пропуск сезона"));

        inv.setItem(LEADERS, ItemRenderer.button("tile_leaders", Material.GOLDEN_HELMET, "Таблица лидеров", Palette.TEXT,
                "Лучшие игроки по кубкам и ваше место"));
        inv.setItem(BUILDS, ItemRenderer.button("tile_items", Material.WRITABLE_BOOK, "Сборки", Palette.TEXT,
                "Сохранённые рюкзаки: сумки, предметы, реликвии"));

        inv.setItem(SHOP, ItemRenderer.button("tile_shop", Material.GOLD_INGOT, "Магазин", Palette.GOLD));
        inv.setItem(COLLECTIONS, ItemRenderer.button("tile_collections", Material.BOOK, "Коллекции", Palette.TEXT));
        inv.setItem(ARTIFACTS, ItemRenderer.button("tile_artifacts", Material.IRON_PICKAXE, "Артефакты", Palette.CYAN));
    }

    /** Герой, за которого сыграно больше всего (по опыту героя); без игр — первый открытый. */
    private HeroDef favourite() {
        return LobbyChoices.hero(plugin, viewer, profile);
    }

    private long owned() {
        return plugin.content().heroes().values().stream().filter(profile::hasHero).count();
    }

    private static String minutes(long ms) {
        long m = (ms + 59_999) / 60_000;
        return m >= 60 ? (m / 60) + " ч " + (m % 60) + " мин" : m + " мин";
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (slot >= WALLET) {
            Hud.click(plugin, viewer, slot - WALLET, Hud.Tab.BATTLE);
            return;
        }
        if (slot < 9 && barLayout().isEmpty()) {
            for (Section section : Section.values()) {
                if (BigTiles.in(slot, section.slots)) openSection(section);
            }
            return;
        }
        if (BigTiles.in(slot, HERO_PORTRAIT)) {
            openSection(Section.HEROES);
            return;
        }
        switch (slot) {
            case ARENAS -> ArenasMenu.open(plugin, viewer);
            case QUESTS -> QuestsMenu.open(plugin, viewer);
            case CHESTS -> ChestsMenu.open(plugin, viewer);
            case SEASON -> SeasonMenu.open(plugin, viewer);
            case LEADERS -> LeadersMenu.open(plugin, viewer);
            case BUILDS -> BuildsMenu.open(plugin, viewer, null);
            case SHOP -> Hud.open(plugin, viewer, Hud.Tab.SHOP);
            case COLLECTIONS -> Hud.open(plugin, viewer, Hud.Tab.COLLECTIONS);
            case ARTIFACTS -> CollectionsMenu.open(plugin, viewer, CollectionsMenu.View.RELICS);
            default -> { return; }
        }
        viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
    }

    private void openSection(Section section) {
        switch (section) {
            case PLAY -> new PlayMenu(plugin, viewer).open();
            case HEROES -> LobbyChoices.openHeroes(plugin, viewer, profile);
            case PROFILE -> ProfileMenu.open(plugin, viewer);
            case UPGRADES -> UpgradeMenu.open(plugin, viewer);
        }
    }

    private Optional<ScreenLayout> barLayout() {
        if (!GuiTheme.themed(viewer) || !ClientMod.present(viewer)) return Optional.empty();
        return ScreenLayout.backpack().filter(layout -> layout.buttonBar().isPresent());
    }

    /** Плитки идут двумя рядами. Последний пробел возвращает курсор к заголовку сундука. */
    private static String panoramaGlyphs() {
        StringBuilder glyphs = new StringBuilder("\uF800");
        for (int row = 0; row < 2; row++) {
            if (row > 0) glyphs.append('\uF802');
            for (int column = 0; column < 5; column++) {
                if (column > 0) glyphs.append('\uF801');
                glyphs.append((char) (0xE010 + row * 5 + column));
            }
        }
        return glyphs.append('\uF803').toString();
    }

    @Override
    protected Optional<Component> screenTitle() {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        Component background = Component.text(panoramaGlyphs(), NamedTextColor.WHITE).font(TABS_FONT)
                .append(GuiTheme.title(viewer, GuiTheme.MAIN_MENU, Component.empty()));
        Optional<ScreenLayout> layout = ScreenLayout.backpack();
        Optional<ScreenLayout> withBar = barLayout();
        if (withBar.isEmpty()) {
            // После вкладок возвращаем курсор к началу заголовка для живых надписей.
            background = background.append(Component.text("\uF801\uE000\uF801\uE001\uF804", NamedTextColor.WHITE)
                    .font(TABS_FONT));
        }
        if (layout.isEmpty()) return Optional.of(menuTitle(background));
        ScreenTitle title = new ScreenTitle(layout.get());
        HeroDef hero = favourite();
        var progression = plugin.content().progression();
        title.text("hero_name", hero.name(), Palette.LEATHER_TEXT)
                .text("hero_title", hero.role().isBlank() ? hero.title() : hero.role(), Palette.LEATHER_SOFT)
                .text("level", String.valueOf(progression.heroLevel(profile.heroXp(hero.id()))), Palette.GOLD)
                .text("stat_damage", String.valueOf(profile.wallet().trophies()), Palette.LEATHER_TEXT)
                .text("stat_defense", String.valueOf(profile.wallet().coins()), Palette.GOLD)
                .text("stat_block", String.valueOf(profile.quests().readyCount(plugin.content().quests())), Palette.LEATHER_TEXT)
                .text("stat_heal", String.valueOf(profile.wallet().chests().values().stream()
                        .mapToInt(Integer::intValue).sum()), Palette.LEATHER_TEXT);
        withBar.ifPresent(screen -> {
            ScreenLayout.ButtonBar bar = screen.buttonBar().orElseThrow();
            for (ScreenLayout.Button button : bar.buttons()) {
                Section section = Section.forFrame(button.id());
                if (section == null) continue;
                title.button(bar, button, ScreenLayout.Button.NORMAL);
                // Длинная «Улучшения» занимает почти всю плашку исходной вкладки «Сборки».
                title.text(screen.slot(button.label()), section.label, Palette.LEATHER_TEXT, button.width() - 4);
            }
        });
        Component decorated = background.append(title.build());
        return Optional.of(withBar.isEmpty() ? menuTitle(decorated) : decorated);
    }

    @Override
    protected Optional<ZoneSet> zones() {
        return barLayout().map(layout -> {
            ScreenLayout.ButtonBar bar = layout.buttonBar().orElseThrow();
            ScreenLayout.Window window = bar.window();
            List<ScreenZone> zones = new ArrayList<>();
            for (ScreenLayout.Button button : bar.buttons()) {
                Section section = Section.forFrame(button.id());
                if (section == null) continue;
                zones.add(new ScreenZone(section.name(), button.x() - window.x(), bar.y() - window.y(),
                        button.width(), bar.height(), List.of(section.label)));
            }
            return ZoneSet.menuOnly(rows(), zones);
        }).or(super::zones);
    }

    @Override
    protected void clickZone(String zoneId, boolean right, boolean shift) {
        for (Section section : Section.values()) {
            if (section.name().equals(zoneId)) openSection(section);
        }
    }
}

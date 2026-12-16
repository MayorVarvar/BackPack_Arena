package dev.backpackarena.plugin.command;

import dev.backpackarena.core.combat.BattleSpeed;
import dev.backpackarena.core.content.ContentException;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.gui.CollectionsMenu;
import dev.backpackarena.plugin.gui.DailyOffersMenu;
import dev.backpackarena.plugin.gui.GiftsMenu;
import dev.backpackarena.plugin.gui.MainMenu;
import dev.backpackarena.plugin.gui.MetaShopMenu;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.gui.ProfileMenu;
import dev.backpackarena.plugin.gui.QuestsMenu;
import dev.backpackarena.plugin.gui.RarityCardsMenu;
import dev.backpackarena.plugin.gui.UpgradeMenu;
import dev.backpackarena.plugin.gui.WatchMenu;
import dev.backpackarena.plugin.match.Match;
import dev.backpackarena.plugin.match.journal.CombatJournal;
import dev.backpackarena.plugin.pack.ResourcePackService;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

/** /ba menu | play | duel | leave | shop | bag | journal | gifts | profile | items | upgrade | speed | cards | artifacts
 * | offers | quests | tutorial | reload | setarena a|b | give */
public final class ArenaCommand implements CommandExecutor, TabCompleter {

    private static final List<String> PLAYER_SUBS = List.of("menu", "play", "duel", "leave", "shop", "bag", "profile", "items",
            "upgrade", "pack", "tutorial", "watch", "journal", "gifts", "help", "speed", "cards", "artifacts", "offers",
            "quests");
    private static final List<String> ADMIN_SUBS = List.of("reload", "setarena", "give");

    private final BackpackArenaPlugin plugin;
    private final CurrencyGrant currencyGrant;

    public ArenaCommand(BackpackArenaPlugin plugin) {
        this.plugin = plugin;
        this.currencyGrant = new CurrencyGrant(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "menu" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) return reload(sender);
        if (sub.equals("give")) {
            currencyGrant.execute(sender, args);
            return true;
        }
        if (!(sender instanceof Player player)) {
            Msg.bad(sender, "Команда только для игроков.");
            return true;
        }
        switch (sub) {
            case "menu" -> new MainMenu(plugin, player).open();
            case "play", "train" -> plugin.matches().openHeroSelect(player, Match.Mode.TRAINING);
            case "duel" -> plugin.matches().openHeroSelect(player, Match.Mode.DUEL);
            case "leave" -> plugin.matches().leave(player);
            case "shop" -> requireSession(player, () -> plugin.matches().menus().openShop(player));
            case "bag" -> requireSession(player, () -> plugin.matches().menus().openBackpack(player));
            case "profile", "stats" -> ProfileMenu.open(plugin, player);
            case "items" -> CollectionsMenu.open(plugin, player, CollectionsMenu.View.ITEMS);
            case "upgrade", "upgrades" -> UpgradeMenu.open(plugin, player);
            case "pack" -> pack(player);
            case "tutorial" -> plugin.tutorial().command(player, args.length > 1 ? args[1] : "");
            case "speed" -> speed(player, args);
            case "cards" -> RarityCardsMenu.open(plugin, player);
            case "artifacts", "relics" -> CollectionsMenu.open(plugin, player, CollectionsMenu.View.RELICS);
            case "offers" -> DailyOffersMenu.open(plugin, player);
            case "quests", "events" -> QuestsMenu.open(plugin, player);
            case "shopmenu", "store" -> MetaShopMenu.open(plugin, player);
            case "watch" -> new WatchMenu(plugin, player).open();
            case "journal", "log" -> journal(player);
            case "gifts" -> GiftsMenu.open(plugin, player);
            case "setarena" -> setArena(player, args);
            default -> help(player);
        }
        return true;
    }

    /** /ba speed — следующая ступень; /ba speed 2.5 — нужная; кнопки в чате вызывают её же. */
    private void speed(Player player, String[] args) {
        Double target = null;
        if (args.length > 1) {
            try {
                target = Double.parseDouble(args[1].replace(',', '.').replace("x", "").replace("×", ""));
            } catch (NumberFormatException e) {
                Msg.bad(player, "Скорость — число: " + String.join(", ",
                        plugin.matches().speed().steps().stream().map(BattleSpeed::label).toList()));
                return;
            }
        }
        plugin.matches().speed().change(player, target);
    }

    /** Показывает статус ресурс-пака и отправляет его заново. */
    private void pack(Player player) {
        ResourcePackService pack = plugin.resourcePack();
        if (!pack.enabled()) {
            Msg.bad(player, "Ресурс-пак выключен на сервере (resource-pack.enabled в config.yml).");
            return;
        }
        PlayerResourcePackStatusEvent.Status status = pack.status(player);
        Msg.info(player, "Пак иконок: " + (status == null ? "клиент ещё не отвечал" : switch (status) {
            case SUCCESSFULLY_LOADED -> "загружен";
            case DECLINED -> "отклонён (Настройки сервера → Наборы ресурсов: Включены)";
            case FAILED_DOWNLOAD, INVALID_URL -> "не скачался";
            case FAILED_RELOAD -> "не применился";
            case DISCARDED -> "сброшен клиентом";
            default -> status.name();
        }) + ". Отправляю заново…");
        pack.resend(player);
    }

    /** Журнал последнего боя — книга с итогами и всеми событиями. */
    private void journal(Player player) {
        plugin.matches().lastFight(player.getUniqueId()).ifPresentOrElse(
                fight -> CombatJournal.open(player, fight),
                () -> Msg.bad(player, "Журнала пока нет — сыграйте бой. /ba play — тренировка против бота."));
    }

    private void requireSession(Player player, Runnable action) {
        PlayerSession s = plugin.sessions().get(player);
        if (s == null) {
            Msg.bad(player, "Вы не в матче. /ba play — тренировка, /ba duel — дуэль.");
        } else {
            action.run();
        }
    }

    private boolean reload(CommandSender sender) {
        if (!sender.hasPermission("backpackarena.admin")) {
            Msg.bad(sender, "Нет прав.");
            return true;
        }
        try {
            GameContent content = plugin.reloadContent();
            Msg.good(sender, "Перезагружено: героев " + content.heroes().size() + ", предметов "
                    + content.items().size() + ". Идущие матчи доиграют на старых настройках.");
        } catch (ContentException e) {
            Msg.bad(sender, "Ошибки в конфигах, оставлены старые настройки:");
            e.problems().forEach(p -> Msg.bad(sender, " - " + p));
        }
        return true;
    }

    private void setArena(Player player, String[] args) {
        if (!player.hasPermission("backpackarena.admin")) {
            Msg.bad(player, "Нет прав.");
            return;
        }
        if (args.length < 2 || !(args[1].equalsIgnoreCase("a") || args[1].equalsIgnoreCase("b"))) {
            Msg.bad(player, "Использование: /ba setarena a|b (a — первый игрок, b — второй)");
            return;
        }
        String key = "arena.spawn-" + args[1].toLowerCase(Locale.ROOT);
        plugin.getConfig().set(key, player.getLocation());
        plugin.saveConfig();
        Msg.good(player, "Точка " + args[1] + " арены сохранена.");
    }

    private void help(Player player) {
        Msg.info(player, "/ba menu (или просто /ba) — главное меню");
        Msg.info(player, "/ba tutorial — обучение (матч), /ba tutorial menu — обучение меню; /ba watch — смотреть бои");
        Msg.info(player, "/ba play — тренировка против бота");
        Msg.info(player, "/ba duel — дуэль 1 на 1 (очередь)");
        Msg.info(player, "/ba shop, /ba bag — магазин и рюкзак во время матча");
        Msg.info(player, "/ba leave — выйти из матча или очереди");
        Msg.info(player, "/ba journal — журнал последнего боя (все удары, блоки и эффекты)");
        if (plugin.content().gifts().enabled()) {
            Msg.info(player, "/ba gifts — дары сезона и их улучшение жетонами");
        }
        Msg.info(player, "/ba profile — профиль, герои и история матчей");
        Msg.info(player, "/ba items — все предметы по категориям");
        Msg.info(player, "/ba upgrade — улучшить предметы картами редкостей и монетами; /ba cards — карты");
        Msg.info(player, "/ba artifacts — артефакты и кирка; /ba offers — предложения дня; /ba quests — задания");
        Msg.info(player, "/ba speed [1–3] — скорость боя (в бою также Shift и кнопки в чате)");
        Msg.info(player, "/ba pack — заново загрузить пак иконок");
        if (player.hasPermission("backpackarena.admin")) {
            Msg.info(player, "/ba reload — перечитать конфиги; /ba setarena a|b — точки арены");
            Msg.info(player, CurrencyGrant.USAGE);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length > 1 && args[0].equalsIgnoreCase("give")) return currencyGrant.complete(sender, args);
        if (args.length == 1) {
            List<String> all = new ArrayList<>(PLAYER_SUBS);
            if (sender.hasPermission("backpackarena.admin")) {
                all.addAll(ADMIN_SUBS);
            }
            return all.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("speed")) {
            return plugin.matches().speed().steps().stream().map(String::valueOf).filter(s -> s.startsWith(args[1])).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("tutorial")) {
            return List.of("match", "menu", "next", "stop").stream().filter(s -> s.startsWith(args[1])).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("setarena")) return List.of("a", "b");
        return List.of();
    }
}

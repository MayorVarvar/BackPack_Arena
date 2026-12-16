package dev.backpackarena.plugin.command;

import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Выдача валюты профиля игроку, который сейчас на сервере. */
final class CurrencyGrant {
    static final String USAGE = "/ba give <coins|gems> <количество> [игрок]";

    private enum Currency {
        COINS("монеты"), GEMS("самоцветы");

        private final String label;

        Currency(String label) {
            this.label = label;
        }

        int balance(PlayerProfile profile) {
            return this == COINS ? profile.wallet().coins() : profile.gems();
        }

        void add(PlayerProfile profile, int amount) {
            if (this == COINS) profile.wallet().addCoins(amount);
            else profile.addGems(amount);
        }
    }

    private final BackpackArenaPlugin plugin;

    CurrencyGrant(BackpackArenaPlugin plugin) {
        this.plugin = plugin;
    }

    void execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("backpackarena.admin")) {
            Msg.bad(sender, "Нет прав.");
            return;
        }
        if (args.length < 3 || args.length > 4) {
            Msg.info(sender, USAGE);
            return;
        }
        Currency currency = switch (args[1].toLowerCase(Locale.ROOT)) {
            case "coins" -> Currency.COINS;
            case "gems", "crystals" -> Currency.GEMS;
            default -> null;
        };
        if (currency == null) {
            Msg.bad(sender, "Валюта должна быть coins (монеты) или gems (самоцветы).");
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(args[2]);
            if (amount <= 0) throw new NumberFormatException();
        } catch (NumberFormatException ignored) {
            Msg.bad(sender, "Введите целое положительное количество.");
            return;
        }
        if (args.length == 3 && !(sender instanceof Player)) {
            Msg.info(sender, "Укажите имя игрока: " + USAGE);
            return;
        }
        Player target = args.length == 4 ? Bukkit.getPlayerExact(args[3]) : (Player) sender;
        if (target == null) {
            Msg.bad(sender, "Игрок сейчас не на сервере.");
            return;
        }
        plugin.database().loadProfile(target.getUniqueId(), target.getName(), profile -> {
            if ((long) currency.balance(profile) + amount > Integer.MAX_VALUE) {
                Msg.bad(sender, "После выдачи баланс превысит допустимый максимум.");
                return;
            }
            currency.add(profile, amount);
            plugin.database().saveProfile(profile);
            Msg.good(sender, "Игрок " + target.getName() + " получил " + currency.label + " (+" + amount
                    + "). Баланс: " + currency.balance(profile) + ".");
            if (!target.equals(sender)) Msg.good(target, "Начислено: " + currency.label + " (+" + amount + ").");
        });
    }

    List<String> complete(CommandSender sender, String[] args) {
        if (!sender.hasPermission("backpackarena.admin")) return List.of();
        Stream<String> options = switch (args.length) {
            case 2 -> Stream.of("coins", "gems");
            case 4 -> Bukkit.getOnlinePlayers().stream().map(Player::getName);
            default -> Stream.empty();
        };
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}

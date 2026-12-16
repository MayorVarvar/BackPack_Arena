package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.combat.BattleSpeed;
import dev.backpackarena.core.combat.StaminaInfo;
import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.economy.Buyback;
import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.match.Match;
import dev.backpackarena.plugin.match.TrainingBots;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

/** Справочные кнопки магазина: обзор игры, соперник, выкуп, камень изгнания и подсказка кнопки «В бой». */
final class ShopInfo {

    private final BackpackArenaPlugin plugin;
    private final Player viewer;
    private final PlayerSession session;
    /** Бот тренировки собирается один раз на раунд — тот же, что выйдет в бой. */
    private RunState bot;
    private long botSeed;

    ShopInfo(@NotNull BackpackArenaPlugin plugin, @NotNull Player viewer, @NotNull PlayerSession session) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.viewer = Objects.requireNonNull(viewer, "viewer");
        this.session = Objects.requireNonNull(session, "session");
    }

    ItemStack banish(RunState run, boolean banishArmed) {
        if (!run.banishUnlocked()) {
            return ItemRenderer.button(Material.GRAY_DYE, "Камень изгнания", Palette.MUTED,
                    "Открывается на " + run.content().progression().banishLevel() + " уровне аккаунта");
        }
        ItemStack stack = ItemRenderer.button(Material.BARRIER, banishArmed ? "Изгнание: выберите товар"
                        : "Камень изгнания · " + run.nextBanishCost() + " зол.", Palette.RED,
                "Убирает товар из магазина до конца матча", "Изгнано в этом матче: " + run.banished().size(),
                banishArmed ? "ЛКМ по карточке — изгнать · сюда — отмена" : "ЛКМ — затем выбрать товар");
        if (banishArmed) {
            QuestTexts.glint(stack);
        }
        return stack;
    }

    String[] fightLore(RunState run) {
        List<String> lore = new ArrayList<>();
        lore.add("Раунд " + run.round() + " · бой идёт автоматически");
        List<CraftingEngine.Match> ready = CraftingEngine.findMatches(run.grid(), run.recipes());
        lore.add(ready.isEmpty() ? "Готовых рецептов нет" : "Крафт после боя · готово: " + ready.size());
        double speed = plugin.matches().speed().chosenBy(viewer.getUniqueId());
        lore.add("⏩ Скорость боя: " + BattleSpeed.label(speed) + " · ПКМ — сменить (до ×3)");
        lore.add("Отсчёт 3-2-1 — здесь, затем перенос на поле боя");
        lore.add("ЛКМ — в бой · в бою Shift — быстрее");
        return lore.toArray(String[]::new);
    }

    /** «Выкуп»: последний проданный в этом раунде предмет за цену продажи. */
    ItemStack buyback(Shop shop) {
        Buyback.Entry last = shop.buyback().last();
        if (last == null) {
            return ItemRenderer.button("ui_hand", Material.HOPPER, "Выкуп · пусто", Palette.MUTED,
                    "Проданный предмет можно вернуть до конца раунда",
                    "за ту же цену, за которую он продан.");
        }
        List<String> lore = new ArrayList<>();
        lore.add("Проданы в этом раунде:");
        for (Buyback.Entry e : shop.buyback().list()) {
            lore.add("· " + e.getItem().def().name() + " — " + e.getPrice() + " зол.");
        }
        lore.add("ЛКМ — выкупить «" + last.getItem().def().name() + "» за " + last.getPrice() + " зол.");
        ItemStack stack = ItemRenderer.item(last.getItem().def(), last.getItem(), last.getPrice(), false, List.of());
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain("Выкуп: " + last.getItem().def().name(), Palette.GOLD));
        List<Component> lines = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
        for (String l : lore) {
            lines.add(Msg.plain(l, l.startsWith("ЛКМ") ? Palette.LIME : Palette.SOFT));
        }
        meta.lore(lines);
        stack.setItemMeta(meta);
        return stack;
    }

    /** «Обзор игры»: раунд, герой, доход следующего раунда, стоимость рюкзака, шансы редкостей. */
    ItemStack overview(RunState run) {
        EconomyConfig eco = run.content().economy();
        HeroDef hero = run.hero();
        int next = eco.income(run.round() + 1, false, 0);
        int withWin = eco.income(run.round() + 1, true, run.streak() + 1);
        List<String> odds = new ArrayList<>();
        double total = Math.max(1e-9, eco.weightsFor(run.round()).values().stream().mapToDouble(Double::doubleValue).sum());
        eco.weightsFor(run.round()).forEach((rarity, w) -> {
            if (w > 0) {
                odds.add(rarity.displayName().toLowerCase(Locale.ROOT) + " " + Math.round(w * 100 / total) + "%");
            }
        });
        return ItemRenderer.button(Material.MAP, "Обзор игры · раунд " + run.round(), Palette.TEXT,
                "Жизни " + run.lives() + " · победы " + run.wins() + "/" + eco.winsToFinish()
                        + (run.streak() > 1 ? " · серия " + run.streak() : ""),
                "Здоровье " + fmt(hero.maxHp()) + " · запас выносливости " + fmt(StaminaInfo.max(run)),
                StaminaInfo.line(run),
                "Золото в следующем раунде: " + next + " (с победой " + withWin + ")",
                "Стоимость рюкзака: " + run.grid().totalValue() + " золота",
                "Шансы в магазине: " + String.join(", ", odds));
    }

    /** Рюкзак соперника этого раунда: бот тренировки (собран заранее) или игрок дуэли; null — ждём. */
    RunState enemy(RunState run) {
        Match match = session.match();
        if (match.mode() == Match.Mode.TRAINING) {
            if (bot == null || botSeed != match.seed()) {
                botSeed = match.seed();
                bot = TrainingBots.forRound(run, botSeed);
            }
            return bot;
        }
        return match.opponentOf(session).map(PlayerSession::run).orElse(null);
    }

    /** «Соперник»: его рюкзак рядом с вашим. */
    ItemStack opponent(RunState run, RunState enemy) {
        if (enemy == null) {
            return ItemRenderer.button(Material.ZOMBIE_HEAD, "Соперник", Palette.MUTED, "Ждём соперника");
        }
        boolean training = session.match().mode() == Match.Mode.TRAINING;
        PlayerSession other = training ? null : session.match().opponentOf(session).orElse(null);
        String name = (other != null ? other.name() : enemy.ownerName()) + " · " + enemy.hero().name();
        return ItemRenderer.button(Material.ZOMBIE_HEAD, "Соперник: " + name, Palette.PURPLE,
                "Рюкзак: " + backpack(enemy),
                "Вы: " + backpack(run),
                training ? "Бот этого раунда — уже собран" : "Рюкзак на начало раунда");
    }

    private static String backpack(RunState run) {
        Map<Rarity, Integer> count = new EnumMap<>(Rarity.class);
        run.grid().items().forEach(p -> count.merge(p.item().def().rarity(), 1, Integer::sum));
        StringBuilder sb = new StringBuilder(run.grid().totalValue() + " золота");
        for (Map.Entry<Rarity, Integer> e : count.entrySet()) {
            sb.append(" · ").append(e.getKey().displayName().toLowerCase(Locale.ROOT)).append(" ").append(e.getValue());
        }
        return sb.toString();
    }

    static String fmt(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v).replace('.', ',');
    }
}

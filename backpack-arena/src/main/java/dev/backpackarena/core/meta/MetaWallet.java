package dev.backpackarena.core.meta;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Прогресс вне матча, связанный с экономикой: монеты, кубки, неоткрытые сундуки, таймер
 * бесплатного сундука, путь побед и ежедневные трофеи. Монеты хранит сам; карточки и самоцветы
 * из наград возвращает в {@link Reward} — их добавляет профиль. Баланс не уходит в минус,
 * этап трофеев и бесплатный сундук нельзя забрать дважды.
 */
public final class MetaWallet {

    public enum Result { OK, NOT_ENOUGH_COINS, NOT_READY, ALREADY_CLAIMED, NO_CHEST, UNKNOWN }

    private int coins;
    private int trophies;
    private final Map<String, Integer> chests = new LinkedHashMap<>();
    private long freeChestAt;
    private int winProgress;
    private String dailyDate = "";
    private int dailyTrophies;
    private int dailyClaimed;
    private String dealDate = "";

    public MetaWallet copy() {
        MetaWallet c = new MetaWallet();
        c.coins = coins;
        c.trophies = trophies;
        c.chests.putAll(chests);
        c.freeChestAt = freeChestAt;
        c.winProgress = winProgress;
        c.dailyDate = dailyDate;
        c.dailyTrophies = dailyTrophies;
        c.dailyClaimed = dailyClaimed;
        c.dealDate = dealDate;
        return c;
    }

    // ---------------------------------------------------------------- матч

    /**
     * Итог матча: монеты, кубки (в том числе в счёт ежедневных трофеев) и путь побед.
     * Возвращает id сундуков, полученных на пути побед (они кладутся в «Мои сундуки»).
     */
    public List<String> recordMatch(MetaConfig cfg, int roundWins, boolean fullRun, String today) {
        return recordMatch(cfg, roundWins, fullRun, today, true);
    }

    public List<String> recordMatch(MetaConfig cfg, int roundWins, boolean fullRun, String today, boolean ranked) {
        rollDay(today);
        addCoins(cfg.coinsPerMatch() + roundWins * cfg.coinsPerWin());
        if (ranked) {
            int gained = roundWins * cfg.trophiesPerWin() + (fullRun ? cfg.trophiesFullRun() : 0);
            trophies += gained;
            dailyTrophies += gained;
        }
        List<String> earned = new ArrayList<>();
        int cycle = cfg.winCycle();
        for (int i = 0; i < roundWins && cycle > 0; i++) {
            winProgress++;
            for (MetaConfig.WinStep step : cfg.winRoad()) {
                if (step.wins() == winProgress) {
                    addChest(step.chest());
                    earned.add(step.chest());
                }
            }
            if (winProgress >= cycle) {
                winProgress = 0;
            }
        }
        return earned;
    }

    // ---------------------------------------------------------------- бесплатный сундук

    public boolean freeChestReady(long now) {
        return now >= freeChestAt;
    }

    /** Миллисекунд до бесплатного сундука (0 — готов). */
    public long freeChestIn(long now) {
        return Math.max(0, freeChestAt - now);
    }

    /** Открывает бесплатный сундук и запускает таймер заново; null — ещё рано. */
    public Reward claimFree(MetaConfig cfg, long now, Random rng) {
        MetaConfig.ChestDef def = cfg.chest("free");
        if (!freeChestReady(now) || def == null) return null;
        freeChestAt = now + (long) (cfg.freeChestHours() * 3_600_000L);
        return grant(def.roll(rng));
    }

    // ---------------------------------------------------------------- сундуки

    public void addCoins(int amount) {
        coins = (int) Math.min(Integer.MAX_VALUE, (long) coins + Math.max(0, amount));
    }

    /** Тратит монеты; false — не хватает (баланс не уходит в минус). */
    public boolean spendCoins(int amount) {
        if (amount < 0 || coins < amount) return false;
        coins -= amount;
        return true;
    }

    public void addChest(String id) {
        chests.merge(id, 1, Integer::sum);
    }

    public int chestCount(String id) {
        return chests.getOrDefault(id, 0);
    }

    public Map<String, Integer> chests() {
        return Map.copyOf(chests);
    }

    /** Открывает сундук из «Моих сундуков»; null — такого сундука нет. */
    public Reward openChest(MetaConfig cfg, String id, Random rng) {
        MetaConfig.ChestDef def = cfg.chest(id);
        if (def == null || chestCount(id) <= 0) return null;
        if (chests.merge(id, -1, Integer::sum) <= 0) {
            chests.remove(id);
        }
        return grant(def.roll(rng));
    }

    // ---------------------------------------------------------------- ежедневные трофеи

    /** Новый день — обнуляет кубки за день и забранные этапы. */
    public void rollDay(String today) {
        if (!today.equals(dailyDate)) {
            dailyDate = today;
            dailyTrophies = 0;
            dailyClaimed = 0;
        }
    }

    public int dailyTrophies(String today) {
        rollDay(today);
        return dailyTrophies;
    }

    public boolean dailyClaimed(int stage) {
        return (dailyClaimed & (1 << stage)) != 0;
    }

    /**
     * Забирает этап ежедневных трофеев: самоцветы сразу (в Reward), сундук — в «Мои сундуки».
     */
    public Result claimDaily(MetaConfig cfg, int stage, String today) {
        rollDay(today);
        if (stage < 0 || stage >= cfg.daily().size()) return Result.UNKNOWN;
        MetaConfig.DailyStage s = cfg.daily().get(stage);
        if (dailyClaimed(stage)) return Result.ALREADY_CLAIMED;
        if (dailyTrophies < s.trophies()) return Result.NOT_READY;
        dailyClaimed |= 1 << stage;
        if (s.chest() != null) {
            addChest(s.chest());
        }
        return Result.OK;
    }

    // ---------------------------------------------------------------- магазин

    /** Покупка за монеты; null — не хватает монет. */
    public Reward buy(MetaConfig.ShopOffer offer, Random rng) {
        if (offer.price() < 0 || coins < offer.price()) return null;
        coins -= offer.price();
        Reward r = offer.lootbox() != null ? offer.lootbox().roll(rng) : new Reward(0, offer.cards(), 0);
        return grant(r);
    }

    /** Товар дня уже куплен сегодня. */
    public boolean dealTaken(String today) {
        return today.equals(dealDate);
    }

    /** Товар дня со скидкой, раз в сутки; null — уже куплен, нет товара или не хватает монет. */
    public Reward buyDeal(MetaConfig cfg, String today, Random rng) {
        MetaConfig.ShopOffer o = cfg.dailyDeal(today);
        if (o == null || dealTaken(today)) return null;
        Reward r = buy(new MetaConfig.ShopOffer(o.id(), o.name(), cfg.dealPrice(o), o.cards(), o.lootbox()), rng);
        if (r != null) {
            dealDate = today;
        }
        return r;
    }

    /** Монеты награды зачисляются сразу; карточки и самоцветы добавляет профиль. */
    private Reward grant(Reward r) {
        addCoins(r.coins());
        return r;
    }

    // ---------------------------------------------------------------- хранение

    /** Строка для базы: «coins=…;trophies=…;chests=id:n,id:n;…». */
    public String encode() {
        StringBuilder ch = new StringBuilder();
        chests.forEach((k, v) -> ch.append(ch.isEmpty() ? "" : ",").append(k).append(':').append(v));
        return "coins=" + coins + ";trophies=" + trophies + ";chests=" + ch + ";free=" + freeChestAt
                + ";win=" + winProgress + ";day=" + dailyDate + ";dayTrophies=" + dailyTrophies
                + ";dayClaimed=" + dailyClaimed + ";deal=" + dealDate;
    }

    public static MetaWallet decode(String text) {
        MetaWallet w = new MetaWallet();
        if (text == null || text.isBlank()) return w;
        for (String part : text.split(";")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            String k = part.substring(0, eq);
            String v = part.substring(eq + 1);
            try {
                switch (k) {
                    case "coins" -> w.coins = Integer.parseInt(v);
                    case "trophies" -> w.trophies = Integer.parseInt(v);
                    case "free" -> w.freeChestAt = Long.parseLong(v);
                    case "win" -> w.winProgress = Integer.parseInt(v);
                    case "day" -> w.dailyDate = v;
                    case "dayTrophies" -> w.dailyTrophies = Integer.parseInt(v);
                    case "dayClaimed" -> w.dailyClaimed = Integer.parseInt(v);
                    case "deal" -> w.dealDate = v;
                    case "chests" -> {
                        for (String c : v.split(",")) {
                            String[] kv = c.split(":");
                            if (kv.length == 2) {
                                w.chests.put(kv[0], Integer.parseInt(kv[1]));
                            }
                        }
                    }
                    default -> {
                    }
                }
            } catch (NumberFormatException ignored) {
                // повреждённое поле — значение по умолчанию
            }
        }
        return w;
    }

    public int coins() {
        return coins;
    }

    public int trophies() {
        return trophies;
    }

    public int winProgress() {
        return winProgress;
    }
}

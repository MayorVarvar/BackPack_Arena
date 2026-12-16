package dev.backpackarena.core.economy;

import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.run.Fishing;
import dev.backpackarena.core.run.RunState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Магазин игрока: предложения, покупка, продажа, реролл, резерв, камень изгнания. */
public final class Shop {

    public enum Result {
        OK("Готово"),
        NOT_ENOUGH_GOLD("Не хватает золота"),
        STORAGE_FULL("Хранилище заполнено"),
        EMPTY_SLOT("Здесь ничего нет"),
        BAG_NOT_EMPTY("Сначала освободите сумку"),
        ALREADY_USED("Уже использовано"),
        LOCKED("Ещё не открыто");

        private final String message;

        Result(String message) {
            this.message = message;
        }

        public String message() {
            return message;
        }
    }

    public static final class Offer {
        private final ItemDef item;
        private final boolean onSale;
        private boolean reserved;

        Offer(ItemDef item, boolean onSale) {
            this.item = item;
            this.onSale = onSale;
        }

        public ItemDef item() {
            return item;
        }

        public boolean onSale() {
            return onSale;
        }

        public boolean reserved() {
            return reserved;
        }
    }

    private final RunState run;
    private final List<Offer> offers = new ArrayList<>();
    private int rerollsThisRound;
    private int freeRerolls;
    private final Buyback buyback = new Buyback(5);

    public Shop(RunState run) {
        this.run = run;
    }

    private EconomyConfig eco() {
        return run.content().economy();
    }

    /** Новый раунд: счётчик рерролов сбрасывается, ассортимент обновляется (кроме резерва). */
    public void startRound() {
        rerollsThisRound = 0;
        buyback.clear();
        freeRerolls = 0;
        roll(false);
    }

    /** Бесплатные обновления до конца раунда (дар «Карта торговца»). */
    public void setFreeRerolls(int count) {
        freeRerolls = Math.max(0, count);
    }

    public int freeRerolls() {
        return freeRerolls;
    }

    /** Обновляет все незарезервированные слоты. {@code reset} — сбросить и резерв. */
    public void roll(boolean reset) {
        List<Offer> next = new ArrayList<>();
        for (int i = 0; i < eco().shopSize(); i++) {
            Offer old = i < offers.size() ? offers.get(i) : null;
            if (!reset && old != null && old.reserved) {
                next.add(old);
            } else {
                next.add(newOffer());
            }
        }
        offers.clear();
        offers.addAll(next);
    }

    /** Вызывается один раз при входе в тренировку. Резерв и обновления дальше работают как обычно. */
    public void offerFishingKit() {
        ItemDef rod = run.content().items().get(Fishing.ROD);
        if (offers.isEmpty() || rod == null || !canOffer(rod)) return;
        offers.set(offers.size() - 1, new Offer(rod, false));
        ItemDef apple = run.content().items().get("apple");
        if (offers.size() > 1 && apple != null && canOffer(apple)) {
            offers.set(offers.size() - 2, new Offer(apple, false));
        }
    }

    private boolean canOffer(ItemDef def) {
        return def.inShop() && def.rarity() != Rarity.UNIQUE && def.availableFor(run.hero().id())
                && !run.banished().contains(def.id()) && run.loadout().unlocked(def.id());
    }

    private Offer newOffer() {
        ItemDef def = pickItem(run.random());
        return def == null ? null : new Offer(def, run.random().nextDouble() < run.saleChance());
    }

    /**
     * Уникальные предметы не продаются (выбор в раунде unique-round), изгнанные и закрытые
     * аренами — тоже. Если для выпавшей редкости открытых предметов нет, берётся редкость ниже.
     */
    private ItemDef pickItem(Random rng) {
        Map<Rarity, Double> weights = eco().weightsFor(run.round());
        return randomItem(weightedRarity(weights, rng), rng);
    }

    /**
     * Случайный предмет из магазина героя редкости {@code rolled} (или ниже, если таких нет):
     * только предметы этого героя и общие, без изгнанных и закрытых аренами.
     */
    public ItemDef randomItem(Rarity rolled, Random rng) {
        for (int r = rolled.ordinal(); r >= 0; r--) {
            Rarity rarity = Rarity.values()[r];
            if (rarity == Rarity.UNIQUE) continue;
            List<ItemDef> pool = new ArrayList<>();
            for (ItemDef def : run.content().allItems()) {
                if (def.rarity() == rarity && canOffer(def)) {
                    pool.add(def);
                }
            }
            if (!pool.isEmpty()) return pool.get(rng.nextInt(pool.size()));
        }
        return null;
    }

    private static Rarity weightedRarity(Map<Rarity, Double> weights, Random rng) {
        double total = 0;
        for (double w : weights.values()) {
            total += w;
        }
        double roll = rng.nextDouble() * total;
        for (Map.Entry<Rarity, Double> e : weights.entrySet()) {
            roll -= e.getValue();
            if (roll <= 0) return e.getKey();
        }
        return Rarity.COMMON;
    }

    public int priceOf(Offer offer) {
        return offer.onSale ? eco().salePrice(offer.item.price()) : offer.item.price();
    }

    public Result buy(int slot) {
        Offer offer = slot >= 0 && slot < offers.size() ? offers.get(slot) : null;
        if (offer == null) return Result.EMPTY_SLOT;
        if (!run.hasStorageSpace()) return Result.STORAGE_FULL;
        if (!run.spend(priceOf(offer))) return Result.NOT_ENOUGH_GOLD;
        run.addToStorage(run.newInstance(offer.item));
        run.countBought();
        offers.set(slot, null);
        return Result.OK;
    }

    /** Цена следующего обновления: 0, пока есть бесплатные. */
    public int nextRerollCost() {
        return freeRerolls > 0 ? 0 : eco().rerollCost(rerollsThisRound + 1);
    }

    public Result reroll() {
        if (freeRerolls > 0) {
            // бесплатное обновление не дорожает следующие платные
            freeRerolls--;
            roll(false);
            return Result.OK;
        }
        if (!run.spend(nextRerollCost())) return Result.NOT_ENOUGH_GOLD;
        rerollsThisRound++;
        roll(false);
        return Result.OK;
    }

    /**
     * Камень изгнания: предмет из слота больше не появляется в этом матче (ни в магазине,
     * ни в выборе уникального), слот сразу заполняется новым предложением.
     */
    public Result banish(int slot) {
        Offer offer = slot >= 0 && slot < offers.size() ? offers.get(slot) : null;
        if (offer == null) return Result.EMPTY_SLOT;
        if (!run.banishUnlocked()) return Result.LOCKED;
        if (!run.spend(run.nextBanishCost())) return Result.NOT_ENOUGH_GOLD;
        run.banish(offer.item.id());
        // изгнанный предмет уходит и из остальных незарезервированных слотов
        for (int i = 0; i < offers.size(); i++) {
            Offer o = offers.get(i);
            if (o != null && (i == slot || (!o.reserved && o.item.id().equals(offer.item.id())))) {
                offers.set(i, newOffer());
            }
        }
        return Result.OK;
    }

    public Result toggleReserve(int slot) {
        Offer offer = slot >= 0 && slot < offers.size() ? offers.get(slot) : null;
        if (offer == null) return Result.EMPTY_SLOT;
        offer.reserved = !offer.reserved;
        return Result.OK;
    }

    /** Продаёт предмет из хранилища или рюкзака; до конца раунда его можно выкупить ({@link #buyBack()}). */
    public Result sell(ItemInstance inst) {
        int price = inst.def().sellPrice(eco().sellRatio());
        if (run.storage().remove(inst)) {
            run.addGold(price);
            buyback.add(inst, price);
            return Result.OK;
        }
        PlacedPiece piece = run.grid().find(inst).orElse(null);
        if (piece == null) return Result.EMPTY_SLOT;
        if (run.grid().remove(piece) != BackpackGrid.Result.OK) return Result.BAG_NOT_EMPTY;
        run.addGold(price);
        buyback.add(inst, price);
        return Result.OK;
    }

    /** Выкупает последний проданный в этом раунде предмет за цену продажи — в хранилище. */
    public Result buyBack() {
        Buyback.Entry last = buyback.last();
        if (last == null) return Result.EMPTY_SLOT;
        if (!run.hasStorageSpace()) return Result.STORAGE_FULL;
        if (!run.spend(last.getPrice())) return Result.NOT_ENOUGH_GOLD;
        buyback.removeLast();
        run.addToStorage(last.getItem());
        return Result.OK;
    }

    /** Проданные в этом раунде предметы, от последнего. */
    public Buyback buyback() {
        return buyback;
    }

    public List<Offer> offers() {
        return offers;
    }

    public int rerollsThisRound() {
        return rerollsThisRound;
    }
}

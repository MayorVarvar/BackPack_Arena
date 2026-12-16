package dev.backpackarena.plugin.match;

import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.GiftDef;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Обязательные выборы матча: дар сезона, реликвия, уникальный предмет. */
public final class MatchChoices {

    private static final float GIFT_SOUND_VOLUME = 0.8f;
    private static final float GIFT_SOUND_PITCH = 1.2f;

    private final MatchMenus menus;

    MatchChoices(@NotNull MatchMenus menus) {
        this.menus = Objects.requireNonNull(menus, "menus");
    }

    /** Дар сезона из предложенных в начале матча: сразу действует в магазине. */
    public void gift(@NotNull Player player, @NotNull PlayerSession session, int index) {
        RunState run = session.run();
        GiftDef gift = run.chooseGift(index);
        if (gift == null) return;

        GiftDef.Level level = run.giftStats();
        Msg.good(player, "Дар сезона: " + gift.name() + " (уровень " + run.giftLevel() + ") — "
                + String.join("; ", level.describe()));

        ItemInstance present = run.giftItem();
        if (present != null) Msg.good(player, "Дар принёс предмет: " + present.def().name() + " — он в хранилище.");

        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, GIFT_SOUND_VOLUME, GIFT_SOUND_PITCH);
        menus.openShop(player);
    }

    public void relic(@NotNull Player player, @NotNull PlayerSession session, @NotNull RelicDef relic) {
        RunState run = session.run();
        int level = run.loadout().relicLevel(relic.id());
        RelicDef leveled = relic.atLevel(level, run.content().collection().getArtifacts().getBonusPerLevel());

        run.addRelic(leveled);
        session.setRelicChoices(List.of());

        String levelText = level > 1 ? " (ур. " + level + ")" : "";
        Msg.good(player, "Реликвия получена: " + leveled.name() + levelText + " — " + leveled.description());
        menus.openShop(player);
    }

    public void unique(@NotNull Player player, @NotNull PlayerSession session, int index) {
        ItemInstance item = session.run().chooseUnique(index);
        if (item == null) return;

        Msg.good(player, "Уникальный предмет получен: " + item.def().name()
                + ". Он в хранилище — разложите его в рюкзаке.");
        menus.openShop(player);
    }

    public void rerollUniques(@NotNull Player player, @NotNull PlayerSession session) {
        int cost = session.run().content().economy().uniqueRerollCost();
        Shop.Result result = session.run().rerollUniques();
        if (result == Shop.Result.OK) {
            Msg.bar(player, "Новый выбор за " + cost + " зол.", NamedTextColor.GREEN);
            return;
        }

        String reason = result == Shop.Result.ALREADY_USED ? "Обновить выбор можно только один раз" : result.message();
        Msg.bar(player, reason, NamedTextColor.RED);
    }

    /** Реликвии на выбор: найденные киркой (или стартовые) общие и реликвии героя, без уже взятых. */
    @NotNull
    static List<RelicDef> rollRelics(@NotNull RunState run) {
        List<RelicDef> pool = new ArrayList<>();
        for (RelicDef relic : run.content().relics().values()) {
            if (canOffer(run, relic)) pool.add(relic);
        }

        Collections.shuffle(pool, run.random());
        int count = Math.min(run.content().economy().relicChoices(), pool.size());
        return List.copyOf(pool.subList(0, count));
    }

    private static boolean canOffer(RunState run, RelicDef relic) {
        boolean owned = run.relics().stream().anyMatch(o -> o.id().equals(relic.id()));
        return !owned && relic.availableFor(run.hero().id()) && run.loadout().relicFound(relic.id());
    }
}

package dev.backpackarena.plugin.gui

import dev.backpackarena.core.collection.CardDrops
import dev.backpackarena.core.collection.Currency
import dev.backpackarena.core.collection.DailyOffer
import dev.backpackarena.core.collection.DailyOffers
import dev.backpackarena.core.collection.OfferType
import dev.backpackarena.plugin.BackpackArenaPlugin
import dev.backpackarena.plugin.storage.PlayerProfile
import dev.backpackarena.plugin.tutorial.TutorialService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.inventory.ItemStack
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * «Предложения дня»: у каждого игрока свой набор (карты редкостей, кирки), новый в полночь.
 * Каждое предложение покупается один раз; набор можно перебросить несколько раз в день за самоцветы.
 *
 * ```
 * [верхняя полоса]
 * [← магазин]        [таймер]        [обновить N/3]
 * [ ] [1] [ ] [2] [ ] [3] [ ]
 * [ ] [4] [ ] [5] [ ] [6] [ ]
 * [нижние вкладки]
 * ```
 */
class DailyOffersMenu private constructor(
    private val plugin: BackpackArenaPlugin,
    viewer: Player,
    private val profile: PlayerProfile,
) : Menu(viewer, 6, Component.text("Предложения дня", Palette.GOLD), GuiTheme.DAILY_OFFERS) {

    private val rules get() = plugin.content().collection().offers
    private var offers: List<DailyOffer> = emptyList()

    private fun refresh() {
        val vault = profile.vault()
        vault.rollOffersDay(LocalDate.now().toString())
        offers = DailyOffers.generate(rules, vault.offersDay, profile.questSalt(), vault.offersRerolls).take(SLOTS.size)
    }

    override fun draw() {
        refresh()
        val inv = inventory
        Palette.fill(inv, Palette.PANEL)
        Hud.top(plugin, inv, GuiTheme.themed(viewer), profile)
        val vault = profile.vault()
        inv.setItem(BACK, ItemRenderer.button(Material.ARROW, "← Магазин", Palette.TEXT))
        val left = DailyOffers.format(DailyOffers.untilReset(LocalDateTime.now()))
        inv.setItem(TIMER, ItemRenderer.button(Material.CLOCK, "Обновится через $left", Palette.GOLD,
            "Каждый день в полночь — новый набор.", "Каждое предложение можно купить один раз.",
            "Куплено: ${offers.count { vault.offerBought(it.index) }} из ${offers.size}"))
        val rerollsLeft = (rules.rerolls - vault.offersRerolls).coerceAtLeast(0)
        val canReroll = rerollsLeft > 0 && profile.gems() >= rules.rerollGems
        val reroll = ItemRenderer.button(Material.SUNFLOWER, "Обновить набор · ${rules.rerollGems} самоцветов",
            if (canReroll) Palette.GREEN else Palette.MUTED,
            "Осталось сегодня: $rerollsLeft/${rules.rerolls}", "У вас ${profile.gems()} самоцветов",
            when {
                rerollsLeft <= 0 -> "Обновления кончились — новые завтра"
                !canReroll -> "Не хватает самоцветов"
                else -> "ЛКМ — новый набор (купленные тоже обновятся)"
            })
        ItemRenderer.amount(reroll, rerollsLeft)
        inv.setItem(REROLL, CollectionsMenu.glint(reroll, canReroll))

        for (i in SLOTS.indices) {
            inv.setItem(SLOTS[i], offers.getOrNull(i)?.let(::render) ?: Palette.pane(Palette.SLOT))
        }
        Hud.nav(inv, GuiTheme.themed(viewer), Hud.Tab.SHOP)
    }

    private fun title(o: DailyOffer): String = when (o.type) {
        OfferType.PICKAXES -> "${o.count} ${pickaxeWord(o.count)}"
        OfferType.CARDS -> o.rarity?.let { cardsText(it, o.count) } ?: "${o.count} карт случайных редкостей"
    }

    private fun render(o: DailyOffer): ItemStack {
        val bought = profile.vault().offerBought(o.index)
        val have = if (o.currency == Currency.GEMS) profile.gems() else profile.wallet().coins()
        val material = when (o.type) {
            OfferType.PICKAXES -> Material.IRON_PICKAXE
            OfferType.CARDS -> o.rarity?.let(::cardMaterial) ?: Material.PAPER
        }
        val color = when {
            bought -> Palette.MUTED
            o.type == OfferType.PICKAXES -> Palette.CYAN
            else -> o.rarity?.let { TextColor.color(it.color()) } ?: Palette.TEXT
        }
        val lore = mutableListOf<String>()
        lore += when (o.type) {
            OfferType.PICKAXES -> "Кирки — добыча артефактов (Коллекции → Артефакты)"
            OfferType.CARDS -> o.rarity?.let { "Улучшают предметы редкости «${it.displayName()}»" }
                ?: "Редкость каждой карты — случайная"
        }
        lore += "Цена: ${o.price} ${o.currency.label}"
        lore += when {
            bought -> "✔ Куплено — новое предложение завтра"
            have >= o.price -> "ЛКМ — купить"
            else -> "Не хватает ${o.price - have} ${o.currency.label}"
        }
        val stack = ItemRenderer.button(material, (if (bought) "✔ " else "") + title(o), color, *lore.toTypedArray())
        ItemRenderer.amount(stack, o.count)
        return CollectionsMenu.glint(stack, !bought && have >= o.price)
    }

    override fun clickTop(slot: Int, event: InventoryClickEvent) {
        if (slot == BACK) {
            MetaShopMenu.open(plugin, viewer)
            return
        }
        if (Hud.click(plugin, viewer, slot, Hud.Tab.SHOP)) {
            if (slot in SHOP_TAB) MetaShopMenu.open(plugin, viewer)
            return
        }
        if (slot == REROLL) {
            reroll()
            return
        }
        val i = SLOTS.indexOf(slot)
        if (i >= 0) offers.getOrNull(i)?.let(::buy)
    }

    private fun reroll() {
        refresh()
        val vault = profile.vault()
        when {
            vault.offersRerolls >= rules.rerolls -> deny("Обновления на сегодня кончились")
            !profile.spendGems(rules.rerollGems) -> deny("Нужно ${rules.rerollGems} самоцветов, у вас ${profile.gems()}")
            else -> {
                vault.rerollOffers()
                plugin.database().saveProfile(profile)
                viewer.playSound(viewer.location, Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.1f)
                Msg.bar(viewer, "Новый набор предложений (−${rules.rerollGems} самоцветов)", Palette.LIME)
                render()
            }
        }
    }

    private fun buy(o: DailyOffer) {
        refresh()
        val vault = profile.vault()
        if (vault.offerBought(o.index)) {
            Msg.bar(viewer, "Уже куплено — новое предложение завтра", Palette.MUTED)
            return
        }
        val paid = if (o.currency == Currency.GEMS) profile.spendGems(o.price) else profile.wallet().spendCoins(o.price)
        if (!paid) {
            deny("Не хватает ${o.currency.label}: нужно ${o.price}")
            return
        }
        val got = when (o.type) {
            OfferType.PICKAXES -> {
                vault.addPickaxes(o.count)
                title(o)
            }
            OfferType.CARDS -> {
                val r = o.rarity
                if (r != null) {
                    vault.addCards(r, o.count)
                    title(o)
                } else {
                    "${o.count} карт: " + CardDrops.describe(profile.addCards(o.count))
                }
            }
        }
        vault.markOfferBought(o.index)
        plugin.database().saveProfile(profile)
        viewer.playSound(viewer.location, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.4f)
        Msg.bar(viewer, "Куплено: $got (−${o.price} ${o.currency.label})", Palette.LIME)
        render()
    }

    private fun deny(text: String) {
        Msg.bar(viewer, text, Palette.RED)
        viewer.playSound(viewer.location, Sound.ENTITY_VILLAGER_NO, 0.6f, 1f)
    }

    companion object {
        private const val BACK = 9
        private const val TIMER = 13
        private const val REROLL = 17
        private val SLOTS = intArrayOf(20, 22, 24, 29, 31, 33)
        private val SHOP_TAB = intArrayOf(45, 46)

        @JvmStatic
        fun open(plugin: BackpackArenaPlugin, viewer: Player) {
            plugin.database().loadProfile(viewer.uniqueId, viewer.name) { profile ->
                if (viewer.isOnline) {
                    DailyOffersMenu(plugin, viewer, profile).open()
                    plugin.tutorial().on(viewer, TutorialService.Trigger.OFFERS_OPENED)
                }
            }
        }

        /** Краткая строка для плитки магазина: «2 из 6 куплено · обновится через 3ч 35м». */
        @JvmStatic
        fun summary(plugin: BackpackArenaPlugin, profile: PlayerProfile): List<String> {
            val rules = plugin.content().collection().offers
            val vault = profile.vault().copy()
            vault.rollOffersDay(LocalDate.now().toString())
            val offers = DailyOffers.generate(rules, vault.offersDay, profile.questSalt(), vault.offersRerolls)
            val bought = offers.count { vault.offerBought(it.index) }
            return listOf(
                "Карты редкостей и кирки — свой набор каждый день",
                "Куплено: $bought из ${offers.size} · обновлений: ${(rules.rerolls - vault.offersRerolls).coerceAtLeast(0)}/${rules.rerolls}",
                "Обновится через " + DailyOffers.format(DailyOffers.untilReset(LocalDateTime.now())),
                "ЛКМ — открыть",
            )
        }

        private fun pickaxeWord(n: Int): String {
            val one = n % 10 == 1 && n % 100 != 11
            val few = n % 10 in 2..4 && n % 100 !in 12..14
            return if (one) "кирка" else if (few) "кирки" else "кирок"
        }
    }
}

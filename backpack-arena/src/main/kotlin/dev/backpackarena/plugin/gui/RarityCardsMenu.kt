package dev.backpackarena.plugin.gui

import dev.backpackarena.core.collection.CardDrops
import dev.backpackarena.core.model.Rarity
import dev.backpackarena.plugin.BackpackArenaPlugin
import dev.backpackarena.plugin.storage.PlayerProfile
import dev.backpackarena.plugin.tutorial.TutorialService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent

/**
 * Карты редкостей: сколько карт каждой редкости и что ими можно улучшить. Нажатие на карту
 * открывает предметы этой редкости в коллекции (сначала те, на которые уже хватает).
 *
 * ```
 * [верхняя полоса]
 * [← коллекции]      [  справка  ]
 * [   ] [обычные] [ ] [редкие] [ ] [эпические] [   ]
 * [   ] [легенд.] [ ] [мифич.] [ ] [уникальн.] [   ]
 *              [можно улучшить сейчас]
 * [нижние вкладки]
 * ```
 */
class RarityCardsMenu private constructor(
    private val plugin: BackpackArenaPlugin,
    viewer: Player,
    private val profile: PlayerProfile,
) : Menu(viewer, 6, Component.text("Карты редкостей", Palette.GOLD), GuiTheme.RARITY_CARDS) {

    private val content get() = plugin.content()

    override fun draw() {
        val inv = inventory
        Palette.fill(inv, Palette.PANEL)
        Hud.top(plugin, inv, GuiTheme.themed(viewer), profile)
        inv.setItem(BACK, ItemRenderer.button(Material.ARROW, "← Коллекции", Palette.TEXT, "Вернуться к предметам"))
        inv.setItem(INFO, ItemRenderer.button(Material.BOOK, "Карты редкостей", Palette.GOLD,
            "Карты дают за матчи, победы, сундуки, задания", "и в «Магазин → Предложения дня».",
            "Предмет улучшается картами СВОЕЙ редкости + монетами.",
            "Нажмите на карту — покажем, что ею можно улучшить."))

        val locked = content.arenas().locked(profile.wallet().trophies())
        var total = 0
        for ((i, r) in Rarity.entries.withIndex()) {
            val have = profile.vault().cards(r)
            val items = content.allItems().filter { !it.isBag && it.rarity() == r }
            val open = items.filter { it.id() !in locked }
            val costs = open.associateWith { upgradeCost(content, profile, it) }
            val can = open.count { profile.canAfford(costs[it]) }
            total += can
            val maxed = open.count { costs[it] == null }
            val next = costs.values.filterNotNull().minByOrNull { it.cards }
            val lore = mutableListOf(
                "У вас: ${cardsText(r, have)}",
                "Предметов этой редкости: ${items.size}" + if (open.size < items.size) " (открыто ${open.size})" else "",
            )
            if (maxed > 0) lore += "На максимуме: $maxed"
            lore += if (can > 0) "✔ Можно улучшить сейчас: $can" else "Сейчас улучшить нечего"
            if (next != null) lore += "Ближайшее улучшение: ${next.cards} карт + ${next.coins} монет"
            lore += "ЛКМ — показать предметы этой редкости"
            val name = CardDrops.cardWord(r, 2).replaceFirstChar { it.uppercase() } + " карты · $have"
            val stack = ItemRenderer.button(cardMaterial(r), name, TextColor.color(r.color()), *lore.toTypedArray())
            ItemRenderer.amount(stack, have)
            inv.setItem(CARDS[i], CollectionsMenu.glint(stack, can > 0))
        }
        inv.setItem(UPGRADABLE, CollectionsMenu.glint(ItemRenderer.button(Material.EXPERIENCE_BOTTLE,
            "Можно улучшить сейчас: $total", if (total > 0) Palette.LIME else Palette.MUTED,
            "Все предметы, на которые хватает карт и монет", "Монет: ${profile.wallet().coins()}",
            "ЛКМ — показать"), total > 0))
        Hud.nav(inv, GuiTheme.themed(viewer), Hud.Tab.COLLECTIONS)
    }

    override fun clickTop(slot: Int, event: InventoryClickEvent) {
        if (slot == BACK || slot in COLLECTIONS_TAB) {
            click()
            CollectionsMenu.open(plugin, viewer, CollectionsMenu.View.ITEMS)
            return
        }
        if (Hud.click(plugin, viewer, slot, Hud.Tab.COLLECTIONS)) return
        val i = CARDS.indexOf(slot)
        when {
            i >= 0 -> {
                click()
                CollectionsMenu.openFiltered(plugin, viewer, Rarity.entries[i], false)
            }
            slot == UPGRADABLE -> {
                click()
                CollectionsMenu.openFiltered(plugin, viewer, null, true)
            }
        }
    }

    private fun click() = viewer.playSound(viewer.location, Sound.UI_BUTTON_CLICK, 0.5f, 1.3f)

    companion object {
        private const val BACK = 9
        private const val INFO = 13
        private val CARDS = intArrayOf(20, 22, 24, 29, 31, 33)
        private const val UPGRADABLE = 40
        private val COLLECTIONS_TAB = intArrayOf(47, 48)

        @JvmStatic
        fun open(plugin: BackpackArenaPlugin, viewer: Player, profile: PlayerProfile) {
            RarityCardsMenu(plugin, viewer, profile).open()
            plugin.tutorial().on(viewer, TutorialService.Trigger.CARDS_OPENED)
        }

        @JvmStatic
        fun open(plugin: BackpackArenaPlugin, viewer: Player) {
            plugin.database().loadProfile(viewer.uniqueId, viewer.name) { profile ->
                if (viewer.isOnline) open(plugin, viewer, profile)
            }
        }
    }
}

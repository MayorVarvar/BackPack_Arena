package dev.backpackarena.plugin.gui

import dev.backpackarena.core.collection.ArtifactDig
import dev.backpackarena.core.collection.CollectionQuery
import dev.backpackarena.core.collection.FoundFilter
import dev.backpackarena.core.collection.SortMode
import dev.backpackarena.core.collection.UpgradeCost
import dev.backpackarena.core.model.HeroDef
import dev.backpackarena.core.model.ItemCategory
import dev.backpackarena.core.model.ItemDef
import dev.backpackarena.core.model.Rarity
import dev.backpackarena.core.model.RelicDef
import dev.backpackarena.plugin.BackpackArenaPlugin
import dev.backpackarena.plugin.match.Match
import dev.backpackarena.plugin.storage.PlayerProfile
import dev.backpackarena.plugin.tutorial.TutorialService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.inventory.ItemStack
import java.util.EnumMap
import java.util.UUID

/**
 * Вкладка «Коллекции» (переписана на Kotlin): предметы, герои, артефакты, рецепты.
 *
 * ```
 * [верхняя полоса: уровень, опыт, кирки, кубки, монеты, самоцветы]
 * [предметы ×2][герои ×2][артефакты ×2][рецепты ×2][страница]
 * [сетка 9×2]                 ← у героев сетка 9×3
 * [сетка 9×2]
 * [поиск][сортировка][↑↓][фильтр][редкость][улучшаемые][сброс][карты | кирка][итог]
 * [нижние вкладки]
 * ```
 * Предметы: ЛКМ — карточка, Shift+ЛКМ — улучшить картами своей редкости и монетами.
 * Артефакты: не найденные — под замком; «Добыть» тратит кирки. Поиск, сортировка и фильтры
 * запоминаются на игрока, пока сервер работает.
 */
class CollectionsMenu private constructor(
    private val plugin: BackpackArenaPlugin,
    viewer: Player,
    private val profile: PlayerProfile,
    private val view: View,
    private val upgrades: Boolean = false,
) : Menu(viewer, 6, Component.text(if (upgrades) "Улучшения" else "Коллекции", Palette.GOLD), when (view) {
    View.ITEMS -> if (upgrades) GuiTheme.UPGRADE_COLLECTION else GuiTheme.COLLECTIONS
    View.HEROES -> GuiTheme.COLLECTIONS_HEROES
    View.RELICS -> GuiTheme.COLLECTIONS_RELICS
}) {

    enum class View { ITEMS, HEROES, RELICS }

    private val content get() = plugin.content()
    private val cards = CollectionCards(plugin, profile)
    private val actions = CollectionActions(plugin, viewer, profile) { render() }
    private val query: CollectionQuery = queryOf(viewer.uniqueId, view)
    private val shown = mutableListOf<Any>()
    private var page: Int = pages.getOrDefault(key(viewer.uniqueId, view), 0)

    private val perPage get() = if (view == View.HEROES) 27 else 18

    // ---------------------------------------------------------------- данные

    private fun locked(): Set<String> = content.arenas().locked(profile.wallet().trophies())

    private fun level(d: ItemDef) = profile.itemLevel(d.id())

    private fun cost(d: ItemDef): UpgradeCost? = upgradeCost(content, profile, d)

    private fun canUpgrade(d: ItemDef) = d.id() !in locked() && profile.canAfford(cost(d))

    private fun relicLevel(r: RelicDef) = ArtifactDig.level(r, profile.vault(), content.collection().artifacts)

    private fun entries(): List<Any> = when (view) {
        View.ITEMS -> query.items(content.allItems(), ::level, ::canUpgrade)
        View.HEROES -> content.heroes().values.toList()
        View.RELICS -> query.relics(content.relics().values, ::relicLevel)
    }

    // ---------------------------------------------------------------- отрисовка

    override fun draw() {
        val inv = inventory
        val themed = GuiTheme.themed(viewer)
        Palette.fill(inv, Palette.PANEL)
        Hud.top(plugin, inv, themed, profile)
        tab(inv, themed, TAB_ITEMS, "tile_items", Material.CHEST, "Предметы · ${content.items().size}", view == View.ITEMS)
        tab(inv, themed, TAB_HEROES, "tile_profile", Material.ARMOR_STAND, "Герои · ${content.heroes().size}", view == View.HEROES)
        tab(inv, themed, TAB_RELICS, "tile_artifacts", Material.AMETHYST_CLUSTER, "Артефакты · ${content.relics().size}",
            view == View.RELICS)
        tab(inv, themed, TAB_RECIPES, "tile_recipes", Material.ANVIL, "Рецепты · ${content.recipes().size}", false)

        val all = entries()
        val pageCount = maxOf(1, (all.size + perPage - 1) / perPage)
        page = page.coerceIn(0, pageCount - 1)
        pages[key(viewer.uniqueId, view)] = page
        inv.setItem(PAGE, ItemRenderer.button("tile_check", Material.MAP, progress(), Palette.TEXT,
            "Показано: ${all.size}" + if (query.filtered && view != View.HEROES) " (фильтр)" else "",
            "Страница ${page + 1} из $pageCount", if (pageCount > 1) "ЛКМ — дальше · ПКМ — назад" else ""))

        shown.clear()
        shown.addAll(all.drop(page * perPage).take(perPage))
        val locked = locked()
        for (i in 0 until perPage) {
            inv.setItem(FIRST + i, shown.getOrNull(i)?.let { render(it, locked) } ?: Palette.pane(Palette.SLOT))
        }
        if (view != View.HEROES) controls(inv)
        Hud.nav(inv, themed, Hud.Tab.COLLECTIONS)
    }

    private fun progress(): String = when (view) {
        View.ITEMS -> "Обнаружено ${content.items().size - locked().size} из ${content.items().size}"
        View.HEROES -> "Открыто ${content.heroes().values.count(profile::hasHero)} / ${content.heroes().size}"
        View.RELICS -> "Найдено ${content.relics().values.count { relicLevel(it) > 0 }} из ${content.relics().size}"
    }

    private fun controls(inv: org.bukkit.inventory.Inventory) {
        val items = view == View.ITEMS
        inv.setItem(C_SEARCH, ItemRenderer.button(Material.NAME_TAG,
            if (query.search.isBlank()) "Поиск ${if (items) "предмета" else "артефакта"}…" else "Поиск: «${query.search}»",
            if (query.search.isBlank()) Palette.TEXT else Palette.GOLD,
            "ЛКМ — ввести название в чат", "ПКМ — сбросить поиск"))
        inv.setItem(C_SORT, ItemRenderer.button(Material.HOPPER, "Сортировка: ${query.sort.label}", Palette.TEXT,
            *SortMode.entries.filter { items || it != SortMode.PRICE }
                .map { (if (it == query.sort) "▶ " else "   ") + it.label }.toTypedArray(),
            "ЛКМ — дальше · ПКМ — назад"))
        inv.setItem(C_ORDER, ItemRenderer.button(if (query.descending) Material.SPECTRAL_ARROW else Material.ARROW,
            if (query.descending) "▼ По убыванию" else "▲ По возрастанию", Palette.TEXT,
            "Редкость и уровень по убыванию — самые редкие", "и прокачанные сверху", "ЛКМ — сменить"))
        if (items) {
            inv.setItem(C_FILTER, ItemRenderer.button(Material.COMPARATOR,
                "Тип: ${query.category?.displayName() ?: "все"}", if (query.category == null) Palette.TEXT else Palette.GOLD,
                *(listOf<ItemCategory?>(null) + ItemCategory.entries)
                    .map { (if (it == query.category) "▶ " else "   ") + (it?.displayName() ?: "Все") }.toTypedArray(),
                "ЛКМ — дальше · ПКМ — назад"))
        } else {
            inv.setItem(C_FILTER, ItemRenderer.button(Material.COMPARATOR, "Показать: ${query.found.label}",
                if (query.found == FoundFilter.ALL) Palette.TEXT else Palette.GOLD,
                *FoundFilter.entries.map { (if (it == query.found) "▶ " else "   ") + it.label }.toTypedArray(),
                "ЛКМ — дальше"))
        }
        val r = query.rarity
        inv.setItem(C_RARITY, ItemRenderer.button(Material.AMETHYST_SHARD, "Редкость: ${r?.displayName() ?: "все"}",
            r?.let { TextColor.color(it.color()) } ?: Palette.TEXT,
            *(listOf<Rarity?>(null) + Rarity.entries).map { (if (it == r) "▶ " else "   ") + (it?.displayName() ?: "Все") }
                .toTypedArray(),
            "ЛКМ — дальше · ПКМ — назад"))
        if (items) {
            val can = content.allItems().count(::canUpgrade)
            inv.setItem(C_UPGRADABLE, glint(ItemRenderer.button(Material.EXPERIENCE_BOTTLE,
                if (query.upgradableOnly) "✔ Только можно улучшить" else "Можно улучшить: $can",
                if (can > 0) Palette.LIME else Palette.MUTED,
                "Предметы, на которые хватает карт и монет", "ЛКМ — ${if (query.upgradableOnly) "показать все" else "показать только их"}"),
                query.upgradableOnly))
        }
        inv.setItem(C_RESET, ItemRenderer.button(Material.BARRIER, "Сбросить фильтры",
            if (query.filtered) Palette.RED else Palette.MUTED, "Поиск, тип, редкость — как было"))
        if (items) {
            val vault = profile.vault()
            inv.setItem(C_SPECIAL, ItemRenderer.button("tile_cards", Material.PAPER, "Карты редкостей · ${vault.totalCards()}",
                Palette.BLUE,
                *Rarity.entries.map { "${it.displayName()}: ${vault.cards(it)}" }.toTypedArray(),
                "ЛКМ — карты: что можно улучшить"))
            inv.setItem(C_INFO, ItemRenderer.button(Material.ANVIL, "Улучшение предметов", Palette.PURPLE,
                "Shift+ЛКМ по предмету — улучшить", "Цена: карты его редкости + монеты",
                String.format(java.util.Locale.ROOT, "Уровень: +%.0f%% к урону и эффектам",
                    content.progression().upgrades().bonusPerLevel() * 100),
                "Максимум — ${content.progression().upgrades().maxLevel()} уровень", "Монет: ${profile.wallet().coins()}"))
        } else {
            val rules = content.collection().artifacts
            val picks = profile.vault().pickaxes
            val dig = ItemRenderer.button(Material.IRON_PICKAXE, "Добыть артефакт · ${rules.digCost} кирок",
                if (picks >= rules.digCost) Palette.GOLD else Palette.MUTED,
                "У вас $picks кирок", "Случайный артефакт: новый — открывается",
                "для матчей, повтор — копия к уровню", "ЛКМ — добыть · Shift+ЛКМ — до 10 раз")
            ItemRenderer.amount(dig, (picks / rules.digCost))
            inv.setItem(C_SPECIAL, glint(dig, picks >= rules.digCost))
            inv.setItem(C_INFO, ItemRenderer.button("tile_artifacts", Material.AMETHYST_CLUSTER, "Как работают артефакты",
                Palette.PURPLE,
                "В матче реликвию выбирают только из открытых", "артефактов. Открыты сразу: " +
                    content.relics().values.count { rules.isStarter(it) } + " базовых, остальные — киркой.",
                "Копии повышают уровень: " + rules.levelCopies.joinToString(" / ") + " копий",
                String.format(java.util.Locale.ROOT, "Уровень: +%.0f%% к бонусам артефакта", rules.bonusPerLevel * 100)))
        }
    }

    private fun render(o: Any, locked: Set<String>): ItemStack = when (o) {
        is ItemDef -> cards.item(o, locked)
        is HeroDef -> ItemCards.hero(o, false, if (profile.hasHero(o))
            "Уровень " + content.progression().heroLevel(profile.heroXp(o.id())) else "Закрыт · ${o.unlockGems()} самоцветов")
        is RelicDef -> cards.relic(o)
        else -> Palette.pane(Palette.SLOT)
    }

    // ---------------------------------------------------------------- клики

    override fun clickTop(slot: Int, event: InventoryClickEvent) {
        if (upgrades && slot in 47..48) {
            open(plugin, viewer, View.ITEMS)
            return
        }
        if (Hud.click(plugin, viewer, slot, Hud.Tab.COLLECTIONS)) return
        val target = when {
            BigTiles.`in`(slot, *TAB_ITEMS) -> View.ITEMS
            BigTiles.`in`(slot, *TAB_HEROES) -> View.HEROES
            BigTiles.`in`(slot, *TAB_RELICS) -> View.RELICS
            else -> null
        }
        if (target != null) {
            if (target != view || upgrades) {
                click()
                CollectionsMenu(plugin, viewer, profile, target).open()
                if (target == View.RELICS) plugin.tutorial().on(viewer, TutorialService.Trigger.ARTIFACTS_OPENED)
            }
            return
        }
        if (BigTiles.`in`(slot, *TAB_RECIPES)) {
            RecipeMenu(plugin, viewer, null).open()
            return
        }
        val right = event.click == ClickType.RIGHT || event.click == ClickType.SHIFT_RIGHT
        if (slot == PAGE) {
            val count = maxOf(1, (entries().size + perPage - 1) / perPage)
            page = Math.floorMod(page + if (right) -1 else 1, count)
            render()
            return
        }
        if (view != View.HEROES && slot in C_SEARCH..C_INFO) {
            control(slot, right, event.isShiftClick)
            return
        }
        val o = shown.getOrNull(slot - FIRST) ?: return
        when (o) {
            is ItemDef -> when {
                o.id() in locked() -> Msg.bar(viewer, "Предмет откроется на новой арене", Palette.MUTED)
                event.isShiftClick -> actions.upgrade(o)
                else -> ItemCardMenu(plugin, viewer, o).open()
            }
            is HeroDef -> plugin.matches().openHeroSelect(viewer, Match.Mode.TRAINING)
            is RelicDef -> if (relicLevel(o) <= 0) Msg.bar(viewer, "Артефакт не найден — добудьте его киркой", Palette.MUTED)
        }
    }

    private fun control(slot: Int, right: Boolean, shift: Boolean) {
        val items = view == View.ITEMS
        when (slot) {
            C_SEARCH -> if (right) {
                query.search = ""
            } else {
                ChatPrompt.instance.ask(viewer, "Поиск ${if (items) "предмета" else "артефакта"}: напишите часть названия.") { text ->
                    query.search = text ?: query.search
                    page = 0
                    pages[key(viewer.uniqueId, view)] = 0
                    CollectionsMenu(plugin, viewer, profile, view, upgrades).open()
                }
                return
            }
            C_SORT -> {
                val modes = SortMode.entries.filter { items || it != SortMode.PRICE }
                query.sort = cycle(modes, query.sort, right)
            }
            C_ORDER -> query.descending = !query.descending
            C_FILTER -> if (items) {
                query.category = cycle(listOf<ItemCategory?>(null) + ItemCategory.entries, query.category, right)
            } else {
                query.found = cycle(FoundFilter.entries, query.found, right)
            }
            C_RARITY -> query.rarity = cycle(listOf<Rarity?>(null) + Rarity.entries, query.rarity, right)
            C_UPGRADABLE -> if (items) query.upgradableOnly = !query.upgradableOnly else return
            C_RESET -> query.reset()
            C_SPECIAL -> {
                if (items) RarityCardsMenu.open(plugin, viewer, profile) else actions.dig(if (shift) 10 else 1)
                return
            }
            else -> return
        }
        page = 0
        click()
        render()
    }

    private fun click() = viewer.playSound(viewer.location, Sound.UI_BUTTON_CLICK, 0.5f, 1.3f)

    companion object {
        private val TAB_ITEMS = intArrayOf(9, 10)
        private val TAB_HEROES = intArrayOf(11, 12)
        private val TAB_RELICS = intArrayOf(13, 14)
        private val TAB_RECIPES = intArrayOf(15, 16)
        private const val PAGE = 17
        private const val FIRST = 18
        private const val C_SEARCH = 36
        private const val C_SORT = 37
        private const val C_ORDER = 38
        private const val C_FILTER = 39
        private const val C_RARITY = 40
        private const val C_UPGRADABLE = 41
        private const val C_RESET = 42
        private const val C_SPECIAL = 43
        private const val C_INFO = 44

        /** Поиск и фильтры на игрока (до перезапуска сервера). */
        private val queries = HashMap<UUID, EnumMap<View, CollectionQuery>>()
        private val pages = HashMap<String, Int>()

        private fun key(player: UUID, view: View) = "$player/$view"

        private fun queryOf(player: UUID, view: View): CollectionQuery =
            queries.getOrPut(player) { EnumMap(View::class.java) }.getOrPut(view) { CollectionQuery() }

        @JvmStatic
        @JvmOverloads
        fun open(plugin: BackpackArenaPlugin, viewer: Player, view: View, upgrades: Boolean = false) {
            plugin.database().loadProfile(viewer.uniqueId, viewer.name) { profile ->
                if (viewer.isOnline) {
                    CollectionsMenu(plugin, viewer, profile, view, upgrades).open()
                    plugin.tutorial().on(viewer,
                        if (view == View.RELICS) TutorialService.Trigger.ARTIFACTS_OPENED else TutorialService.Trigger.COLLECTIONS_OPENED)
                }
            }
        }

        /**
         * Предметы одной редкости (или все) — из меню карт: что можно улучшить картами этой
         * редкости; [upgradableOnly] — только те, на которые уже хватает.
         */
        @JvmStatic
        fun openFiltered(plugin: BackpackArenaPlugin, viewer: Player, rarity: Rarity?, upgradableOnly: Boolean) {
            val q = queryOf(viewer.uniqueId, View.ITEMS)
            q.reset()
            q.rarity = rarity
            q.upgradableOnly = upgradableOnly
            q.category = null
            q.sort = SortMode.LEVEL
            pages[key(viewer.uniqueId, View.ITEMS)] = 0
            open(plugin, viewer, View.ITEMS, upgrades = true)
        }

        /** Улучшения: предметы по уровню, улучшаемые сверху. */
        @JvmStatic
        fun openUpgrades(plugin: BackpackArenaPlugin, viewer: Player) {
            val q = queryOf(viewer.uniqueId, View.ITEMS)
            q.sort = SortMode.LEVEL
            q.descending = true
            open(plugin, viewer, View.ITEMS, upgrades = true)
        }

        private fun tab(inv: org.bukkit.inventory.Inventory, themed: Boolean, slots: IntArray, icon: String, fallback: Material,
                        name: String, active: Boolean) {
            val item = ItemRenderer.button(icon + "_w2", fallback, name, if (active) Palette.GOLD else Palette.TEXT,
                if (active) "Открыто" else "ЛКМ — открыть")
            Tiles.tile(inv, themed, item, slots[0], slots)
        }

        private fun <T> cycle(list: List<T>, current: T, back: Boolean): T {
            val i = list.indexOf(current).coerceAtLeast(0)
            return list[Math.floorMod(i + if (back) -1 else 1, list.size)]
        }

        internal fun glint(stack: ItemStack, on: Boolean): ItemStack {
            if (on) {
                val meta = stack.itemMeta
                meta.setEnchantmentGlintOverride(true)
                stack.itemMeta = meta
            }
            return stack
        }
    }
}

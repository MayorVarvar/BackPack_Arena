package dev.backpackarena.core.collection

import dev.backpackarena.core.model.ItemCategory
import dev.backpackarena.core.model.ItemDef
import dev.backpackarena.core.model.Rarity
import dev.backpackarena.core.model.RelicDef

/** Порядок в коллекции. По убыванию: самые редкие / самые прокачанные — сверху. */
enum class SortMode(val label: String) {
    RARITY("Редкость"),
    LEVEL("Уровень"),
    NAME("Название"),
    PRICE("Цена"),
}

/** Фильтр артефактов по находке. */
enum class FoundFilter(val label: String) { ALL("Все"), FOUND("Найденные"), MISSING("Не найденные") }

/**
 * Поиск, сортировка и фильтры вкладок «Предметы» и «Артефакты». Изменяемый: меню хранит один
 * запрос на игрока, пока сервер работает.
 */
class CollectionQuery {
    var search: String = ""
    var sort: SortMode = SortMode.RARITY
    var descending: Boolean = true
    var category: ItemCategory? = null
    var rarity: Rarity? = null
    var upgradableOnly: Boolean = false
    var found: FoundFilter = FoundFilter.ALL

    fun reset() {
        search = ""
        sort = SortMode.RARITY
        descending = true
        category = null
        rarity = null
        upgradableOnly = false
        found = FoundFilter.ALL
    }

    /** Есть ли активные фильтры (кроме сортировки). */
    val filtered: Boolean
        get() = search.isNotBlank() || category != null || rarity != null || upgradableOnly || found != FoundFilter.ALL

    /**
     * Предметы по запросу. [level] — уровень предмета у игрока, [canUpgrade] — хватает ли карт и
     * монет на следующий уровень (такие предметы при сортировке по уровню идут первыми среди равных).
     */
    fun items(all: Collection<ItemDef>, level: (ItemDef) -> Int, canUpgrade: (ItemDef) -> Boolean): List<ItemDef> {
        val list = all.filter { d ->
            matches(d.name(), search) &&
                (category == null || d.category() == category) &&
                (rarity == null || d.rarity() == rarity) &&
                (!upgradableOnly || canUpgrade(d))
        }
        val byName = compareBy<ItemDef> { it.name() }
        val order: Comparator<ItemDef> = when (sort) {
            SortMode.RARITY -> compareBy<ItemDef> { it.rarity() }.thenBy { level(it) }
            SortMode.LEVEL -> compareBy<ItemDef> { level(it) }.thenBy { canUpgrade(it) }.thenBy { it.rarity() }
            SortMode.NAME -> compareByDescending { it.name() }   // «по убыванию» для названия — А→Я
            SortMode.PRICE -> compareBy<ItemDef> { it.price() }.thenBy { it.rarity() }
        }
        val directed = if (descending) order.reversed() else order
        return list.sortedWith(directed.thenComparing(byName))
    }

    /** Артефакты по запросу; [level] — уровень у игрока (0 — не найден). */
    fun relics(all: Collection<RelicDef>, level: (RelicDef) -> Int): List<RelicDef> {
        val list = all.filter { r ->
            matches(r.name(), search) &&
                (rarity == null || r.rarity() == rarity) &&
                when (found) {
                    FoundFilter.ALL -> true
                    FoundFilter.FOUND -> level(r) > 0
                    FoundFilter.MISSING -> level(r) <= 0
                }
        }
        val order: Comparator<RelicDef> = when (sort) {
            SortMode.RARITY, SortMode.PRICE -> compareBy<RelicDef> { it.rarity() }.thenBy { level(it) }
            SortMode.LEVEL -> compareBy<RelicDef> { level(it) }.thenBy { it.rarity() }
            SortMode.NAME -> compareByDescending { it.name() }
        }
        val directed = if (descending) order.reversed() else order
        return list.sortedWith(directed.thenComparing(compareBy { it.name() }))
    }

    companion object {
        /** Поиск без учёта регистра, «ё» = «е»; несколько слов — все должны встретиться. */
        @JvmStatic
        fun matches(name: String, search: String): Boolean {
            if (search.isBlank()) return true
            val hay = normalize(name)
            return normalize(search).split(' ').filter { it.isNotEmpty() }.all { it in hay }
        }

        private fun normalize(s: String) = s.lowercase().replace('ё', 'е').trim()
    }
}

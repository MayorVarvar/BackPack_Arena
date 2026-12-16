package dev.backpackarena.core.economy

import dev.backpackarena.core.grid.ItemInstance

/**
 * Проданные в этом раунде предметы: их можно выкупить обратно за ту же цену, за которую они
 * проданы (уровень, поворот и запрет крафта сохраняются). Новый раунд очищает список.
 */
class Buyback(private val limit: Int = 5) {

    /** Проданный предмет и золото, полученное за него. */
    class Entry(val item: ItemInstance, val price: Int)

    private val entries = ArrayDeque<Entry>()

    fun add(item: ItemInstance, price: Int) {
        entries.addLast(Entry(item, price))
        while (entries.size > limit) entries.removeFirst()
    }

    /** Последний проданный — его выкупает кнопка «Выкуп». */
    fun last(): Entry? = entries.lastOrNull()

    /** От последнего проданного к первому. */
    fun list(): List<Entry> = entries.reversed()

    fun removeLast(): Entry? = entries.removeLastOrNull()

    fun isEmpty(): Boolean = entries.isEmpty()

    fun clear() = entries.clear()
}

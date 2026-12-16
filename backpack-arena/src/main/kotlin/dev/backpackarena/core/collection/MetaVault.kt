package dev.backpackarena.core.collection

import dev.backpackarena.core.model.Rarity
import java.util.EnumMap

/**
 * Коллекция игрока вне матча: карты по редкостям, кирки, найденные артефакты (копии), состояние
 * предложений дня, а также настройки: скорость боя и шаг обучения в меню. Баланс карт и кирок не уходит в минус. Хранится в базе одной строкой ([encode]).
 */
class MetaVault {

    private val cards = EnumMap<Rarity, Int>(Rarity::class.java)
    private val artifacts = LinkedHashMap<String, Int>()

    var pickaxes: Int = 0
        private set

    /** День предложений (yyyy-MM-dd), рероллы за этот день и купленные позиции (биты). */
    var offersDay: String = ""
        private set
    var offersRerolls: Int = 0
        private set
    private var offersBought: Int = 0

    /** Выбранная скорость боя (множитель к replay-speed): 1.0 … 3.0. */
    var battleSpeed: Double = 1.0
        set(value) {
            field = if (value.isFinite()) value.coerceIn(0.5, 5.0) else 1.0
        }

    /** Обучение в меню: "" — не начато, имя шага — где остановились, [GUIDE_DONE] — пройдено. */
    var guide: String = ""
        set(value) {
            field = value.filter { it.isLetterOrDigit() || it == '_' }.take(32)
        }

    // ---------------------------------------------------------------- карты

    fun cards(rarity: Rarity): Int = cards[rarity] ?: 0

    fun totalCards(): Int = cards.values.sum()

    fun cardsByRarity(): Map<Rarity, Int> = EnumMap(cards)

    fun addCards(rarity: Rarity, count: Int) {
        if (count > 0) cards.merge(rarity, count, Int::plus)
    }

    fun addCards(split: Map<Rarity, Int>) = split.forEach { (r, n) -> addCards(r, n) }

    /** Тратит карты редкости; false — не хватает. */
    fun spendCards(rarity: Rarity, count: Int): Boolean {
        if (count < 0 || cards(rarity) < count) return false
        cards[rarity] = cards(rarity) - count
        return true
    }

    // ---------------------------------------------------------------- кирки

    fun addPickaxes(count: Int) {
        pickaxes += count.coerceAtLeast(0)
    }

    fun spendPickaxes(count: Int): Boolean {
        if (count < 0 || pickaxes < count) return false
        pickaxes -= count
        return true
    }

    // ---------------------------------------------------------------- артефакты

    /** Найдено копий артефакта (0 — не найден киркой). */
    fun copies(id: String): Int = artifacts[id] ?: 0

    fun artifactIds(): Set<String> = artifacts.keys.toSet()

    /** Добавляет копию; true — артефакт найден впервые. */
    fun addArtifact(id: String): Boolean {
        val before = copies(id)
        artifacts[id] = before + 1
        return before == 0
    }

    // ---------------------------------------------------------------- предложения дня

    /** Новый день — рероллы и покупки предложений обнуляются. */
    fun rollOffersDay(today: String) {
        if (today != offersDay) {
            offersDay = today
            offersRerolls = 0
            offersBought = 0
        }
    }

    fun offerBought(index: Int): Boolean = index in 0..30 && offersBought and (1 shl index) != 0

    fun markOfferBought(index: Int) {
        if (index in 0..30) offersBought = offersBought or (1 shl index)
    }

    /** Реролл: новый набор предложений, покупки прошлого набора не считаются. */
    fun rerollOffers() {
        offersRerolls++
        offersBought = 0
    }

    // ---------------------------------------------------------------- хранение

    fun copy(): MetaVault = decode(encode())

    /** «cards=COMMON:5,RARE:2;pick=3;art=id:2,id2:1;offers=2026-11-15:1:5;spd=1.5;guide=UPGRADE». */
    fun encode(): String {
        val c = cards.entries.filter { it.value > 0 }.joinToString(",") { "${it.key.name}:${it.value}" }
        val a = artifacts.entries.joinToString(",") { "${it.key}:${it.value}" }
        val base = "cards=$c;pick=$pickaxes;art=$a;offers=$offersDay:$offersRerolls:$offersBought"
        val speed = if (battleSpeed != 1.0) ";spd=$battleSpeed" else ""
        val tutorial = if (guide.isNotEmpty()) ";guide=$guide" else ""
        return base + speed + tutorial
    }

    companion object {
        const val GUIDE_DONE = "done"

        @JvmStatic
        fun decode(text: String?): MetaVault {
            val v = MetaVault()
            if (text.isNullOrBlank()) return v
            for (part in text.split(';')) {
                val eq = part.indexOf('=')
                if (eq < 0) continue
                val key = part.substring(0, eq)
                val value = part.substring(eq + 1)
                runCatching {
                    when (key) {
                        "cards" -> pairs(value).forEach { (k, n) ->
                            Rarity.entries.firstOrNull { it.name == k }?.let { v.cards[it] = n.coerceAtLeast(0) }
                        }
                        "pick" -> v.pickaxes = value.toInt().coerceAtLeast(0)
                        "spd" -> v.battleSpeed = value.toDouble()
                        "guide" -> v.guide = value
                        "art" -> pairs(value).forEach { (k, n) -> if (n > 0) v.artifacts[k] = n }
                        "offers" -> {
                            // дата сама содержит «-», поэтому поля разделены «:» и читаются с конца
                            val f = value.split(':')
                            if (f.size >= 3) {
                                v.offersDay = f.dropLast(2).joinToString(":")
                                v.offersRerolls = f[f.size - 2].toInt()
                                v.offersBought = f[f.size - 1].toInt()
                            }
                        }
                    }
                }
            }
            return v
        }

        private fun pairs(value: String): List<Pair<String, Int>> = value.split(',').mapNotNull { e ->
            val i = e.lastIndexOf(':')
            if (i <= 0) null else e.substring(0, i) to (e.substring(i + 1).toIntOrNull() ?: return@mapNotNull null)
        }
    }
}

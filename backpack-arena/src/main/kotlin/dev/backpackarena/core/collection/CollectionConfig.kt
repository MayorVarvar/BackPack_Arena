package dev.backpackarena.core.collection

import dev.backpackarena.core.model.Rarity
import dev.backpackarena.core.model.RelicDef
import java.util.EnumMap
import kotlin.math.ceil

/**
 * Параметры collection.yml: карты редкостей и улучшение предметов за карты и монеты, кирки и
 * добыча артефактов, предложения дня в магазине главного меню.
 */
class CollectionConfig(
    /** Доли редкостей у карт из наград (матчи, сундуки, квесты, обучение). */
    val cardWeights: Map<Rarity, Double>,
    val upgrade: UpgradeRules,
    val pickaxes: PickaxeRewards,
    val artifacts: ArtifactRules,
    val offers: OfferRules,
) {
    companion object {
        @JvmStatic
        fun parse(root: Map<String, Any?>, errors: MutableList<String>): CollectionConfig {
            val cards = map(root["cards"])
            val up = map(root["upgrade"])
            val picks = map(root["pickaxes"])
            val art = map(root["artifacts"])
            val off = map(root["daily-offers"])
            return CollectionConfig(
                cardWeights = rarityMap(cards["drop-weights"], DEFAULT_CARD_WEIGHTS, "cards.drop-weights", errors),
                upgrade = UpgradeRules(
                    cards = intList(up["cards"], listOf(5, 10, 20, 40)),
                    coins = intList(up["coins"], listOf(50, 120, 250, 500)),
                    coinMultiplier = rarityMap(up["coin-multiplier"], DEFAULT_COIN_MULT, "upgrade.coin-multiplier", errors),
                ),
                pickaxes = PickaxeRewards(
                    perMatch = int(picks["per-match"], 3),
                    perWin = int(picks["per-win"], 1),
                    fullRun = int(picks["full-run"], 5),
                ),
                artifacts = ArtifactRules(
                    requireDiscovery = (art["require-discovery"] as? Boolean) ?: true,
                    starter = rarities(art["starter-rarities"], setOf(Rarity.COMMON), "artifacts.starter-rarities", errors),
                    starterIds = (art["starter-ids"] as? List<*>)?.mapNotNull { it?.toString()?.trim() }?.toSet()
                        ?: DEFAULT_STARTER_IDS,
                    digCost = int(art["dig-cost"], 10).coerceAtLeast(1),
                    digWeights = rarityMap(art["dig-weights"], DEFAULT_DIG_WEIGHTS, "artifacts.dig-weights", errors),
                    levelCopies = intList(art["level-copies"], listOf(2, 4, 7, 12)),
                    bonusPerLevel = num(art["bonus-per-level"], 0.15),
                ),
                offers = OfferRules(
                    slots = int(off["slots"], 6).coerceIn(1, 9),
                    rerolls = int(off["rerolls"], 3).coerceAtLeast(0),
                    rerollGems = int(off["reroll-gems"], 10).coerceAtLeast(0),
                    pool = offerPool(off["pool"], errors),
                ),
            )
        }

        /** Восемь базовых артефактов — открыты у всех; остальные добываются киркой. */
        private val DEFAULT_STARTER_IDS = setOf("mana_crystal", "blood_amulet", "iron_idol", "swarm_relic",
            "forest_charm", "fire_crystal", "heart_stone", "second_wind")

        private val DEFAULT_CARD_WEIGHTS = mapOf(
            Rarity.COMMON to 50.0, Rarity.RARE to 27.0, Rarity.EPIC to 14.0,
            Rarity.LEGENDARY to 6.0, Rarity.MYTHIC to 2.0, Rarity.UNIQUE to 1.0,
        )
        private val DEFAULT_COIN_MULT = mapOf(
            Rarity.COMMON to 1.0, Rarity.RARE to 1.5, Rarity.EPIC to 2.0,
            Rarity.LEGENDARY to 3.0, Rarity.MYTHIC to 4.0, Rarity.UNIQUE to 3.0,
        )
        private val DEFAULT_DIG_WEIGHTS = mapOf(
            Rarity.COMMON to 45.0, Rarity.RARE to 30.0, Rarity.EPIC to 16.0,
            Rarity.LEGENDARY to 7.0, Rarity.MYTHIC to 2.0, Rarity.UNIQUE to 1.0,
        )

        private val DEFAULT_POOL = listOf(
            OfferDef(OfferType.CARDS, Rarity.COMMON, 8, 15, 10, Currency.COINS, 30.0),
            OfferDef(OfferType.CARDS, Rarity.RARE, 5, 10, 20, Currency.COINS, 25.0),
            OfferDef(OfferType.CARDS, Rarity.EPIC, 3, 6, 40, Currency.COINS, 18.0),
            OfferDef(OfferType.CARDS, Rarity.LEGENDARY, 2, 4, 80, Currency.COINS, 10.0),
            OfferDef(OfferType.CARDS, Rarity.MYTHIC, 1, 2, 150, Currency.COINS, 5.0),
            OfferDef(OfferType.CARDS, Rarity.UNIQUE, 1, 2, 4, Currency.GEMS, 4.0),
            OfferDef(OfferType.PICKAXES, null, 5, 15, 12, Currency.COINS, 20.0),
        )

        private fun offerPool(raw: Any?, errors: MutableList<String>): List<OfferDef> {
            val list = raw as? List<*> ?: return DEFAULT_POOL
            val out = mutableListOf<OfferDef>()
            list.forEachIndexed { i, e ->
                val m = map(e)
                val where = "daily-offers.pool[${i + 1}]"
                val type = enumOf<OfferType>(m["type"]) ?: run { errors.add("$where: type — cards или pickaxes"); return@forEachIndexed }
                val rarity = m["rarity"]?.let { enumOf<Rarity>(it) ?: run { errors.add("$where: неизвестная редкость $it"); null } }
                if (type == OfferType.CARDS && rarity == null) {
                    errors.add("$where: у карт нужна rarity")
                    return@forEachIndexed
                }
                val count = intList(m["count"], listOf(1, 1))
                val min = count.first().coerceAtLeast(1)
                val max = count.last().coerceAtLeast(min)
                val currency = enumOf<Currency>(m["currency"]) ?: Currency.COINS
                out.add(OfferDef(type, rarity, min, max, int(m["price-each"], 10).coerceAtLeast(1), currency, num(m["weight"], 1.0)))
            }
            return out.ifEmpty { DEFAULT_POOL }
        }

        // ------------------------------------------------------------ разбор YAML

        @Suppress("UNCHECKED_CAST")
        private fun map(raw: Any?): Map<String, Any?> = raw as? Map<String, Any?> ?: emptyMap()

        private fun num(raw: Any?, def: Double): Double = (raw as? Number)?.toDouble() ?: def

        private fun int(raw: Any?, def: Int): Int = (raw as? Number)?.toInt() ?: def

        private fun intList(raw: Any?, def: List<Int>): List<Int> = when (raw) {
            is List<*> -> raw.mapNotNull { (it as? Number)?.toInt() }.ifEmpty { def }
            is Number -> listOf(raw.toInt())
            else -> def
        }

        private inline fun <reified E : Enum<E>> enumOf(raw: Any?): E? =
            raw?.toString()?.trim()?.uppercase()?.let { s -> enumValues<E>().firstOrNull { it.name == s } }

        private fun rarityMap(raw: Any?, def: Map<Rarity, Double>, where: String, errors: MutableList<String>): Map<Rarity, Double> {
            val m = raw as? Map<*, *> ?: return EnumMap(def)
            val out = EnumMap<Rarity, Double>(Rarity::class.java)
            m.forEach { (k, v) ->
                val r = enumOf<Rarity>(k)
                if (r == null) errors.add("$where: неизвестная редкость $k") else out[r] = num(v, 0.0)
            }
            return out
        }

        private fun rarities(raw: Any?, def: Set<Rarity>, where: String, errors: MutableList<String>): Set<Rarity> {
            val list = raw as? List<*> ?: return def
            return list.mapNotNull { v -> enumOf<Rarity>(v).also { if (it == null) errors.add("$where: неизвестная редкость $v") } }.toSet()
        }

        /** Значения по умолчанию — те же, что в collection.yml плагина (объявлены последними: нужны поля выше). */
        @JvmField
        val DEFAULT: CollectionConfig = parse(emptyMap(), mutableListOf())
    }
}

/** Улучшение предмета: карты его редкости + монеты (монеты × множитель редкости). */
class UpgradeRules(val cards: List<Int>, val coins: List<Int>, val coinMultiplier: Map<Rarity, Double>) {

    /** Цена перехода с уровня [level] на следующий; null — уровень уже максимальный. */
    fun cost(rarity: Rarity, level: Int, maxLevel: Int): UpgradeCost? {
        if (level < 1 || level >= maxLevel || level - 1 >= cards.size) return null
        val baseCoins = coins.getOrElse(level - 1) { coins.lastOrNull() ?: 0 }
        return UpgradeCost(rarity, cards[level - 1], ceil(baseCoins * (coinMultiplier[rarity] ?: 1.0)).toInt())
    }
}

data class UpgradeCost(val rarity: Rarity, val cards: Int, val coins: Int)

/** Кирки за матч: за участие, за каждую победу в бою и за полный забег. */
class PickaxeRewards(val perMatch: Int, val perWin: Int, val fullRun: Int) {
    fun forMatch(wins: Int, fullRun: Boolean): Int = perMatch + wins * perWin + if (fullRun) this.fullRun else 0
}

/**
 * Артефакты (реликвии матча) добываются киркой. Стартовые ([starterIds] и редкости [starter])
 * открыты сразу; остальные
 * попадают в выбор реликвии в матче только после находки. Повторные находки — копии: на
 * [levelCopies] копиях артефакт получает уровень 2, 3, …; каждый уровень усиливает его на [bonusPerLevel].
 */
class ArtifactRules(
    val requireDiscovery: Boolean,
    val starter: Set<Rarity>,
    val starterIds: Set<String>,
    val digCost: Int,
    val digWeights: Map<Rarity, Double>,
    val levelCopies: List<Int>,
    val bonusPerLevel: Double,
) {
    val maxLevel: Int get() = levelCopies.size + 1

    /** Открыт у всех с самого начала. */
    fun isStarter(relic: RelicDef): Boolean = relic.rarity() in starter || relic.id() in starterIds

    /** Уровень по числу копий (0 — не найден). */
    fun level(copies: Int): Int = if (copies <= 0) 0 else 1 + levelCopies.count { copies >= it }

    /** Сколько всего копий нужно для следующего уровня; null — уровень максимальный. */
    fun nextLevelCopies(copies: Int): Int? = levelCopies.firstOrNull { copies < it }
}

class OfferRules(val slots: Int, val rerolls: Int, val rerollGems: Int, val pool: List<OfferDef>)

enum class OfferType { CARDS, PICKAXES }

enum class Currency(val label: String) { COINS("монет"), GEMS("самоцветов") }

/** Шаблон предложения дня: [min]..[max] штук по [pricePer] за штуку. */
class OfferDef(
    val type: OfferType,
    val rarity: Rarity?,
    val min: Int,
    val max: Int,
    val pricePer: Int,
    val currency: Currency,
    val weight: Double,
)

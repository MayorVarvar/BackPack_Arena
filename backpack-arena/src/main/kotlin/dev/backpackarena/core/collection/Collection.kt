package dev.backpackarena.core.collection

import dev.backpackarena.core.model.Rarity
import dev.backpackarena.core.model.RelicDef
import java.time.Duration
import java.time.LocalDateTime
import java.util.EnumMap
import java.util.Random

/** Раскладка карт из наград по редкостям. */
object CardDrops {

    /** [count] карт: редкость каждой — случайная по долям [weights] (редкости с долей 0 не выпадают). */
    @JvmStatic
    fun split(count: Int, weights: Map<Rarity, Double>, rng: Random): Map<Rarity, Int> {
        val out = EnumMap<Rarity, Int>(Rarity::class.java)
        if (count <= 0) return out
        val pool = weights.filterValues { it > 0 }
        if (pool.isEmpty()) {
            out[Rarity.COMMON] = count
            return out
        }
        repeat(count) { out.merge(weighted(pool, rng), 1, Int::plus) }
        return out
    }

    internal fun <K> weighted(weights: Map<K, Double>, rng: Random): K {
        val total = weights.values.sum()
        var roll = rng.nextDouble() * total
        for ((k, w) in weights) {
            roll -= w
            if (roll < 0) return k
        }
        return weights.keys.last()
    }

    /** «3 обычных, 1 редкая» — для сообщений о наградах. */
    @JvmStatic
    fun describe(split: Map<Rarity, Int>): String =
        split.entries.filter { it.value > 0 }.joinToString(", ") { "${it.value} ${cardWord(it.key, it.value)}" }

    @JvmStatic
    fun cardWord(rarity: Rarity, count: Int): String {
        val stem = rarity.displayName().lowercase().dropLast(2)   // «Обычный» → «обычн», «Редкий» → «редк»
        val soft = stem.last() in "кгхжшщч"                        // редкие, эпических
        val one = count % 10 == 1 && count % 100 != 11
        val few = count % 10 in 2..4 && count % 100 !in 12..14
        return when {
            one -> stem + "ая"
            few -> stem + if (soft) "ие" else "ые"
            else -> stem + if (soft) "их" else "ых"
        }
    }
}

/** Результат добычи киркой. */
class DigResult(val relic: RelicDef, val isNew: Boolean, val copies: Int, val level: Int, val levelUp: Boolean)

/** Добыча артефактов киркой и уровни артефактов. */
object ArtifactDig {

    /** Копий с учётом стартовых: стартовый артефакт открыт сразу, как будто найдена одна копия. */
    @JvmStatic
    fun effectiveCopies(relic: RelicDef, vault: MetaVault, rules: ArtifactRules): Int =
        vault.copies(relic.id()) + if (rules.isStarter(relic)) 1 else 0

    /** Артефакт открыт: найден, стартовый или открытие не требуется. */
    @JvmStatic
    fun discovered(relic: RelicDef, vault: MetaVault, rules: ArtifactRules): Boolean =
        !rules.requireDiscovery || effectiveCopies(relic, vault, rules) > 0

    /** Уровень открытого артефакта (1..maxLevel), 0 — не открыт. */
    @JvmStatic
    fun level(relic: RelicDef, vault: MetaVault, rules: ArtifactRules): Int {
        val copies = effectiveCopies(relic, vault, rules)
        return when {
            copies > 0 -> rules.level(copies)
            !rules.requireDiscovery -> 1
            else -> 0
        }
    }

    /**
     * Тратит [ArtifactRules.digCost] кирок и добывает случайный артефакт: сначала редкость по
     * [ArtifactRules.digWeights] (из тех, что есть среди [relics]), затем артефакт этой редкости.
     * null — не хватает кирок или артефактов нет.
     */
    @JvmStatic
    fun dig(vault: MetaVault, rules: ArtifactRules, relics: Collection<RelicDef>, rng: Random): DigResult? {
        if (relics.isEmpty() || vault.pickaxes < rules.digCost) return null
        val byRarity = relics.groupBy { it.rarity() }
        val weights = rules.digWeights.filter { (r, w) -> w > 0 && r in byRarity }
        val rarity = if (weights.isEmpty()) byRarity.keys.random(kotlin.random.Random(rng.nextLong()))
        else CardDrops.weighted(weights, rng)
        val candidates = byRarity.getValue(rarity)
        val relic = candidates[rng.nextInt(candidates.size)]
        val before = level(relic, vault, rules)
        vault.spendPickaxes(rules.digCost)
        val isNew = vault.addArtifact(relic.id()) && !rules.isStarter(relic)
        val after = level(relic, vault, rules)
        return DigResult(relic, isNew, effectiveCopies(relic, vault, rules), after, before in 1 until after)
    }
}

/** Предложение дня: [count] штук за [price]. */
class DailyOffer(val index: Int, val def: OfferDef, val count: Int) {
    val type: OfferType get() = def.type
    val rarity: Rarity? get() = def.rarity
    val currency: Currency get() = def.currency
    val price: Int get() = count * def.pricePer
}

/** Предложения дня магазина: свой набор у каждого игрока, обновляется в полночь и рероллом. */
object DailyOffers {

    @JvmStatic
    fun generate(rules: OfferRules, day: String, salt: Long, rerolls: Int): List<DailyOffer> {
        if (rules.pool.isEmpty()) return emptyList()
        val rng = Random(((day.hashCode().toLong() * 1_000_003L) xor salt) * 31 + rerolls)
        val left = rules.pool.associateWith { it.weight.coerceAtLeast(0.0) }.toMutableMap()
        return List(rules.slots) { i ->
            if (left.values.none { it > 0 }) left.putAll(rules.pool.associateWith { it.weight.coerceAtLeast(0.0) })
            val def = CardDrops.weighted(left.filterValues { it > 0 }, rng)
            left.remove(def)          // одна позиция пула — один раз, пока пул не кончится
            DailyOffer(i, def, def.min + rng.nextInt(def.max - def.min + 1))
        }
    }

    /** Время до обновления предложений — до полуночи. */
    @JvmStatic
    fun untilReset(now: LocalDateTime): Duration =
        Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay())

    /** «3ч 35м» / «12м». */
    @JvmStatic
    fun format(d: Duration): String {
        val h = d.toHours()
        val m = d.toMinutesPart()
        return if (h > 0) "${h}ч ${m}м" else "${m.coerceAtLeast(1)}м"
    }
}

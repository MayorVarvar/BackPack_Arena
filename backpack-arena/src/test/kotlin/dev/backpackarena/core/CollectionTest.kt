package dev.backpackarena.core

import dev.backpackarena.core.collection.ArtifactDig
import dev.backpackarena.core.collection.CardDrops
import dev.backpackarena.core.collection.CollectionConfig
import dev.backpackarena.core.collection.CollectionQuery
import dev.backpackarena.core.collection.DailyOffers
import dev.backpackarena.core.collection.MetaVault
import dev.backpackarena.core.collection.OfferType
import dev.backpackarena.core.collection.SortMode
import dev.backpackarena.core.combat.StaminaInfo
import dev.backpackarena.core.economy.Shop
import dev.backpackarena.core.grid.ItemInstance
import dev.backpackarena.core.model.EffectDef
import dev.backpackarena.core.model.ItemCategory
import dev.backpackarena.core.model.Rarity
import dev.backpackarena.core.run.RunState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.util.Random

/** Карты редкостей, кирки и артефакты, предложения дня, поиск, выкуп, поворот, выносливость. */
class CollectionTest {

    private val content = TestContent.get()
    private val cfg: CollectionConfig = content.collection()

    // ------------------------------------------------------------ карты редкостей

    @Test
    fun cardsSplitByWeights() {
        val split = CardDrops.split(1000, cfg.cardWeights, Random(5))
        assertEquals(1000, split.values.sum())
        val common = split[Rarity.COMMON] ?: 0
        val unique = split[Rarity.UNIQUE] ?: 0
        assertTrue(common > 400, "обычных больше всего: $split")
        assertTrue(unique < 40, "уникальных мало: $split")
        assertEquals(split, CardDrops.split(1000, cfg.cardWeights, Random(5)), "тот же сид — тот же расклад")
        assertTrue(CardDrops.split(0, cfg.cardWeights, Random(1)).values.sum() == 0)
    }

    @Test
    fun russianCardWords() {
        assertEquals("редкая", CardDrops.cardWord(Rarity.RARE, 1))
        assertEquals("редкие", CardDrops.cardWord(Rarity.RARE, 3))
        assertEquals("эпических", CardDrops.cardWord(Rarity.EPIC, 5))
        assertEquals("обычные", CardDrops.cardWord(Rarity.COMMON, 2))
        assertEquals("обычных", CardDrops.cardWord(Rarity.COMMON, 11))
        assertEquals("мифическая", CardDrops.cardWord(Rarity.MYTHIC, 21))
    }

    @Test
    fun upgradeCostUsesRarityCardsAndCoins() {
        val max = content.progression().upgrades().maxLevel()
        val common = cfg.upgrade.cost(Rarity.COMMON, 1, max)!!
        val legendary = cfg.upgrade.cost(Rarity.LEGENDARY, 1, max)!!
        assertEquals(Rarity.LEGENDARY, legendary.rarity)
        assertEquals(common.cards, legendary.cards, "карт одинаково — но своей редкости")
        assertTrue(legendary.coins > common.coins, "редкий предмет дороже в монетах")
        assertTrue(cfg.upgrade.cost(Rarity.COMMON, 2, max)!!.cards > common.cards, "уровень выше — дороже")
        assertNull(cfg.upgrade.cost(Rarity.COMMON, max, max), "на максимуме улучшать нечего")
    }

    // ------------------------------------------------------------ хранилище

    @Test
    fun vaultRoundTrip() {
        val v = MetaVault()
        v.addCards(Rarity.RARE, 3)
        v.addCards(Rarity.UNIQUE, 1)
        v.addPickaxes(17)
        v.addArtifact("hourglass")
        v.addArtifact("hourglass")
        v.addArtifact("ember")
        v.rollOffersDay("2026-11-15")
        v.rerollOffers()
        v.markOfferBought(2)

        val back = MetaVault.decode(v.encode())
        assertEquals(3, back.cards(Rarity.RARE))
        assertEquals(1, back.cards(Rarity.UNIQUE))
        assertEquals(4, back.totalCards())
        assertEquals(17, back.pickaxes)
        assertEquals(2, back.copies("hourglass"))
        assertEquals(1, back.copies("ember"))
        assertEquals("2026-11-15", back.offersDay)
        assertEquals(1, back.offersRerolls)
        assertTrue(back.offerBought(2))
        assertFalse(back.offerBought(1))
        assertEquals(v.encode(), back.encode())

        assertEquals(0, MetaVault.decode(null).totalCards())
        assertEquals(0, MetaVault.decode("мусор;pick=abc;cards=XXX:1").pickaxes, "битая строка не роняет загрузку")

        assertFalse(back.spendCards(Rarity.RARE, 4))
        assertTrue(back.spendCards(Rarity.RARE, 3))
        assertEquals(0, back.cards(Rarity.RARE))
        assertFalse(back.spendPickaxes(18))

        back.rollOffersDay("2026-11-16")
        assertEquals(0, back.offersRerolls, "новый день — рероллы заново")
        assertFalse(back.offerBought(2))
    }

    // ------------------------------------------------------------ кирки и артефакты

    @Test
    fun pickaxesForMatch() {
        val p = cfg.pickaxes
        assertEquals(p.perMatch, p.forMatch(0, false))
        assertEquals(p.perMatch + 3 * p.perWin + p.fullRun, p.forMatch(3, true))
    }

    @Test
    fun artifactLevelsFromCopies() {
        val rules = cfg.artifacts
        assertEquals(0, rules.level(0))
        assertEquals(1, rules.level(1))
        assertEquals(2, rules.level(2))
        assertEquals(rules.maxLevel, rules.level(1000))
        assertEquals(2, rules.nextLevelCopies(1))
        assertNull(rules.nextLevelCopies(1000))
    }

    @Test
    fun starterArtifactsOpenOthersDugWithPickaxe() {
        val rules = cfg.artifacts
        val relics = content.relics().values
        val vault = MetaVault()
        val starter = relics.first { rules.isStarter(it) }
        val hidden = relics.first { !rules.isStarter(it) }
        val starters = relics.count { rules.isStarter(it) }
        assertTrue(starters in 4 until relics.size, "часть артефактов открыта сразу, часть — киркой: $starters")
        assertEquals(1, ArtifactDig.level(starter, vault, rules), "стартовые открыты сразу")
        assertEquals(0, ArtifactDig.level(hidden, vault, rules), "остальные — после добычи")

        assertNull(ArtifactDig.dig(vault, rules, relics, Random(1)), "без кирок не копается")
        vault.addPickaxes(rules.digCost * 2 + 5)
        val first = ArtifactDig.dig(vault, rules, relics, Random(1))
        val second = ArtifactDig.dig(vault, rules, relics, Random(2))
        assertNotNull(first)
        assertNotNull(second)
        assertNull(ArtifactDig.dig(vault, rules, relics, Random(3)), "кирки кончились")
        assertEquals(5, vault.pickaxes)
        assertEquals(2, vault.artifactIds().sumOf { vault.copies(it) })
        assertTrue(ArtifactDig.level(first!!.relic, vault, rules) >= 1)

        val fresh = relics.first { !rules.isStarter(it) && vault.copies(it.id()) == 0 }
        assertFalse(ArtifactDig.discovered(fresh, vault, rules))
        vault.addArtifact(fresh.id())
        assertEquals(1, ArtifactDig.level(fresh, vault, rules))
        assertTrue(ArtifactDig.discovered(fresh, vault, rules))
        vault.addArtifact(fresh.id())
        assertEquals(2, ArtifactDig.level(fresh, vault, rules), "вторая копия — уровень 2")
        assertEquals(2, ArtifactDig.level(starter, vault.also { it.addArtifact(starter.id()) }, rules),
            "у стартового первая находка — уже вторая копия")
    }

    @Test
    fun relicLevelScalesBonuses() {
        val relic = content.relics().values.first { r -> r.modifiers().values.any { it > 0 } }
        val key = relic.modifiers().entries.first { it.value > 0 }.key
        val base = relic.modifiers().getValue(key)
        val l3 = relic.atLevel(3, cfg.artifacts.bonusPerLevel)
        assertEquals(base * (1 + 2 * cfg.artifacts.bonusPerLevel), l3.modifiers().getValue(key), 1e-9)
        assertEquals(base, relic.atLevel(1, cfg.artifacts.bonusPerLevel).modifiers().getValue(key), 1e-9)
    }

    // ------------------------------------------------------------ предложения дня

    @Test
    fun dailyOffersStablePerDayAndReroll() {
        val rules = cfg.offers
        val a = DailyOffers.generate(rules, "2026-11-15", 42, 0)
        assertEquals(rules.slots, a.size)
        val same = DailyOffers.generate(rules, "2026-11-15", 42, 0)
        assertEquals(a.map { it.def to it.count }, same.map { it.def to it.count }, "один день — один набор")
        val reroll = DailyOffers.generate(rules, "2026-11-15", 42, 1)
        val other = DailyOffers.generate(rules, "2026-11-16", 42, 0)
        assertNotEquals(a.map { it.def to it.count }, reroll.map { it.def to it.count }, "реролл меняет набор")
        assertNotEquals(a.map { it.def to it.count }, other.map { it.def to it.count }, "новый день — новый набор")
        assertTrue(a.any { it.type == OfferType.CARDS })
        for (o in a + reroll + other) {
            assertTrue(o.count in o.def.min..o.def.max)
            assertTrue(o.price > 0)
        }
        assertEquals(a.size, a.map { it.def }.toSet().size, "позиции в наборе не повторяются")
    }

    @Test
    fun resetTimer() {
        val left = DailyOffers.untilReset(LocalDateTime.of(2026, 11, 15, 20, 25))
        assertEquals("3ч 35м", DailyOffers.format(left))
        assertEquals("1м", DailyOffers.format(DailyOffers.untilReset(LocalDateTime.of(2026, 11, 15, 23, 59, 30))))
    }

    // ------------------------------------------------------------ поиск и фильтры

    @Test
    fun searchIgnoresCaseAndYo() {
        assertTrue(CollectionQuery.matches("Железный меч", "меч"))
        assertTrue(CollectionQuery.matches("Железный меч", "ЖЕЛЕЗ"))
        assertTrue(CollectionQuery.matches("Ёжик", "еж"))
        assertTrue(CollectionQuery.matches("Железный меч", "меч жел"), "слова в любом порядке")
        assertFalse(CollectionQuery.matches("Железный меч", "лук"))
        assertTrue(CollectionQuery.matches("Что угодно", ""))
    }

    @Test
    fun itemQueryFiltersAndSorts() {
        val all = content.allItems()
        val q = CollectionQuery()
        q.rarity = Rarity.EPIC
        val epic = q.items(all, { 1 }, { false })
        assertTrue(epic.isNotEmpty())
        assertTrue(epic.all { it.rarity() == Rarity.EPIC })

        q.reset()
        q.category = ItemCategory.BAG
        assertTrue(q.items(all, { 1 }, { false }).all { it.isBag })

        q.reset()
        q.sort = SortMode.LEVEL
        val levels = mapOf(all.first().id() to 5)
        val byLevel = q.items(all, { levels[it.id()] ?: 1 }, { false })
        assertEquals(all.first().id(), byLevel.first().id(), "самый прокачанный сверху")

        q.reset()
        q.sort = SortMode.RARITY
        val byRarity = q.items(all, { 1 }, { false })
        assertEquals(Rarity.entries.last { r -> all.any { it.rarity() == r } }, byRarity.first().rarity(), "чем реже — тем выше")

        q.reset()
        q.upgradableOnly = true
        val one = all.first { !it.isBag }
        assertEquals(listOf(one.id()), q.items(all, { 1 }, { it.id() == one.id() }).map { it.id() })

        q.reset()
        q.search = all.first().name()
        assertTrue(q.items(all, { 1 }, { false }).any { it.id() == all.first().id() })
        assertTrue(q.filtered)
        q.reset()
        assertFalse(q.filtered)
    }

    // ------------------------------------------------------------ матч: выкуп, поворот, сумки

    @Test
    fun soldItemCanBeBoughtBack() {
        val run = RunState("t", content.hero("bastion"), content, Random(7))
        val shop = run.shop()
        val slot = shop.offers().indexOfFirst { it != null }
        assertEquals(Shop.Result.OK, shop.buy(slot))
        val item = run.storage()[0]
        val afterBuy = run.gold()
        assertEquals(Shop.Result.EMPTY_SLOT, shop.buyBack(), "пока ничего не продано")
        assertEquals(Shop.Result.OK, shop.sell(item))
        assertTrue(run.storage().isEmpty())
        assertFalse(shop.buyback().isEmpty())
        assertEquals(Shop.Result.OK, shop.buyBack())
        assertEquals(afterBuy, run.gold(), "выкуп — по цене продажи")
        assertTrue(run.storage().contains(item), "тот же предмет вернулся в хранилище")
        assertEquals(Shop.Result.EMPTY_SLOT, shop.buyBack())

        shop.sell(item)
        shop.startRound()
        assertTrue(shop.buyback().isEmpty(), "новый раунд — выкуп сгорает")
    }

    @Test
    fun everyItemTurnsFullCircle() {
        for (def in content.allItems()) {
            assertTrue(def.rotatable(), "${def.id()} поворачивается")
            val inst = ItemInstance(1, def)
            val cells = inst.shape().cells()
            repeat(4) { assertTrue(inst.rotate()) }
            assertEquals(0, inst.rotation())
            assertEquals(cells, inst.shape().cells(), "${def.id()}: 4 поворота — полный круг")
            inst.rotate()
            inst.rotateBack()
            assertEquals(0, inst.rotation())
        }
    }

    @Test
    fun smallBags() {
        val tiny = content.item("tiny_pouch")
        val belt = content.item("twin_pouch")
        assertNotNull(tiny)
        assertNotNull(belt)
        assertTrue(tiny.isBag && belt.isBag)
        assertEquals(1, tiny.shape().cells().size)
        assertEquals(2, belt.shape().cells().size)
        assertTrue(tiny.price() < belt.price())
    }

    // ------------------------------------------------------------ выносливость

    @Test
    fun weaponStaminaRebalanced() {
        val weapons = content.allItems().filter { it.weapon() != null && !it.weapon().pet() && it.weapon().stamina() > 0 }
        assertTrue(weapons.size >= 40)
        for (w in weapons) {
            val perSecond = StaminaInfo.perSecond(w)
            assertTrue(perSecond in 0.3..0.6, "${w.id()}: ${"%.2f".format(perSecond)}/с вне 0.3–0.6")
        }
        val melee = weapons.filter { !it.weapon().ranged() }.map(StaminaInfo::perSecond).average()
        val ranged = weapons.filter { it.weapon().ranged() }.map(StaminaInfo::perSecond).average()
        assertTrue(melee > ranged, "ближний бой тратит больше: $melee vs $ranged")
    }

    @Test
    fun foodRestoresStamina() {
        val food = content.allItems().filter { d -> d.effects().any { it.action() == EffectDef.Action.STAMINA } }
        assertTrue(food.map { it.id() }.containsAll(listOf("bread", "honey_bottle", "cooked_rabbit")), "$food")
    }

    @Test
    fun staminaBudgetOfStarterBuild() {
        val run = RunState("t", content.hero("bastion"), content, Random(3))
        val b = StaminaInfo.of(run)
        assertEquals(content.hero("bastion").maxStamina(), b.max, 1e-9)
        assertTrue(StaminaInfo.line(b).startsWith("Выносливость"))
        val tight = StaminaInfo.Budget(10.0, 1.0, 2.0, 2)
        assertEquals(10.0, tight.emptyAfter!!, 1e-9)
        assertNull(StaminaInfo.Budget(10.0, 2.0, 1.0, 2).emptyAfter)
    }
}

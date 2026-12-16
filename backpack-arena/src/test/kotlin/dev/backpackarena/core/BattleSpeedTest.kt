package dev.backpackarena.core

import dev.backpackarena.core.collection.MetaVault
import dev.backpackarena.core.combat.BattleSpeed
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BattleSpeedTest {

    private val steps = BattleSpeed.DEFAULT_STEPS

    @Test
    fun `ступени по умолчанию идут от x1 до x3`() {
        assertEquals(listOf(1.0, 1.5, 1.7, 2.0, 2.5, 2.7, 3.0), steps)
    }

    @Test
    fun `ступени из конфига - числа и строки, без мусора, по возрастанию`() {
        assertEquals(listOf(1.0, 1.5, 2.0), BattleSpeed.steps(listOf(2.0, "1.5", 1, "abc", -3, 1.0, 99)))
        assertEquals(steps, BattleSpeed.steps(null))
        assertEquals(steps, BattleSpeed.steps(listOf("мусор")))
    }

    @Test
    fun `следующая ступень по кругу`() {
        assertEquals(1.5, BattleSpeed.next(1.0, steps))
        assertEquals(1.7, BattleSpeed.next(1.5, steps))
        assertEquals(3.0, BattleSpeed.next(2.7, steps))
        assertEquals(1.0, BattleSpeed.next(3.0, steps), "после x3 — снова x1")
        assertEquals(2.5, BattleSpeed.next(2.1, steps), "неровное значение — от ближайшей ступени")
    }

    @Test
    fun `ближайшая ступень`() {
        assertEquals(2.7, BattleSpeed.nearest(2.65, steps))
        assertEquals(3.0, BattleSpeed.nearest(5.0, steps))
        assertEquals(1.0, BattleSpeed.nearest(0.5, steps))
    }

    @Test
    fun `в дуэли общий бой идёт на меньшей скорости`() {
        assertEquals(1.5, BattleSpeed.shared(listOf(3.0, 1.5)))
        assertEquals(1.0, BattleSpeed.shared(emptyList()))
    }

    @Test
    fun `подпись скорости`() {
        assertEquals("×1", BattleSpeed.label(1.0))
        assertEquals("×1.5", BattleSpeed.label(1.5))
        assertEquals("×2.7", BattleSpeed.label(2.7))
        assertEquals("×3", BattleSpeed.label(3.0))
    }

    @Test
    fun `скорость и шаг обучения сохраняются в профиле`() {
        val vault = MetaVault()
        assertEquals(1.0, vault.battleSpeed)
        assertEquals("", vault.guide)
        vault.battleSpeed = 2.5
        vault.guide = "UPGRADE"
        val back = MetaVault.decode(vault.encode())
        assertEquals(2.5, back.battleSpeed)
        assertEquals("UPGRADE", back.guide)

        vault.battleSpeed = 100.0
        vault.guide = "a;b=c"
        assertEquals(5.0, vault.battleSpeed, "скорость ограничена")
        assertEquals("abc", vault.guide, "разделители записи не попадают в шаг")
        assertEquals("abc", MetaVault.decode(vault.encode()).guide)
        assertEquals(1.0, MetaVault.decode("spd=NaN").battleSpeed)
        assertEquals(1.0, MetaVault.decode("").battleSpeed, "старые профили — x1")
    }
}

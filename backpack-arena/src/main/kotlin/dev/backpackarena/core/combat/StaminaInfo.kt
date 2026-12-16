package dev.backpackarena.core.combat

import dev.backpackarena.core.model.ItemDef
import dev.backpackarena.core.run.RunState
import java.util.Locale

/**
 * Баланс выносливости сборки, как в бою: запас и восстановление героя (с реликвиями и уровнем),
 * расход — сумма «выносливость удара / перезарядка» всего оружия, кроме питомцев. Ускорения и
 * замедления в бою не учитываются — это оценка «на старте боя».
 */
object StaminaInfo {

    class Budget(val max: Double, val regen: Double, val use: Double, val weapons: Int) {
        val balance: Double get() = regen - use

        /** Секунд до пустого запаса при непрерывных атаках; null — запас не кончается. */
        val emptyAfter: Double?
            get() = if (use <= regen + 1e-9) null else max / (use - regen)
    }

    @JvmStatic
    fun of(spec: FighterSpec): Budget {
        val max = spec.hero().maxStamina() + spec.relicMod("max-stamina")
        val regen = spec.hero().staminaRegen() + spec.relicMod("stamina-regen")
        val weapons = spec.items().filter { usesStamina(it) }
        val use = weapons.sumOf { it.weapon().stamina() / it.weapon().cooldown().coerceAtLeast(0.1) }
        return Budget(max, regen, use, weapons.size)
    }

    @JvmStatic
    fun of(run: RunState): Budget = of(FighterSpec.of(run))

    @JvmStatic
    fun max(run: RunState): Double = of(run).max

    /** Строка для «Обзора игры» и рюкзака. */
    @JvmStatic
    fun line(run: RunState): String = line(of(run))

    @JvmStatic
    fun line(b: Budget): String {
        val head = "Выносливость: +${f(b.regen)}/с, расход ${f(b.use)}/с"
        return when {
            b.weapons == 0 -> "$head · оружия нет"
            b.emptyAfter == null -> "$head ✔ хватает"
            else -> "$head ✖ кончится через ${f(b.emptyAfter!!)} с"
        }
    }

    /** Расход выносливости одним предметом в секунду (0 — не тратит). */
    @JvmStatic
    fun perSecond(def: ItemDef): Double =
        if (usesStamina(def)) def.weapon().stamina() / def.weapon().cooldown().coerceAtLeast(0.1) else 0.0

    private fun usesStamina(def: ItemDef): Boolean {
        val w = def.weapon() ?: return false
        return !w.pet() && w.stamina() > 0
    }

    private fun f(v: Double) = String.format(Locale.ROOT, "%.2f", v)
}

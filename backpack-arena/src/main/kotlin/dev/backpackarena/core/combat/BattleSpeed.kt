package dev.backpackarena.core.combat

import java.util.Locale

/**
 * Скорость показа боя: множитель к базовой скорости повтора (config.yml: replay-speed). Ступени —
 * config.yml: battle-speeds (по умолчанию ×1 … ×3). Бой рассчитан заранее, скорость меняет только показ.
 * В дуэли бой общий — идёт на меньшей из выбранных скоростей, чтобы никого не торопить.
 */
object BattleSpeed {

    @JvmField
    val DEFAULT_STEPS: List<Double> = listOf(1.0, 1.5, 1.7, 2.0, 2.5, 2.7, 3.0)

    /** Ступени из конфига: положительные, по возрастанию, без повторов; пусто — по умолчанию. */
    @JvmStatic
    fun steps(raw: List<*>?): List<Double> {
        val list = raw.orEmpty().mapNotNull { (it as? Number)?.toDouble() ?: it?.toString()?.toDoubleOrNull() }
            .filter { it.isFinite() && it in 0.25..10.0 }
            .distinct().sorted()
        return list.ifEmpty { DEFAULT_STEPS }
    }

    /** Ближайшая ступень к [value]. */
    @JvmStatic
    fun nearest(value: Double, steps: List<Double>): Double = steps.minBy { kotlin.math.abs(it - value) }

    /** Следующая ступень по кругу: ×3 → ×1. */
    @JvmStatic
    fun next(current: Double, steps: List<Double>): Double {
        val i = steps.indexOf(nearest(current, steps))
        return steps[(i + 1) % steps.size]
    }

    /** Скорость общего боя: меньшая из выбранных игроками. */
    @JvmStatic
    fun shared(chosen: Collection<Double>): Double = chosen.minOrNull() ?: 1.0

    /** «×1», «×1.5», «×2.7». */
    @JvmStatic
    fun label(value: Double): String {
        val text = if (value == Math.floor(value)) value.toInt().toString() else String.format(Locale.ROOT, "%.1f", value)
        return "×$text"
    }
}

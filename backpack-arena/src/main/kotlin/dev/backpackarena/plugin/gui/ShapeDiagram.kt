package dev.backpackarena.plugin.gui

import dev.backpackarena.core.model.Cell
import dev.backpackarena.core.model.Shape

/**
 * Схема формы предмета для подсказок: как он встанет в рюкзак.
 * ▣ — клетка, на которую нажимают (левый верх формы), ■ — клетки предмета, ★ — звёзды, · — пусто.
 */
object ShapeDiagram {

    @JvmStatic
    fun lines(shape: Shape): List<String> {
        val all = shape.cells() + shape.stars()
        val minX = minOf(0, all.minOf { it.x() })
        val minY = minOf(0, all.minOf { it.y() })
        val maxX = all.maxOf { it.x() }
        val maxY = all.maxOf { it.y() }
        return (minY..maxY).map { y ->
            (minX..maxX).joinToString("") { x ->
                val c = Cell(x, y)
                when {
                    x == 0 && y == 0 -> if (c in shape.cells()) "▣" else "□"
                    c in shape.cells() -> "■"
                    c in shape.stars() -> "★"
                    else -> "·"
                }
            }
        }
    }

    /** Схема с заголовком и пояснением — в подсказку клетки рюкзака или предмета в руке. */
    @JvmStatic
    fun lore(name: String, shape: Shape): List<String> = buildList {
        add("Форма «$name» (${shape.describe()}):")
        lines(shape).forEach { add("  $it") }
        add(if (Cell(0, 0) in shape.cells()) "▣ — клетка, по которой нажимаете" else "□ — клетка, по которой нажимаете (угол формы)")
    }
}

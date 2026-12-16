package dev.backpackarena.plugin.gui

import dev.backpackarena.plugin.BackpackArenaPlugin
import org.bukkit.entity.Player

/**
 * Улучшения теперь живут в «Коллекции → Предметы»: там поиск, фильтры и Shift+ЛКМ по предмету.
 * Этот вход (команда /arena upgrade) открывает коллекцию с сортировкой по уровню.
 */
object UpgradeMenu {
    @JvmStatic
    fun open(plugin: BackpackArenaPlugin, viewer: Player) = CollectionsMenu.openUpgrades(plugin, viewer)
}

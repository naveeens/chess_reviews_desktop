package wrklabs.chess.ui.desktop

import wrklabs.chess.ui.GameItem

/**
 * The game after [current] in [order] (the Games list's keys, as filtered and sorted when the game was opened), skipping
 * any no longer listed. The order is kept from the opening, so a game that leaves the view once reviewed (an "unreviewed"
 * filter, an accuracy sort) doesn't lose its place. Null at the end of the list.
 */
internal fun nextInOrder(order: List<String>, current: String?, items: List<GameItem>): GameItem? {
    val at = order.indexOf(current ?: return null)
    if (at < 0) return null
    val byKey = items.associateBy { it.game.key }
    return order.drop(at + 1).firstNotNullOfOrNull { byKey[it] }
}

/** "vs Name · Loss · Blitz", and whether it is reviewed yet. */
internal fun nextLabel(item: GameItem): String = listOfNotNull(
    "vs ${item.opponent}",
    item.outcome.replaceFirstChar { it.uppercase() },
    item.game.timeClass.takeIf { it.isNotEmpty() }?.replaceFirstChar { it.uppercase() },
).joinToString(" · ")

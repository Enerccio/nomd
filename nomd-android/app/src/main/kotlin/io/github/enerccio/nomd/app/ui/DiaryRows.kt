package io.github.enerccio.nomd.app.ui

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.enerccio.nomd.client.EntryUnit
import io.github.enerccio.nomd.protocol.DiaryEntry

/** A row of a meal's list: an entry on its own, a group of foods, an entry under its group, or Add food at the end. */
sealed interface MealRow {
    val id: String

    /** The entries that move when it is dragged. */
    val entries: List<DiaryEntry>

    data class Single(val entry: DiaryEntry) : MealRow {
        override val id get() = entry.id
        override val entries get() = listOf(entry)
    }

    data class Bundle(val key: String, val name: String?, override val entries: List<DiaryEntry>) : MealRow {
        override val id get() = "bundle-$key"
    }

    data class Member(val entry: DiaryEntry) : MealRow {
        override val id get() = entry.id
        override val entries get() = listOf(entry)
    }

    data object Add : MealRow {
        override val id = "add"
        override val entries = emptyList<DiaryEntry>()
    }

    companion object {
        fun rows(units: List<EntryUnit>): List<MealRow> = units.flatMap { unit ->
            when (unit) {
                is EntryUnit.Single -> listOf(Single(unit.entry))
                is EntryUnit.Bundle -> listOf(Bundle(unit.key, unit.name, unit.entries)) + unit.entries.map { Member(it) }
            }
        }

        /**
         * The group of foods something dropped at a row's place goes into, and its place among the group's foods: a place just before one
         * of its foods (after its row or between them); null elsewhere.
         */
        fun into(rows: List<MealRow>, offset: Int): Pair<String, Int>? {
            if (rows.getOrNull(offset) !is Member) return null
            var index = 0
            for (row in rows.subList(0, offset).asReversed()) {
                when (row) {
                    is Member -> index++
                    is Bundle -> return row.key to index
                    else -> return null
                }
            }
            return null
        }

        /** The unit before which something dropped at a row's place goes: between a group's entries is after the group. */
        fun unitOffset(rows: List<MealRow>, offset: Int): Int = rows.take(offset).count { it is Single || it is Bundle }
    }
}

/** A row of a meal in the diary's list; [HEADER] is the meal's name. */
data class RowKey(val group: String, val row: String) {
    companion object {
        const val HEADER = "header"
    }
}

/** A food (or a group of foods) being dragged: held, it lifts and goes before or after the row it is let go over. */
class EntryDrag {
    /** Where a dragged food would go: before or after a row. */
    data class Place(val row: RowKey, val before: Boolean, val line: Float)

    /** Where the meals' rows are, in the coordinates of the list's box (those shown). */
    val frames = mutableMapOf<RowKey, Rect>()
    var dragged by mutableStateOf<MealRow?>(null)
        private set
    var from: String? = null
        private set
    var at by mutableStateOf(Offset.Zero)
        private set
    var place by mutableStateOf<Place?>(null)
        private set

    /** Lifts the row at a point. False: there is none that moves. */
    fun start(point: Offset, rows: (String) -> List<MealRow>): Boolean {
        val key = frames.entries.firstOrNull { it.value.contains(point) }?.key ?: return false
        val row = rows(key.group).firstOrNull { it.id == key.row }?.takeIf { it !is MealRow.Add } ?: return false
        dragged = row
        from = key.group
        at = point
        place = null
        return true
    }

    fun move(by: Offset) {
        at += by
        aim()
    }

    /** Finds the place under the finger again (it moved, or the list under it did). */
    fun aim() {
        val (key, frame) = frames.entries.minByOrNull { (_, frame) ->
            if (at.y < frame.top) frame.top - at.y else if (at.y > frame.bottom) at.y - frame.bottom else 0f
        } ?: return
        // on a meal's name: at the meal's end; on Add food: before it
        val before = key.row == MealRow.Add.id || key.row != RowKey.HEADER && at.y < frame.center.y
        place = Place(key, before, if (before) frame.top else frame.bottom)
    }

    /** Lets go: what was dragged and where, null when nowhere. */
    fun end(): Pair<MealRow, Place>? {
        val result = dragged?.let { row -> place?.let { row to it } }
        cancel()
        return result
    }

    fun cancel() {
        dragged = null
        from = null
        place = null
    }
}

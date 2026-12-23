package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.DiaryEntry

/**
 * A meal's entries as the diary shows them: each entry on its own, or the user's group of foods (eaten as one dish, "salad") with its
 * entries under it, at the place of its first one. A group of one entry is none.
 */
sealed interface EntryUnit {
    val id: String

    /** The entries it stands for, in their order. */
    val entries: List<DiaryEntry>

    data class Single(val entry: DiaryEntry) : EntryUnit {
        override val id get() = entry.id
        override val entries get() = listOf(entry)
    }

    data class Bundle(val key: String, val name: String?, override val entries: List<DiaryEntry>) : EntryUnit {
        override val id get() = "bundle-$key"
    }

    companion object {
        /** The units of a meal's entries (in their order). */
        fun units(entries: List<DiaryEntry>): List<EntryUnit> {
            val bundles = entries.filter { it.bundle != null }.groupBy { it.bundle!! }.filterValues { it.size >= 2 }
            val seen = mutableSetOf<String>()
            return entries.mapNotNull { entry ->
                val members = entry.bundle?.let { bundles[it] }
                when {
                    members == null -> Single(entry)
                    seen.add(entry.bundle!!) -> Bundle(entry.bundle!!, members.first().bundleName, members)
                    else -> null
                }
            }
        }

        /**
         * The entries' ids with the moving ones put into the group [bundle] as one block before its entry at [index] (its end when it is
         * past the last); the rest keep their order.
         */
        fun joined(units: List<EntryUnit>, moving: List<String>, bundle: String, index: Int): List<String> = units.flatMap { unit ->
            val ids = unit.entries.map { it.id }.filterNot { it in moving }.toMutableList()
            if (unit is Bundle && unit.key == bundle) ids.addAll(index.coerceIn(0, ids.size), moving)
            ids
        }

        /**
         * The entries' ids with the moving ones put as one block before the unit at [offset] (the end when it is past the last); the rest
         * keep their order.
         */
        fun placed(units: List<EntryUnit>, moving: List<String>, offset: Int): List<String> {
            val blocks = units.map { unit -> unit.entries.map { it.id }.filterNot { it in moving } }.toMutableList()
            blocks.add(offset.coerceIn(0, blocks.size), moving)
            return blocks.flatten()
        }
    }
}

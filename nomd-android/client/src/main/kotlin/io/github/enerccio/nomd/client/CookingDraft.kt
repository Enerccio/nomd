package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.CookingInput
import io.github.enerccio.nomd.protocol.CookingLeftoverInput
import io.github.enerccio.nomd.protocol.CookingPlan
import io.github.enerccio.nomd.protocol.CookingTakeInput
import io.github.enerccio.nomd.protocol.StandInInput
import io.github.enerccio.nomd.protocol.StockItem
import io.github.enerccio.nomd.protocol.StockUnit
import kotlin.math.max
import kotlin.math.min

/**
 * What cooking a recipe takes, as the user corrects it before confirming: an amount for every lot of an ingredient, the plan's to begin with,
 * and other foods at home picked for what is missing. A change gives a new draft.
 */
data class CookingDraft private constructor(val plan: CookingPlan, val rows: List<Row>, private val picks: List<Pick>) {
    constructor(plan: CookingPlan) : this(plan, filled(plan, emptyList()), emptyList())

    /**
     * So much of a lot, or of a stored recipe, in the ingredient's unit (a lot of an unknown size: in the lot's).
     * @property line The ingredient: the index of the plan's line.
     * @property lot null: a stored recipe.
     * @property one What one of the lot's unit is in the ingredient's; null when it is not known.
     * @property most All there is, null when that is not known.
     * @property picked The user picked this food for the ingredient.
     */
    data class Row(val id: String, val line: Int, val lot: StockItem?, val storage: String?, val one: Double?, val most: Double?, val picked: Boolean, val value: Double?) {
        /** What is taken: at most what there is. */
        val taken: Double get() = max(0.0, min(value ?: 0.0, most ?: Double.MAX_VALUE))

        /** All there is of it is taken (the fields show a rounded number). */
        val all: Boolean get() = most != null && taken > 0 && taken >= most - 0.05

        /** The same in the lot's unit. */
        val amount: Double get() = if (all) lot?.left ?: taken else taken / (one ?: 1.0)
    }

    /** Another food at home for an ingredient. */
    private data class Pick(val food: String, val lot: StockItem, val remember: Boolean = false)

    /** What a line comes to with its amounts. */
    enum class Note { STAPLE, NOTHING, LAST }

    /** A plan of another amount, or read again: the amounts are its own, the foods picked stay. */
    fun updated(plan: CookingPlan) = CookingDraft(plan, filled(plan, picks), picks)

    fun with(row: Row, value: Double?) = copy(rows = rows.map { if (it.id == row.id) it.copy(value = value) else it })

    /** Takes the lot for what the line lacks. */
    fun picking(lot: StockItem, line: Int): CookingDraft {
        if (rows.any { it.line == line && it.lot?.id == lot.id }) return this
        return copy(rows = rows + picked(plan, rows, lot, line), picks = picks + Pick(plan.lines[line].food, lot))
    }

    fun rows(line: Int): List<Row> = rows.filter { it.line == line }

    private fun isOf(pick: Pick, row: Row) = pick.food == plan.lines[row.line].food && pick.lot.id == row.lot?.id

    /** Whether the lot picked for the line's food is to be remembered as standing for it. */
    fun remembers(row: Row): Boolean = picks.firstOrNull { isOf(it, row) }?.remember ?: false

    fun remembering(row: Row, remember: Boolean) = copy(picks = picks.map { if (isOf(it, row)) it.copy(remember = remember) else it })

    fun note(line: Int): Note? {
        val mine = rows(line)
        val staple = plan.lines[line].staple
        return when {
            staple && mine.isEmpty() -> Note.STAPLE
            mine.all { it.taken == 0.0 } -> Note.NOTHING
            !staple && mine.all { it.lot != null && it.all } -> Note.LAST
            else -> null
        }
    }

    /** What is sent once the user confirms it. */
    fun input(key: String, amount: Double, portion: String?, store: Boolean): CookingInput {
        val takes = LinkedHashMap<String, Double>()
        val leftovers = mutableListOf<CookingLeftoverInput>()
        rows.filter { it.taken > 0 }.forEach { row ->
            if (row.lot != null) takes.merge(row.lot.id, row.amount, Double::plus) else if (row.storage != null) leftovers += CookingLeftoverInput(row.storage, row.taken)
        }
        val standIns = picks.filter { it.remember }.mapNotNull { pick -> pick.lot.food?.let { StandInInput(pick.food, it.id) } }
        return CookingInput(key, amount, portion, null, takes.map { CookingTakeInput(it.key, it.value) }, leftovers, standIns, store)
    }

    private companion object {
        fun one(lot: StockItem): Double? = if (lot.unit == StockUnit.GRAMS) 1.0 else lot.measure?.takeIf { lot.left > 0 }?.div(lot.left) ?: lot.size

        fun rounded(value: Double?): Double? = value?.takeIf { it > 0 }?.let { Math.round(it * 10) / 10.0 }

        fun row(lot: StockItem, line: Int, value: Double?, picked: Boolean = false): Row {
            val one = one(lot)
            return Row("$line/${lot.id}", line, lot, null, one, lot.left * (one ?: 1.0), picked, rounded(value))
        }

        fun picked(plan: CookingPlan, rows: List<Row>, lot: StockItem, line: Int): Row {
            val given = rows.filter { it.line == line && it.picked && it.one != null }.sumOf { it.taken }
            val lacking = max(0.0, (plan.lines[line].lacking ?: 0.0) - given)
            return row(lot, line, one(lot)?.let { min(lacking, lot.left * it) }, true)
        }

        fun filled(plan: CookingPlan, picks: List<Pick>): List<Row> {
            val rows = mutableListOf<Row>()
            plan.lines.forEachIndexed { index, line ->
                line.leftover?.let { rows += Row("$index/${it.storage}", index, null, it.storage, 1.0, line.available, false, rounded(it.grams)) }
                (line.lots + line.spoiled).filter { it.unit != StockUnit.STAPLE }.forEach { lot ->
                    val take = line.takes.firstOrNull { it.item == lot.id }
                    rows += row(lot, index, take?.let { it.measure ?: it.amount })
                }
                picks.filter { it.food == line.food }.forEach { pick ->
                    if (rows.none { it.line == index && it.lot?.id == pick.lot.id }) rows += picked(plan, rows, pick.lot, index)
                }
            }
            return rows
        }
    }
}

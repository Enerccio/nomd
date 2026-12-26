package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.StockProposal
import io.github.enerccio.nomd.protocol.StockProposalInput

/** Whether it corrects the other one: the same is done with the same lot, or the same food is added. */
fun StockProposal.replaces(other: StockProposal): Boolean {
    if (kind != other.kind) return false
    item?.let { return it == other.item }
    food?.let { return it.id == other.food?.id }
    return other.food == null && name != null && name.equals(other.name, ignoreCase = true)
}

/** What is sent back once the user confirms it. */
val StockProposal.input: StockProposalInput
    get() = StockProposalInput(kind, item, food?.id, name, unit, amount, size, place, until, dateKind, reason, frozen, store)

/** The changes that wait with those of a new answer: one the model proposes again takes the place of the earlier one. */
fun List<StockProposal>.adding(more: List<StockProposal>): List<StockProposal> = filterNot { earlier -> more.any { it.replaces(earlier) } } + more

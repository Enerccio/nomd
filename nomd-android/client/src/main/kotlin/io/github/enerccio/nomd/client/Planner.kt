package io.github.enerccio.nomd.client

import io.github.enerccio.nomd.protocol.PlannerChat
import io.github.enerccio.nomd.protocol.PlannerChoice
import io.github.enerccio.nomd.protocol.PlannerDishState
import io.github.enerccio.nomd.protocol.PlannerQuestion

/** What a tapped answer says to the planner: a recipe's page with its address. */
val PlannerChoice.said: String get() = url?.let { "$text ($it)" } ?: text

/** The answers picked to each of the questions as one message; empty while nothing is picked. */
fun List<PlannerQuestion>.answers(picked: List<Set<PlannerChoice>>): String =
    mapIndexedNotNull { index, question ->
        val answer = question.choices.filter { it in picked.getOrElse(index) { emptySet() } }.joinToString(", ") { it.said }
        if (answer.isEmpty()) null else if (size == 1) answer else question.question + " " + answer
    }.joinToString("\n\n")

/** Whether the conversation waits for the user: an answer being made, a question, a dish to confirm. */
val PlannerChat.isOpen: Boolean
    get() = working || unanswered || questions.isNotEmpty() || dishes.any { it.state == PlannerDishState.PROPOSED }

/** Whether [text] is the last thing the user said here: sending it again after a lost answer would say it twice. */
fun PlannerChat.hasSaid(text: String): Boolean = messages.lastOrNull { it.role == "user" }?.text?.trim()?.endsWith(text.trim()) == true

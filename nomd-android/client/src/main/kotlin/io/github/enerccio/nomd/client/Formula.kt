package io.github.enerccio.nomd.client

/**
 * A number typed as a calculation: `144/30`, `3*60`, `(250-12)/2`, `2,5*4`, as the web's number fields take it. The operators are
 * `+ - * /` (also `× x · ÷ : −`) with parentheses and a leading minus; a decimal separator is a point or a comma. Spaces do not matter.
 */
object Formula {
    private val PLAIN = Regex("-?[0-9]*[.,]?[0-9]*")

    /** The value of the text, null when it is blank or not a calculation (or divides by zero). */
    fun evaluate(text: String): Double? {
        val parser = Parser(text.filterNot { it.isWhitespace() || it == '\u00a0' })
        if (parser.chars.isEmpty()) return null
        return try {
            parser.sum().takeIf { parser.at == parser.chars.length && it.isFinite() }
        } catch (_: Invalid) {
            null
        }
    }

    /** Whether the text is a calculation rather than a plain number. */
    fun isCalculation(text: String): Boolean = !PLAIN.matches(text.trim())

    private class Invalid : Exception()

    private class Parser(val chars: String) {
        var at = 0

        fun sum(): Double {
            var value = product()
            while (at < chars.length) {
                when (chars[at]) {
                    '+' -> { at++; value += product() }
                    '-', '−' -> { at++; value -= product() }
                    else -> return value
                }
            }
            return value
        }

        fun product(): Double {
            var value = factor()
            while (at < chars.length) {
                when (chars[at]) {
                    '*', '×', 'x', 'X', '·' -> { at++; value *= factor() }
                    '/', '÷', ':' -> {
                        at++
                        val divisor = factor()
                        if (divisor == 0.0) throw Invalid()
                        value /= divisor
                    }
                    else -> return value
                }
            }
            return value
        }

        fun factor(): Double {
            if (at >= chars.length) throw Invalid()
            val c = chars[at]
            if (c == '-' || c == '−' || c == '+') {
                at++
                val value = factor()
                return if (c == '+') value else -value
            }
            if (c == '(') {
                at++
                val value = sum()
                if (at >= chars.length || chars[at] != ')') throw Invalid()
                at++
                return value
            }
            val number = StringBuilder()
            var separator = false
            while (at < chars.length) {
                val d = chars[at]
                if (d in '0'..'9') {
                    number.append(d)
                } else if ((d == '.' || d == ',') && !separator) {
                    separator = true
                    number.append('.')
                } else {
                    break
                }
                at++
            }
            if (number.isEmpty() || number.toString() == ".") throw Invalid()
            return number.toString().toDouble()
        }
    }
}

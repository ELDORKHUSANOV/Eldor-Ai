package uz.eldor.ai.core.common

import kotlin.math.PI
import kotlin.math.E
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Xavfsiz matematik ifoda hisoblagich (kod bajarmaydi). Qo'llab-quvvatlaydi:
 * + - * / ^ %, qavslar, unary minus, sqrt sin cos tan ln log abs, pi, e. Burchaklar gradusda.
 */
object Calculator {
    class CalcException(message: String) : Exception(message)

    fun evaluate(expression: String): Double {
        val normalized = expression
            .replace('×', '*').replace('÷', '/').replace(',', '.')
            .replace("**", "^").replace(" ", "")
            .lowercase()
        if (normalized.isEmpty()) throw CalcException("Ifoda bo'sh")
        if (normalized.length > 300) throw CalcException("Ifoda juda uzun")
        val parser = Parser(normalized)
        val value = parser.parseExpression()
        if (parser.pos != normalized.length) throw CalcException("Kutilmagan belgi: '${normalized[parser.pos]}'")
        if (value.isNaN() || value.isInfinite()) throw CalcException("Natija aniqlanmagan (masalan, nolga bo'lish)")
        return value
    }

    fun format(value: Double): String =
        if (abs(value - Math.round(value)) < 1e-9 && abs(value) < 1e15) Math.round(value).toString()
        else "%.6f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')

    private class Parser(val s: String) {
        var pos = 0

        private fun peek(): Char? = s.getOrNull(pos)
        private fun eat(c: Char): Boolean = if (peek() == c) { pos++; true } else false

        fun parseExpression(): Double {
            var v = parseTerm()
            while (true) {
                v = when {
                    eat('+') -> v + parseTerm()
                    eat('-') -> v - parseTerm()
                    else -> return v
                }
            }
        }

        private fun parseTerm(): Double {
            var v = parseFactor()
            while (true) {
                v = when {
                    eat('*') -> v * parseFactor()
                    eat('/') -> v / parseFactor()
                    eat('%') -> v % parseFactor()
                    else -> return v
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('-')) return -parseFactor()
            if (eat('+')) return parseFactor()
            val base = parsePrimary()
            return if (eat('^')) base.pow(parseFactor()) else base
        }

        private fun parsePrimary(): Double {
            if (eat('(')) {
                val v = parseExpression()
                if (!eat(')')) throw CalcException("Yopuvchi qavs yetishmaydi")
                return v
            }
            val start = pos
            val c = peek() ?: throw CalcException("Ifoda tugallanmagan")
            if (c.isDigit() || c == '.') {
                while (peek()?.let { it.isDigit() || it == '.' } == true) pos++
                return s.substring(start, pos).toDoubleOrNull() ?: throw CalcException("Noto'g'ri son")
            }
            if (c.isLetter()) {
                while (peek()?.isLetter() == true) pos++
                val name = s.substring(start, pos)
                return when (name) {
                    "pi" -> PI
                    "e" -> E
                    else -> {
                        if (!eat('(')) throw CalcException("'$name' dan keyin qavs kerak")
                        val arg = parseExpression()
                        if (!eat(')')) throw CalcException("Yopuvchi qavs yetishmaydi")
                        when (name) {
                            "sqrt" -> sqrt(arg)
                            "sin" -> sin(Math.toRadians(arg))
                            "cos" -> cos(Math.toRadians(arg))
                            "tan" -> tan(Math.toRadians(arg))
                            "ln" -> ln(arg)
                            "log" -> log10(arg)
                            "abs" -> abs(arg)
                            else -> throw CalcException("Noma'lum funksiya: $name")
                        }
                    }
                }
            }
            throw CalcException("Kutilmagan belgi: '$c'")
        }
    }
}

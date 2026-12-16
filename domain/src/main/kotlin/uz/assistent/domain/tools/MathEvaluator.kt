package uz.assistent.domain.tools

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Xavfsiz matematik ifoda hisoblagichi (+, -, *, /, %, ^, qavslar va funksiyalar). */
object MathEvaluator {
    fun evaluate(expression: String): Double {
        val parser = Parser(expression)
        val result = parser.parseExpression()
        parser.skipSpaces()
        if (!parser.isAtEnd) {
            throw IllegalArgumentException("Unexpected character at position ${parser.pos}: '${parser.peek()}'")
        }
        return result
    }

    fun format(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return value.toString()
        val asLong = value.toLong()
        return if (value == asLong.toDouble()) asLong.toString()
        else String.format(java.util.Locale.US, "%.8f", value).trimEnd('0').trimEnd('.')
    }

    private class Parser(private val src: String) {
        var pos = 0
        val isAtEnd: Boolean get() = pos >= src.length
        fun peek(): Char = src[pos]

        fun skipSpaces() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun match(ch: Char): Boolean {
            skipSpaces()
            if (pos < src.length && src[pos] == ch) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    match('+') -> x + parseTerm()
                    match('-') -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (true) {
                x = when {
                    match('*') || match('×') -> x * parsePower()
                    match('/') || match('÷') -> {
                        val d = parsePower()
                        if (d == 0.0) throw IllegalArgumentException("Division by zero")
                        x / d
                    }
                    match('%') -> x % parsePower()
                    else -> return x
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (match('^')) base.pow(parsePower()) else base
        }

        private fun parseUnary(): Double {
            if (match('+')) return parseUnary()
            if (match('-')) return -parseUnary()
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipSpaces()
            if (match('(')) {
                val x = parseExpression()
                if (!match(')')) throw IllegalArgumentException("Missing closing ')'")
                return x
            }
            if (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) {
                val start = pos
                while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                return src.substring(start, pos).toDouble()
            }
            if (pos < src.length && src[pos].isLetter()) {
                val start = pos
                while (pos < src.length && src[pos].isLetterOrDigit()) pos++
                val name = src.substring(start, pos).lowercase()
                if (name == "pi") return Math.PI
                if (name == "e") return Math.E
                if (!match('(')) throw IllegalArgumentException("Unknown symbol '$name'")
                val arg = parseExpression()
                if (!match(')')) throw IllegalArgumentException("Missing ')' after $name")
                return when (name) {
                    "sqrt" -> sqrt(arg)
                    "abs" -> abs(arg)
                    "sin" -> sin(Math.toRadians(arg))
                    "cos" -> cos(Math.toRadians(arg))
                    "tan" -> tan(Math.toRadians(arg))
                    "ln" -> ln(arg)
                    "log" -> log10(arg)
                    else -> throw IllegalArgumentException("Unknown function '$name'")
                }
            }
            throw IllegalArgumentException("Expected number at position $pos")
        }
    }
}

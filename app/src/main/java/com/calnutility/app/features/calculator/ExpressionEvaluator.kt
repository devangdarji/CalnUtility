package com.calnutility.app.features.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object ExpressionEvaluator {

    fun evaluate(rawExpression: String, radianMode: Boolean): Result<Double> = runCatching {
        val cleaned = preprocess(rawExpression)
        if (cleaned.isEmpty()) throw IllegalArgumentException("Empty")
        val parser = Parser(cleaned, radianMode)
        val value = parser.parseExpression()
        if (parser.pos < cleaned.length) {
            throw IllegalArgumentException("Unexpected character: ${cleaned[parser.pos]}")
        }
        if (value.isNaN() || value.isInfinite()) {
            throw ArithmeticException("Undefined")
        }
        value
    }

    fun formatResult(value: Double): String {
        if (value == 0.0) return "0"
        val absVal = abs(value)
        return if (absVal >= 1e12 || (absVal > 0 && absVal < 1e-7)) {
            val sci = DecimalFormat("0.######E0", DecimalFormatSymbols(Locale.US))
            sci.format(value)
        } else {
            val bd = BigDecimal.valueOf(value)
                .round(MathContext(12))
                .stripTrailingZeros()
            bd.toPlainString()
        }
    }

    /** Formats converter outputs with at most 5 decimal digits after '.'. */
    fun formatConverterResult(value: Double): String {
        if (value == 0.0 || value.isNaN() || value.isInfinite()) return "0"
        val absVal = abs(value)
        return if (absVal >= 1e12 || (absVal > 0 && absVal < 1e-5)) {
            val sci = DecimalFormat("0.#####E0", DecimalFormatSymbols(Locale.US))
            sci.format(value)
        } else {
            val df = DecimalFormat("#,##0.#####", DecimalFormatSymbols(Locale.US)).apply {
                roundingMode = RoundingMode.HALF_UP
                isGroupingUsed = false
            }
            df.format(value)
        }
    }

    private fun preprocess(input: String): String {
        val s = input
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("√", "sqrt")
            .replace("π", "pi")
            .replace(" ", "")
        // Auto-close unmatched open parentheses for live preview
        val openCount = s.count { it == '(' }
        val closeCount = s.count { it == ')' }
        return if (openCount > closeCount) {
            s + ")".repeat(openCount - closeCount)
        } else {
            s
        }
    }

    private class Parser(
        private val str: String,
        private val radianMode: Boolean
    ) {
        var pos = 0

        fun parseExpression(): Double {
            var x = parseTerm()
            while (pos < str.length) {
                when (str[pos]) {
                    '+' -> {
                        pos++
                        x += parseTerm()
                    }
                    '-' -> {
                        pos++
                        x -= parseTerm()
                    }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (pos < str.length) {
                when {
                    str[pos] == '*' -> {
                        pos++
                        x *= parsePower()
                    }
                    str[pos] == '/' -> {
                        pos++
                        val denom = parsePower()
                        if (denom == 0.0) throw ArithmeticException("Division by zero")
                        x /= denom
                    }
                    // Implicit multiplication before '(' or letter (e.g. 2pi, 2(3), 5sin(30))
                    str[pos] == '(' || str[pos].isLetter() -> {
                        x *= parsePower()
                    }
                    else -> return x
                }
            }
            return x
        }

        private fun parsePower(): Double {
            var x = parsePostfix()
            if (pos < str.length && str[pos] == '^') {
                pos++
                val exp = parsePower() // Right-associative
                x = x.pow(exp)
            }
            return x
        }

        private fun parsePostfix(): Double {
            var x = parseUnary()
            while (pos < str.length) {
                when (str[pos]) {
                    '%' -> {
                        pos++
                        x /= 100.0
                    }
                    '!' -> {
                        pos++
                        x = factorial(x)
                    }
                    else -> break
                }
            }
            return x
        }

        private fun parseUnary(): Double {
            if (pos < str.length) {
                if (str[pos] == '+') {
                    pos++
                    return parseUnary()
                }
                if (str[pos] == '-') {
                    pos++
                    return -parseUnary()
                }
            }
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            if (pos >= str.length) throw IllegalArgumentException("Unexpected end")

            if (str[pos] == '(') {
                pos++
                val x = parseExpression()
                if (pos < str.length && str[pos] == ')') {
                    pos++
                }
                return x
            }

            if (str[pos].isDigit() || str[pos] == '.') {
                val start = pos
                while (pos < str.length && (str[pos].isDigit() || str[pos] == '.')) {
                    pos++
                }
                return str.substring(start, pos).toDouble()
            }

            if (str[pos].isLetter()) {
                val start = pos
                while (pos < str.length && str[pos].isLetter()) {
                    pos++
                }
                val ident = str.substring(start, pos).lowercase(Locale.US)
                return when (ident) {
                    "pi" -> Math.PI
                    "e" -> Math.E
                    else -> {
                        val arg = if (pos < str.length && str[pos] == '(') {
                            pos++
                            val inner = parseExpression()
                            if (pos < str.length && str[pos] == ')') pos++
                            inner
                        } else {
                            parseUnary()
                        }
                        applyFunction(ident, arg)
                    }
                }
            }

            throw IllegalArgumentException("Unexpected char: ${str[pos]}")
        }

        private fun applyFunction(name: String, arg: Double): Double {
            val angle = if (radianMode) arg else Math.toRadians(arg)
            return when (name) {
                "sin" -> sin(angle)
                "cos" -> cos(angle)
                "tan" -> tan(angle)
                "asin" -> if (radianMode) asin(arg) else Math.toDegrees(asin(arg))
                "acos" -> if (radianMode) acos(arg) else Math.toDegrees(acos(arg))
                "atan" -> if (radianMode) atan(arg) else Math.toDegrees(atan(arg))
                "sqrt" -> {
                    if (arg < 0) throw ArithmeticException("Negative sqrt")
                    sqrt(arg)
                }
                "ln" -> {
                    if (arg <= 0) throw ArithmeticException("Domain error")
                    ln(arg)
                }
                "log" -> {
                    if (arg <= 0) throw ArithmeticException("Domain error")
                    log10(arg)
                }
                "abs" -> abs(arg)
                else -> throw IllegalArgumentException("Unknown function: $name")
            }
        }

        private fun factorial(n: Double): Double {
            if (n < 0 || n != n.toLong().toDouble() || n > 170) {
                throw ArithmeticException("Invalid factorial")
            }
            var res = 1.0
            for (i in 2..n.toInt()) {
                res *= i
            }
            return res
        }
    }
}

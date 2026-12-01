package com.rocioplata.familyfinaiapp.domain.money

import java.math.BigInteger

/** Signo que los botones del campo de monto añaden a la expresión (RF-18). */
enum class AmountOperator(val symbol: Char) { PLUS('+'), MINUS('-') }

/** Resultado de calcular el texto del campo de monto (RF-18). */
sealed interface AmountEvaluation {
    /** No hay ningún monto escrito. */
    data object Empty : AmountEvaluation

    /** Resultado en la unidad menor; puede ser cero o negativo, que la validación rechaza. */
    data class Value(val amountMinor: Long) : AmountEvaluation

    /** El resultado (en valor absoluto) supera [MoneyInput.MAX_INTEGER_DIGITS] dígitos enteros. */
    data object TooLarge : AmountEvaluation
}

/**
 * Texto del campo de monto del formulario (RF-05, RF-18): decide qué se puede escribir y lo convierte a la unidad
 * menor y al revés, siempre con aritmética entera. El texto puede ser un solo monto o una expresión de montos
 * sumados y restados (`1500+2300-200`). El separador decimal puede ser coma o punto; se conserva el que escribió
 * el usuario. El formato de salida para mostrar es de la interfaz (`MoneyFormat`).
 */
object MoneyInput {
    /** Dígitos máximos de la parte entera (el entero en la unidad menor sigue cabiendo en un `Long`). */
    const val MAX_INTEGER_DIGITS = 12

    private fun isSeparator(c: Char) = c == ',' || c == '.'

    /** `−` (U+2212) es el signo menos tipográfico que puede llegar de algún teclado; vale como `-`. */
    private fun operatorOf(c: Char): Char? = when (c) {
        '+' -> '+'
        '-', '\u2212' -> '-'
        else -> null
    }

    /**
     * Deja solo lo escribible: montos separados por `+` o `-`. Cada monto, con [filterNumber]. No se puede empezar
     * por un operador, un operador tras otro reemplaza al anterior y un monto sin dígitos (solo el separador)
     * seguido de un operador se descarta. Un operador al final se conserva para seguir escribiendo.
     */
    fun filter(raw: String, fractionDigits: Int): String {
        val out = StringBuilder()
        val operand = StringBuilder()
        for (c in raw) {
            val operator = operatorOf(c)
            if (operator == null) {
                operand.append(c)
                continue
            }
            val number = filterNumber(operand.toString(), fractionDigits)
            operand.clear()
            when {
                number.any { it in '0'..'9' } -> out.append(number).append(operator)
                out.isNotEmpty() -> out.setCharAt(out.length - 1, operator)
            }
        }
        return out.append(filterNumber(operand.toString(), fractionDigits)).toString()
    }

    /**
     * Un solo monto: dígitos, como mucho un separador (y solo si la moneda tiene decimales), la parte entera con
     * [MAX_INTEGER_DIGITS] dígitos como máximo y la fraccionaria con [fractionDigits]. Los ceros a la izquierda
     * sobrantes se quitan ("007" → "7", "00" → "0").
     */
    private fun filterNumber(raw: String, fractionDigits: Int): String {
        val integer = StringBuilder()
        val fraction = StringBuilder()
        var separator: Char? = null
        for (c in raw) {
            when {
                c in '0'..'9' -> if (separator == null) integer.append(c) else fraction.append(c)
                isSeparator(c) && fractionDigits > 0 && separator == null -> separator = c
            }
        }
        val trimmed = integer.toString().trimStart('0')
        // Solo ceros ("000") queda un "0"; sin ningún dígito entero queda vacío (",5" sigue siendo editable).
        val integerPart = (if (trimmed.isEmpty() && integer.isNotEmpty()) "0" else trimmed).take(MAX_INTEGER_DIGITS)
        val fractionPart = fraction.take(fractionDigits)
        return if (separator == null) integerPart else "$integerPart$separator$fractionPart"
    }

    /** Si [text] (ya filtrado) suma o resta al menos dos montos, o tiene un operador tras el primero. */
    fun isExpression(text: String): Boolean = text.drop(1).any { operatorOf(it) != null }

    /**
     * Calcula la expresión de [text] (RF-18). Un operador final se ignora. Se suma con `BigInteger` para que un paso
     * intermedio grande no desborde; solo el resultado tiene que caber en [MAX_INTEGER_DIGITS] dígitos enteros.
     */
    fun evaluate(text: String, fractionDigits: Int): AmountEvaluation {
        val filtered = filter(text, fractionDigits)
        var total = BigInteger.ZERO
        var anyAmount = false
        var sign = 1
        val operand = StringBuilder()
        fun addOperand() {
            parse(operand.toString(), fractionDigits)?.let { value ->
                anyAmount = true
                total += BigInteger.valueOf(value).let { if (sign < 0) it.negate() else it }
            }
            operand.clear()
        }
        for (c in filtered) {
            val operator = operatorOf(c)
            if (operator == null) {
                operand.append(c)
            } else {
                addOperand()
                sign = if (operator == '-') -1 else 1
            }
        }
        addOperand()
        if (!anyAmount) return AmountEvaluation.Empty
        return if (total.abs() > maxAmountMinor(fractionDigits)) AmountEvaluation.TooLarge
        else AmountEvaluation.Value(total.toLong())
    }

    /**
     * El resultado de una expresión como texto editable, para reemplazarla al salir del campo o al guardar (RF-18),
     * con el separador que haya escrito el usuario (coma si no escribió ninguno). Nulo si [text] no es una
     * expresión o su resultado no es un monto válido (cero, negativo o demasiado grande): entonces se conserva.
     */
    fun resolve(text: String, fractionDigits: Int): String? {
        val filtered = filter(text, fractionDigits)
        if (!isExpression(filtered)) return null
        val value = (evaluate(filtered, fractionDigits) as? AmountEvaluation.Value)?.amountMinor ?: return null
        if (value <= 0L) return null
        return format(value, fractionDigits, filtered.firstOrNull(::isSeparator) ?: ',')
    }

    /** Mayor monto en la unidad menor: [MAX_INTEGER_DIGITS] nueves en la parte entera y en la fraccionaria. */
    private fun maxAmountMinor(fractionDigits: Int): BigInteger =
        BigInteger.TEN.pow(MAX_INTEGER_DIGITS + fractionDigits) - BigInteger.ONE

    /**
     * Un solo monto: texto → unidad menor, o `null` si no hay un monto (vacío o solo el separador). La parte fraccionaria
     * se completa con ceros ("12,5" en USD son 1250) y una parte entera vacía cuenta como cero (",5").
     * Devuelve `null` también si el texto no es un número válido para esos decimales.
     */
    fun parse(text: String, fractionDigits: Int): Long? {
        val filtered = filterNumber(text, fractionDigits)
        val separatorAt = filtered.indexOfFirst(::isSeparator)
        val integer = if (separatorAt < 0) filtered else filtered.substring(0, separatorAt)
        val fraction = if (separatorAt < 0) "" else filtered.substring(separatorAt + 1)
        if (integer.isEmpty() && fraction.isEmpty()) return null
        val integerValue = if (integer.isEmpty()) 0L else integer.toLong()
        var scale = 1L
        repeat(fractionDigits) { scale *= 10 }
        val fractionValue = if (fraction.isEmpty()) 0L else fraction.padEnd(fractionDigits, '0').toLong()
        return integerValue * scale + fractionValue
    }

    /** Unidad menor → texto editable, sin separador de miles: 125000 con 2 decimales y coma → "1250,00". */
    fun format(amountMinor: Long, fractionDigits: Int, separator: Char = ','): String {
        require(amountMinor >= 0) { "El monto de un campo no es negativo" }
        require(isSeparator(separator)) { "Separador no válido: $separator" }
        if (fractionDigits == 0) return amountMinor.toString()
        val digits = amountMinor.toString().padStart(fractionDigits + 1, '0')
        val cut = digits.length - fractionDigits
        return digits.substring(0, cut) + separator + digits.substring(cut)
    }
}

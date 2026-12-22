package com.example.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object IndianCurrencyFormatter {

    /**
     * Formats an INR amount using the Indian numbering system (e.g., ₹1,24,900 or ₹12,34,567.50).
     * Omits unnecessary .00 decimals when the amount is a whole rupee value.
     */
    fun formatInr(amount: Double): String {
        val safeAmount = if (amount.isFinite()) amount else 0.0
        val negative = safeAmount < 0.0
        val totalPaise = (abs(safeAmount) * 100.0).roundToLong()
        val rupees = totalPaise / 100L
        val paise = (totalPaise % 100L).toInt()

        val groupedRupees = formatIndianGrouping(rupees)
        val fractionPart = if (paise == 0) "" else ".${paise.toString().padStart(2, '0')}"
        val signPrefix = if (negative && totalPaise > 0L) "-" else ""
        return "${signPrefix}₹$groupedRupees$fractionPart"
    }

    private fun formatIndianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val groupedRest = StringBuilder()
        var index = rest.length
        while (index > 0) {
            val start = (index - 2).coerceAtLeast(0)
            if (groupedRest.isNotEmpty()) {
                groupedRest.insert(0, ',')
            }
            groupedRest.insert(0, rest.substring(start, index))
            index = start
        }
        return "$groupedRest,$lastThree"
    }

    /**
     * Formats a signed INR delta such as +₹14,500 or -₹2,400.
     */
    fun formatSignedDelta(delta: Double): String {
        val safeDelta = if (delta.isFinite()) delta else 0.0
        return when {
            safeDelta > 0.005 -> "+${formatInr(safeDelta)}"
            safeDelta < -0.005 -> "-${formatInr(abs(safeDelta))}"
            else -> formatInr(0.0)
        }
    }

    /**
     * Formats a signed percentage such as +9.2%, -3.5%, or 0.0%.
     */
    fun formatSignedPercent(percent: Double): String {
        val safePercent = if (percent.isFinite()) percent else 0.0
        val symbols = DecimalFormatSymbols(Locale.US)
        val df = DecimalFormat("0.0", symbols)
        return when {
            safePercent > 0.05 -> "+${df.format(safePercent)}%"
            safePercent < -0.05 -> "-${df.format(abs(safePercent))}%"
            else -> "0.0%"
        }
    }

    fun formatDate(timestampMs: Long): String {
        val formatter = SimpleDateFormat("MMM d, yyyy", Locale.US)
        return formatter.format(Date(timestampMs))
    }
}

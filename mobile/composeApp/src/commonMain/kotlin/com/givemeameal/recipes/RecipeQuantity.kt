package com.givemeameal.recipes

internal fun recipeQuantity(quantity: String, unit: String): String {
    val whole = quantity.substringBefore('.')
    val fraction = quantity.substringAfter('.', "")
    if (unit == "count") return quantity.trimFraction()

    // The recipe API supplies a nonnegative decimal with three fractional digits.
    val hundredths = whole.toLong() * 100 + (fraction.padEnd(3, '0').toInt() + 5) / 10
    if (hundredths == 0L && fraction.any { it != '0' }) return "<0.01 $unit"

    val rounded = "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}"
    return "${rounded.trimFraction()} $unit"
}

private fun String.trimFraction(): String =
    if ('.' in this) trimEnd('0').trimEnd('.') else this

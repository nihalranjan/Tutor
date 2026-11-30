package app.tutor.app.ui

private val supers = mapOf('0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹')
private val power = Regex("\\^(\\d+)")

/** Content is stored as plain ASCII maths (x^2, sqrt). Students read it as they would in a textbook. */
fun String.prettyMath(): String = this
    .replace(power) { m -> m.groupValues[1].map { supers[it] ?: it }.joinToString("") }
    .replace("sqrt(", "√(")
    .replace(">=", "≥")
    .replace("<=", "≤")
    .replace(" * ", " × ")

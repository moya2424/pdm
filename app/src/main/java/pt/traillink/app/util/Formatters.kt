package pt.traillink.app.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val locale = Locale.forLanguageTag("pt-PT")
private val dayFormatter = DateTimeFormatter.ofPattern("d MMM", locale)
private val dateTimeFormatter = DateTimeFormatter.ofPattern("d MMM · HH:mm", locale)

fun formattedDate(isoDate: String): String = runCatching {
    Instant.parse(isoDate).atZone(ZoneId.systemDefault()).format(dayFormatter)
}.getOrDefault("")

fun formattedDateTime(isoDate: String): String = runCatching {
    Instant.parse(isoDate).atZone(ZoneId.systemDefault()).format(dateTimeFormatter)
}.getOrDefault("")

fun relativeTime(isoDate: String): String {
    if (isoDate.isBlank()) return ""
    return runCatching {
        val instant = Instant.parse(isoDate)
        val now = Instant.now()
        val minutes = ChronoUnit.MINUTES.between(instant, now)
        when {
            minutes < 1 -> "agora"
            minutes < 60 -> "há ${minutes} min"
            minutes < 60 * 24 -> "há ${minutes / 60} h"
            minutes < 60 * 24 * 7 -> "há ${minutes / (60 * 24)} d"
            else -> formattedDate(isoDate)
        }
    }.getOrDefault("")
}

fun formatDistance(km: Double): String {
    if (km <= 0.0) return "—"
    return if (km < 10) String.format(locale, "%.1f km", km) else "${km.toInt()} km"
}

fun formatCompact(value: Int): String = when {
    value >= 1_000_000 -> String.format(locale, "%.1fM", value / 1_000_000.0)
    value >= 1_000 -> String.format(locale, "%.1fk", value / 1_000.0)
    else -> value.toString()
}

fun ratingText(rating: Double): String =
    if (rating <= 0) "—" else String.format(locale, "%.1f", rating)

fun plural(n: Int, singular: String, plural: String): String = if (n == 1) singular else plural

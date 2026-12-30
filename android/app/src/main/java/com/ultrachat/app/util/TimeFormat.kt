package com.ultrachat.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Форматирование времени в стиле мессенджера:
 * «14:32», «Сегодня», «Вчера», «12 марта», «12 марта 2025».
 */
object TimeFormat {

    private val ru get() = Locale.forLanguageTag("ru")
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
    private val dateFmt = DateTimeFormatter.ofPattern("d MMMM", ru)
    private val dateYearFmt = DateTimeFormatter.ofPattern("d MMMM yyyy", ru)
    private val listDateFmt = DateTimeFormatter.ofPattern("d.MM.yy")

    private fun localDate(ts: Long): LocalDate =
        Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()

    /** ЧЧ:ММ для времени внутри пузыря сообщения. */
    fun time(ts: Long): String =
        timeFmt.format(Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()))

    /** Заголовок-разделитель дней: Сегодня / Вчера / дата. */
    fun dayLabel(ts: Long, today: LocalDate = LocalDate.now()): String {
        val date = localDate(ts)
        return when (date) {
            today -> "Сегодня"
            today.minusDays(1) -> "Вчера"
            else -> if (date.year == today.year) dateFmt.format(date) else dateYearFmt.format(date)
        }
    }

    /** Метка времени в списке чатов: «14:32» сегодня, «Вчера», иначе «дд.мм.гг». */
    fun chatListStamp(ts: Long, today: LocalDate = LocalDate.now()): String {
        val date = localDate(ts)
        return when (date) {
            today -> timeFmt.format(date)
            today.minusDays(1) -> "Вчера"
            else -> listDateFmt.format(date)
        }
    }

    /** «был(а) в сети …» для оффлайн-собеседника. */
    fun relativeLastSeen(ts: Long, now: Long, today: LocalDate = LocalDate.now()): String {
        if (ts <= 0) return "не в сети"
        val diff = now - ts
        return when {
            diff < 60_000 -> "был(а) только что"
            diff < 3_600_000 -> "был(а) ${diff / 60_000} мин назад"
            diff < 86_400_000 -> "был(а) ${diff / 3_600_000} ч назад"
            else -> "был(а) ${chatListStamp(ts, today)}"
        }
    }
}

package com.ultrachat.app

import com.ultrachat.app.util.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TimeFormatTest {

    private val zone = ZoneId.systemDefault()

    private fun at(y: Int, month: Int, d: Int, h: Int, min: Int): Long =
        LocalDate.of(y, month, d).atTime(h, min).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `day labels - today yesterday and date`() {
        val today = LocalDate.of(2025, 3, 14)
        assertEquals("Сегодня", TimeFormat.dayLabel(at(2025, 3, 14, 10, 0), today))
        assertEquals("Вчера", TimeFormat.dayLabel(at(2025, 3, 13, 10, 0), today))
        assertEquals("12 марта", TimeFormat.dayLabel(at(2025, 3, 12, 10, 0), today))
        assertEquals("12 марта 2024", TimeFormat.dayLabel(at(2024, 3, 12, 10, 0), today))
    }

    @Test
    fun `chat list stamp uses time for today`() {
        val today = LocalDate.of(2025, 3, 14)
        assertEquals("09:05", TimeFormat.chatListStamp(at(2025, 3, 14, 9, 5), today))
        assertEquals("Вчера", TimeFormat.chatListStamp(at(2025, 3, 13, 23, 0), today))
        assertEquals("02.01.25", TimeFormat.chatListStamp(at(2025, 1, 2, 12, 0), today))
    }

    @Test
    fun `relative last seen`() {
        val now = at(2025, 3, 14, 12, 0)
        assertEquals("был(а) только что", TimeFormat.relativeLastSeen(now - 30_000, now))
        assertEquals("был(а) 5 мин назад", TimeFormat.relativeLastSeen(now - 5 * 60_000, now))
        assertEquals("был(а) 3 ч назад", TimeFormat.relativeLastSeen(now - 3 * 3_600_000, now))
        assertEquals("не в сети", TimeFormat.relativeLastSeen(0, now))
    }

    @Test
    fun `message time is HH mm`() {
        assertEquals("08:07", TimeFormat.time(at(2025, 3, 14, 8, 7)))
    }
}

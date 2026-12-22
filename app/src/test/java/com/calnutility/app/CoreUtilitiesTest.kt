package com.calnutility.app

import com.calnutility.app.features.calendar.RecurrenceType
import com.calnutility.app.features.calendar.RememberItem
import com.calnutility.app.features.calendar.ReminderScheduler
import com.calnutility.app.features.sensors.classifyEmfLevel
import com.calnutility.app.features.sensors.classifyLuxLevel
import com.calnutility.app.features.sensors.classifySoundLevel
import com.calnutility.app.features.sensors.formatCalibrationSign
import com.calnutility.app.features.sensors.parseGgaMslAltitude
import com.calnutility.app.features.stats.StatsFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class CoreUtilitiesTest {

    @Test
    fun storageFormatter_usesDecimalSiMatchingAndroidSettings() {
        assertEquals("128.00 GB", StatsFormatters.formatStorageBytes(128_000_000_000L))
        assertEquals("49.01 GB", StatsFormatters.formatStorageBytes(49_010_000_000L))
        assertEquals("500 KB", StatsFormatters.formatStorageBytes(500_000L))
        assertEquals("4.00 GB", StatsFormatters.formatBytes(4L * 1024L * 1024L * 1024L))
    }

    @Test
    fun batteryVoltageNormalizer_handlesOemUnits() {
        assertEquals(4000, StatsFormatters.normalizeBatteryVoltageMv(4))
        assertEquals(3900, StatsFormatters.normalizeBatteryVoltageMv(39))
        assertEquals(4125, StatsFormatters.normalizeBatteryVoltageMv(4125))
        assertEquals(4200, StatsFormatters.normalizeBatteryVoltageMv(4_200_000))
        assertEquals(0, StatsFormatters.normalizeBatteryVoltageMv(0))
    }

    @Test
    fun nmeaGgaParser_extractsMslAltitudeWithChecksumValidation() {
        val gnggaPayload = "GNGGA,092725.00,4717.11399,N,00833.91590,E,1,08,1.01,499.6,M,48.0,M,,"
        val cs = gnggaPayload.fold(0) { acc, ch -> acc xor ch.code }
        val signedValid = "$" + gnggaPayload + "*%02X".format(cs)
        assertEquals(499.6, parseGgaMslAltitude(signedValid)!!, 0.001)

        val badChecksum = "$" + gnggaPayload + "*FF"
        assertNull(parseGgaMslAltitude(badChecksum))

        val noFixPayload = "GPGGA,092725.00,,,,,0,00,,,499.6,M,,M,,"
        val noFixCs = noFixPayload.fold(0) { acc, ch -> acc xor ch.code }
        assertNull(parseGgaMslAltitude("$" + noFixPayload + "*%02X".format(noFixCs)))
    }

    @Test
    fun sensorClassifiersAndCalibrationFormatter_workAccurately() {
        assertEquals("0.0 dB", formatCalibrationSign(0f))
        assertEquals("+4.5 dB", formatCalibrationSign(4.5f))
        assertEquals("-3.0 dB", formatCalibrationSign(-3f))

        assertEquals("Whisper Quiet", classifySoundLevel(28f).first)
        assertEquals("Hearing Risk (>85 dBA)", classifySoundLevel(92f).first)
        assertEquals("Direct Sunlight", classifyLuxLevel(18_000f).first)
        assertEquals("Normal Earth Field", classifyEmfLevel(46f, null).first)
        assertEquals("Strong Metal / EMF", classifyEmfLevel(180f, 120f).first)
    }

    @Test
    fun reminderScheduler_advancesRecurringOccurrencesAfterTriggerTime() {
        val dailyItem = RememberItem(
            title = "Standup",
            dateIso = "2026-12-22",
            hour = 9,
            minute = 0,
            recurrence = RecurrenceType.DAILY,
            notifyEnabled = true
        )
        assertEquals(
            LocalDate.of(2026, 12, 22),
            ReminderScheduler.nextOccurrenceDate(dailyItem, LocalDateTime.of(2026, 12, 22, 8, 59))
        )
        // Immediately after firing at 9:00:01, must advance to tomorrow so next alarm is armed!
        assertEquals(
            LocalDate.of(2026, 12, 23),
            ReminderScheduler.nextOccurrenceDate(dailyItem, LocalDateTime.of(2026, 12, 22, 9, 0, 1))
        )

        val weeklyItem = dailyItem.copy(recurrence = RecurrenceType.WEEKLY)
        assertEquals(
            LocalDate.of(2026, 12, 29),
            ReminderScheduler.nextOccurrenceDate(weeklyItem, LocalDateTime.of(2026, 12, 22, 9, 5))
        )

        val oneTimeItem = dailyItem.copy(recurrence = RecurrenceType.NONE)
        assertNull(ReminderScheduler.nextOccurrenceDate(oneTimeItem, LocalDateTime.of(2026, 12, 22, 9, 1)))
    }
}

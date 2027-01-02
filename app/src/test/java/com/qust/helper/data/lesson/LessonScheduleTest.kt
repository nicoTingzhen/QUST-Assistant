package com.qust.helper.data.lesson

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LessonScheduleTest {

	private fun toMinutes(hhmm: String): Int {
		val parts = hhmm.split(":")
		return parts[0].toInt() * 60 + parts[1].toInt()
	}

	private fun verifySchedule(name: String, starts: Array<String>, ends: Array<String>, deltas: IntArray) {
		assertEquals("$name start length", LessonSchedule.MAX_PERIODS, starts.size)
		assertEquals("$name end length", LessonSchedule.MAX_PERIODS, ends.size)
		assertEquals("$name delta length", LessonSchedule.MAX_PERIODS, deltas.size)

		var expectedMinute = toMinutes("08:00")
		for(i in 0 until LessonSchedule.MAX_PERIODS) {
			val startMin = toMinutes(starts[i])
			val endMin = toMinutes(ends[i])
			expectedMinute += deltas[i]
			assertEquals("$name slot ${i + 1} start from delta", expectedMinute, startMin)
			assertEquals("$name slot ${i + 1} duration", LessonSchedule.LESSON_DURATION, endMin - startMin)
		}
	}

	@Test
	fun allSchedules_have11PeriodsOf45MinutesWithConsistentDeltas() {
		verifySchedule("default winter", LessonSchedule.DEFAULT_WINTER_START, LessonSchedule.DEFAULT_WINTER_END, LessonSchedule.DEFAULT_WINTER_DELTAS)
		verifySchedule("default summer", LessonSchedule.DEFAULT_SUMMER_START, LessonSchedule.DEFAULT_SUMMER_END, LessonSchedule.DEFAULT_SUMMER_DELTAS)
		verifySchedule("gaomi winter", LessonSchedule.GAOMI_WINTER_START, LessonSchedule.GAOMI_WINTER_END, LessonSchedule.GAOMI_WINTER_DELTAS)
		verifySchedule("gaomi summer", LessonSchedule.GAOMI_SUMMER_START, LessonSchedule.GAOMI_SUMMER_END, LessonSchedule.GAOMI_SUMMER_DELTAS)
	}

	@Test
	fun parsePeriodRange_parsesAndClampsSafely() {
		assertEquals(Pair(1, 2), LessonSchedule.parsePeriodRange("1-2"))
		assertEquals(Pair(9, 11), LessonSchedule.parsePeriodRange("9-11"))
		assertEquals(Pair(11, 11), LessonSchedule.parsePeriodRange("11"))
		assertEquals(Pair(11, 11), LessonSchedule.parsePeriodRange("12-13"))
		assertEquals(Pair(1, 3), LessonSchedule.parsePeriodRange("0-3"))
		assertNull(LessonSchedule.parsePeriodRange(""))
		assertNull(LessonSchedule.parsePeriodRange("abc"))
		assertNull(LessonSchedule.parsePeriodRange("1-2", maxPeriods = 0))
	}
}

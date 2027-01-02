package com.qust.helper.data.lesson

/**
 * 课程节次与作息时间常量（纯 Kotlin，供单测直接引用）
 */
object LessonSchedule {

	const val MAX_PERIODS = 11

	const val LESSON_DURATION = 45

	val DEFAULT_WINTER_START = arrayOf(
		"08:00", "08:55", "10:00", "10:55",
		"13:30", "14:25", "15:30", "16:25",
		"18:00", "18:55", "19:50"
	)

	val DEFAULT_WINTER_END = arrayOf(
		"08:45", "09:40", "10:45", "11:40",
		"14:15", "15:10", "16:15", "17:10",
		"18:45", "19:40", "20:35"
	)

	val DEFAULT_WINTER_DELTAS = intArrayOf(0, 55, 65, 55, 155, 55, 65, 55, 95, 55, 55)

	// 夏季晚课 18:30 为暂定值，待学校发布 2027 夏季作息通知后按需调整
	val DEFAULT_SUMMER_START = arrayOf(
		"08:00", "08:55", "10:00", "10:55",
		"14:00", "14:55", "16:00", "16:55",
		"18:30", "19:25", "20:20"
	)

	val DEFAULT_SUMMER_END = arrayOf(
		"08:45", "09:40", "10:45", "11:40",
		"14:45", "15:40", "16:45", "17:40",
		"19:15", "20:10", "21:05"
	)

	val DEFAULT_SUMMER_DELTAS = intArrayOf(0, 55, 65, 55, 185, 55, 65, 55, 95, 55, 55)

	val GAOMI_WINTER_START = arrayOf(
		"08:30", "09:20", "10:25", "11:15",
		"13:30", "14:20", "15:25", "16:15",
		"18:00", "18:50", "19:40"
	)

	val GAOMI_WINTER_END = arrayOf(
		"09:15", "10:05", "11:10", "12:00",
		"14:15", "15:05", "16:10", "17:00",
		"18:45", "19:35", "20:25"
	)

	val GAOMI_WINTER_DELTAS = intArrayOf(30, 50, 65, 50, 135, 50, 65, 50, 105, 50, 50)

	val GAOMI_SUMMER_START = arrayOf(
		"08:30", "09:20", "10:25", "11:15",
		"14:00", "14:50", "15:55", "16:45",
		"18:30", "19:20", "20:10"
	)

	val GAOMI_SUMMER_END = arrayOf(
		"09:15", "10:05", "11:10", "12:00",
		"14:45", "15:35", "16:40", "17:30",
		"19:15", "20:05", "20:55"
	)

	val GAOMI_SUMMER_DELTAS = intArrayOf(30, 50, 65, 50, 165, 50, 65, 50, 105, 50, 50)

	/**
	 * 解析教务返回的节次区间（如 "1-2"、"9-11"、"11"），并安全夹取到 [1, maxPeriods]
	 */
	fun parsePeriodRange(jcs: String, maxPeriods: Int = MAX_PERIODS): Pair<Int, Int>? {
		if(maxPeriods <= 0) return null
		val sp = jcs.split("-")
		val rawStart = sp.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
		val rawEnd = sp.getOrNull(1)?.trim()?.toIntOrNull() ?: rawStart
		val start = rawStart.coerceIn(1, maxPeriods)
		val end = rawEnd.coerceIn(start, maxPeriods)
		return Pair(start, end)
	}
}

package com.example.core

import java.util.Calendar
import java.util.TimeZone

data class StreakDayNode(
  val epochDay: Long,
  val shortLabel: String,
  val isToday: Boolean,
  val isCompleted: Boolean,
)

data class LiveStreakSnapshot(
  val currentStreakDays: Int,
  val longestStreakDays: Int,
  val studiedToday: Boolean,
  val todayStudyMinutes: Int,
  val dailyGoalMinutes: Int,
  val milestoneLabel: String,
  val statusMessage: String,
  val weekNodes: List<StreakDayNode>,
  val subjectLabel: String? = null,
  val totalSubjectMinutes: Int? = null,
)

object StreakDateUtils {
  private const val MILLIS_PER_DAY = 86_400_000L
  const val ALL_SUBJECTS_FILTER = "All Subjects"

  fun isConcreteSubject(subject: String?): Boolean {
    val clean = subject?.trim().orEmpty()
    return clean.isNotEmpty() &&
      !clean.equals(ALL_SUBJECTS_FILTER, ignoreCase = true) &&
      !clean.equals("All", ignoreCase = true) &&
      !clean.equals("General", ignoreCase = true)
  }

  fun subjectDocKey(subject: String): String =
    subject
      .trim()
      .lowercase()
      .replace(Regex("[^a-z0-9]+"), "_")
      .trim('_')
      .ifBlank { "general" }
      .take(64)

  fun currentLocalEpochDay(
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
  ): Long {
    val offset = timeZone.getOffset(nowMillis)
    return (nowMillis + offset) / MILLIS_PER_DAY
  }

  fun shortWeekdayLabel(epochDay: Long): String {
    val cal =
      Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = epochDay * MILLIS_PER_DAY + (MILLIS_PER_DAY / 2L)
      }
    return when (cal.get(Calendar.DAY_OF_WEEK)) {
      Calendar.MONDAY -> "Mon"
      Calendar.TUESDAY -> "Tue"
      Calendar.WEDNESDAY -> "Wed"
      Calendar.THURSDAY -> "Thu"
      Calendar.FRIDAY -> "Fri"
      Calendar.SATURDAY -> "Sat"
      Calendar.SUNDAY -> "Sun"
      else -> "Day"
    }
  }

  fun computeNextStreakMetrics(
    prevStreakDays: Long,
    prevLongestStreakDays: Long,
    prevLastStudyEpochDay: Long,
    prevTodayMinutes: Long,
    prevRecentDays: List<Long>,
    addedMinutes: Long,
    todayEpochDay: Long = currentLocalEpochDay(),
  ): StreakComputeResult {
    val safeAdded = addedMinutes.coerceAtLeast(0L)
    val baseStreak = prevStreakDays.coerceAtLeast(0L)
    val nextStreak =
      when {
        prevLastStudyEpochDay == todayEpochDay -> baseStreak.coerceAtLeast(1L)
        prevLastStudyEpochDay == todayEpochDay - 1L -> baseStreak + 1L
        prevLastStudyEpochDay == 0L && baseStreak >= 1L -> baseStreak
        else -> 1L
      }
    val nextLongest = maxOf(prevLongestStreakDays.coerceAtLeast(baseStreak), nextStreak)
    val nextTodayMinutes =
      if (prevLastStudyEpochDay == todayEpochDay) {
        (prevTodayMinutes.coerceAtLeast(0L) + safeAdded)
      } else {
        safeAdded
      }
    val nextRecentDays =
      (prevRecentDays + todayEpochDay)
        .filter { it > 0L }
        .distinct()
        .sorted()
        .takeLast(14)

    return StreakComputeResult(
      streakDays = nextStreak,
      longestStreakDays = nextLongest,
      lastStudyEpochDay = todayEpochDay,
      todayStudyMinutes = nextTodayMinutes,
      recentStudyEpochDays = nextRecentDays,
    )
  }

  fun computeHistoricalStreakFromDays(
    epochDays: List<Long>,
    todayEpochDay: Long = currentLocalEpochDay(),
  ): Pair<Long, Long> {
    val sorted = epochDays.filter { it > 0L }.distinct().sorted()
    if (sorted.isEmpty()) return 0L to 0L

    var longest = 1L
    var run = 1L
    for (i in 1 until sorted.size) {
      if (sorted[i] == sorted[i - 1] + 1L) {
        run += 1L
        if (run > longest) longest = run
      } else {
        run = 1L
      }
    }

    val daySet = sorted.toHashSet()
    val anchorDay =
      when {
        todayEpochDay in daySet -> todayEpochDay
        (todayEpochDay - 1L) in daySet -> todayEpochDay - 1L
        else -> null
      }
    var current = 0L
    if (anchorDay != null) {
      var cursor = anchorDay
      while (cursor in daySet) {
        current += 1L
        cursor -= 1L
      }
    }
    return current to maxOf(longest, current)
  }

  fun buildLiveSnapshot(
    rawStreakDays: Long,
    rawLongestStreakDays: Long,
    lastStudyEpochDay: Long,
    rawTodayMinutes: Long,
    dailyGoalMinutes: Long,
    recentStudyEpochDays: List<Long>,
    todayEpochDay: Long = currentLocalEpochDay(),
    subjectLabel: String? = null,
    totalSubjectMinutes: Long? = null,
  ): LiveStreakSnapshot {
    val cleanSubject = subjectLabel?.trim()?.takeIf { it.isNotEmpty() && it != ALL_SUBJECTS_FILTER }
    val goalMins = dailyGoalMinutes.coerceAtLeast(5L).toInt()
    val studiedToday =
      lastStudyEpochDay == todayEpochDay || todayEpochDay in recentStudyEpochDays
    val effectiveStreak =
      when {
        studiedToday -> rawStreakDays.coerceAtLeast(1L).toInt()
        lastStudyEpochDay == todayEpochDay - 1L -> rawStreakDays.coerceAtLeast(1L).toInt()
        lastStudyEpochDay == 0L && cleanSubject == null -> rawStreakDays.coerceAtLeast(1L).toInt()
        lastStudyEpochDay == 0L -> rawStreakDays.coerceAtLeast(0L).toInt()
        else -> 0
      }
    val effectiveTodayMinutes =
      if (lastStudyEpochDay == todayEpochDay) rawTodayMinutes.coerceAtLeast(0L).toInt() else 0
    val minBest = if (cleanSubject == null) 1 else 0
    val bestStreak =
      maxOf(rawLongestStreakDays.toInt(), effectiveStreak, rawStreakDays.toInt()).coerceAtLeast(minBest)

    val completedSet =
      buildSet {
        addAll(recentStudyEpochDays)
        if (lastStudyEpochDay > 0L) add(lastStudyEpochDay)
      }

    val weekNodes =
      (6 downTo 0).map { daysAgo ->
        val day = todayEpochDay - daysAgo
        StreakDayNode(
          epochDay = day,
          shortLabel = if (daysAgo == 0) "Today" else shortWeekdayLabel(day),
          isToday = daysAgo == 0,
          isCompleted = day in completedSet,
        )
      }

    val milestone =
      when {
        effectiveStreak >= 30 -> "30-Day Legend"
        effectiveStreak >= 14 -> "14-Day Champion"
        effectiveStreak >= 7 -> "7-Day Scholar"
        effectiveStreak >= 3 -> "3-Day Momentum"
        effectiveStreak >= 1 -> "Day 1 Spark"
        else -> "Start Today"
      }

    val remainingMins = (goalMins - effectiveTodayMinutes).coerceAtLeast(0)
    val statusMsg =
      if (cleanSubject != null) {
        when {
          !studiedToday && effectiveStreak > 0 ->
            "Study $cleanSubject today to extend this streak to ${effectiveStreak + 1} days!"
          !studiedToday ->
            "Log a $cleanSubject pulse, quiz, or card review today to start your subject streak!"
          remainingMins > 0 ->
            "Today's $cleanSubject streak is locked in! $remainingMins min left toward your daily goal."
          else ->
            "$cleanSubject daily target complete — awesome subject mastery!"
        }
      } else {
        when {
          !studiedToday && effectiveStreak > 0 ->
            "Study today to extend your streak to ${effectiveStreak + 1} days!"
          !studiedToday ->
            "Complete a quick study pulse today to ignite Day 1 of your streak!"
          remainingMins > 0 ->
            "Today's streak is locked in! $remainingMins min left to reach your daily goal."
          else ->
            "Daily goal crushed! Keep the momentum glowing strong."
        }
      }

    return LiveStreakSnapshot(
      currentStreakDays = effectiveStreak,
      longestStreakDays = bestStreak,
      studiedToday = studiedToday,
      todayStudyMinutes = effectiveTodayMinutes,
      dailyGoalMinutes = goalMins,
      milestoneLabel = milestone,
      statusMessage = statusMsg,
      weekNodes = weekNodes,
      subjectLabel = cleanSubject,
      totalSubjectMinutes = totalSubjectMinutes?.coerceAtLeast(0L)?.toInt(),
    )
  }
}

data class StreakComputeResult(
  val streakDays: Long,
  val longestStreakDays: Long,
  val lastStudyEpochDay: Long,
  val todayStudyMinutes: Long,
  val recentStudyEpochDays: List<Long>,
)

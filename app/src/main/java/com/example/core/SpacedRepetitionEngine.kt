package com.example.core

import com.example.model.Flashcard
import com.example.model.ReviewSchedule
import kotlin.math.roundToLong

data class Sm2ComputationResult(
  val easeFactor: Double,
  val intervalDays: Long,
  val intervalMinutes: Long,
  val repetitions: Long,
  val lapses: Long,
  val lastQuality: Long,
  val averagePerformance: Double,
  val totalReviews: Long,
  val lastReviewedAtMillis: Long,
  val nextReviewAtMillis: Long,
  val masteryLevel: Long,
  val isCorrect: Boolean,
)

/**
 * Pure SM-2 spaced-repetition scheduler for StudyPulse flashcards.
 *
 * Maps 4 student self-grades (0 = Again, 1 = Hard, 2 = Good, 3 = Easy)
 * into ease factor, repetition count, lapse tracking, and next due timestamp.
 */
object SpacedRepetitionEngine {
  private const val MIN_EASE_FACTOR = 1.3
  private const val DEFAULT_EASE_FACTOR = 2.5
  private const val MAX_EASE_FACTOR = 3.5
  private const val MAX_INTERVAL_DAYS = 365L
  private const val MINUTES_PER_DAY = 1440L
  private const val MILLIS_PER_MINUTE = 60_000L

  fun computeNextReview(
    existing: ReviewSchedule?,
    card: Flashcard,
    quality: Int,
    nowMillis: Long = System.currentTimeMillis(),
  ): Sm2ComputationResult {
    val safeQuality = quality.coerceIn(0, 3)
    val prevEase = (existing?.easeFactor ?: DEFAULT_EASE_FACTOR).coerceIn(MIN_EASE_FACTOR, MAX_EASE_FACTOR)
    val prevReps = (existing?.repetitions ?: card.reviewCount.coerceAtMost(3L)).coerceAtLeast(0L)
    val prevLapses = (existing?.lapses ?: 0L).coerceAtLeast(0L)
    val prevIntervalDays = (existing?.intervalDays ?: 0L).coerceAtLeast(0L)
    val prevTotalReviews = (existing?.totalReviews ?: card.reviewCount).coerceAtLeast(0L)
    val prevAvgPerf =
      (existing?.averagePerformance
        ?: if (card.reviewCount > 0L) {
          (card.correctCount.toDouble() / card.reviewCount.toDouble()).coerceIn(0.0, 1.0)
        } else {
          0.0
        })
        .coerceIn(0.0, 1.0)

    val sm2Quality =
      when (safeQuality) {
        0 -> 1.0
        1 -> 3.0
        2 -> 4.0
        else -> 5.0
      }

    val delta = 0.1 - (5.0 - sm2Quality) * (0.08 + (5.0 - sm2Quality) * 0.02)
    val nextEase =
      if (safeQuality == 0) {
        (prevEase - 0.20).coerceIn(MIN_EASE_FACTOR, MAX_EASE_FACTOR)
      } else {
        (prevEase + delta).coerceIn(MIN_EASE_FACTOR, MAX_EASE_FACTOR)
      }

    val nextReps: Long
    val nextLapses: Long
    val nextIntervalDays: Long
    val nextIntervalMinutes: Long
    val nextMastery: Long

    when (safeQuality) {
      0 -> {
        // Forgot card: reset repetition chain and schedule short re-learning step (5 min)
        nextReps = 0L
        nextLapses = prevLapses + 1L
        nextIntervalDays = 0L
        nextIntervalMinutes = 5L
        nextMastery = 1L
      }
      1 -> {
        // Hard recall: modest bump without advancing full ease growth
        nextReps = if (prevReps == 0L) 1L else prevReps
        nextLapses = prevLapses
        if (prevReps == 0L || prevIntervalDays == 0L) {
          nextIntervalDays = 0L
          nextIntervalMinutes = 12L * 60L // 12 hours
        } else {
          val days = (prevIntervalDays * 1.2).roundToLong().coerceIn(1L, 180L)
          nextIntervalDays = days
          nextIntervalMinutes = days * MINUTES_PER_DAY
        }
        nextMastery = card.masteryLevel.coerceIn(1L, 4L)
      }
      2 -> {
        // Good recall: canonical SM-2 steps (1d -> 6d -> interval * EF)
        nextReps = prevReps + 1L
        nextLapses = prevLapses
        val days =
          when (nextReps) {
            1L -> 1L
            2L -> 6L
            else -> (prevIntervalDays.coerceAtLeast(1L) * nextEase).roundToLong().coerceIn(2L, MAX_INTERVAL_DAYS)
          }
        nextIntervalDays = days
        nextIntervalMinutes = days * MINUTES_PER_DAY
        nextMastery = (card.masteryLevel + 1L).coerceIn(2L, 5L)
      }
      else -> {
        // Easy recall: accelerated SM-2 interval with 1.3x easy bonus
        nextReps = prevReps + 1L
        nextLapses = prevLapses
        val days =
          when (nextReps) {
            1L -> 4L
            2L -> 10L
            else ->
              (prevIntervalDays.coerceAtLeast(1L) * nextEase * 1.3)
                .roundToLong()
                .coerceIn(4L, MAX_INTERVAL_DAYS)
          }
        nextIntervalDays = days
        nextIntervalMinutes = days * MINUTES_PER_DAY
        nextMastery = (card.masteryLevel + 2L).coerceIn(3L, 5L)
      }
    }

    val qualityScore =
      when (safeQuality) {
        0 -> 0.0
        1 -> 0.45
        2 -> 0.80
        else -> 1.0
      }
    val nextTotalReviews = prevTotalReviews + 1L
    val nextAvgPerf =
      (((prevAvgPerf * prevTotalReviews) + qualityScore) / nextTotalReviews.toDouble())
        .coerceIn(0.0, 1.0)

    val nextDueMillis = nowMillis + (nextIntervalMinutes * MILLIS_PER_MINUTE)
    val roundedEase = (nextEase * 100.0).roundToLong() / 100.0
    val roundedPerf = (nextAvgPerf * 1000.0).roundToLong() / 1000.0

    return Sm2ComputationResult(
      easeFactor = roundedEase.coerceIn(MIN_EASE_FACTOR, MAX_EASE_FACTOR),
      intervalDays = nextIntervalDays,
      intervalMinutes = nextIntervalMinutes.coerceAtLeast(1L),
      repetitions = nextReps,
      lapses = nextLapses,
      lastQuality = safeQuality.toLong(),
      averagePerformance = roundedPerf,
      totalReviews = nextTotalReviews,
      lastReviewedAtMillis = nowMillis,
      nextReviewAtMillis = nextDueMillis,
      masteryLevel = nextMastery,
      isCorrect = safeQuality >= 2,
    )
  }

  fun previewIntervalLabel(
    existing: ReviewSchedule?,
    card: Flashcard,
    quality: Int,
  ): String {
    val computed = computeNextReview(existing, card, quality, nowMillis = 0L)
    return formatInterval(computed.intervalDays, computed.intervalMinutes)
  }

  fun formatInterval(intervalDays: Long, intervalMinutes: Long): String {
    if (intervalDays >= 30L) {
      val months = intervalDays / 30L
      return "${months}mo"
    }
    if (intervalDays >= 1L) {
      return "${intervalDays}d"
    }
    val hours = intervalMinutes / 60L
    return if (hours >= 1L) "${hours}h" else "${intervalMinutes.coerceAtLeast(1L)}m"
  }

  fun effectiveNextReviewAt(schedule: ReviewSchedule?, card: Flashcard): Long =
    schedule?.nextReviewAtMillis?.takeIf { it > 0L } ?: card.nextReviewAtMillis

  fun isCardDue(
    schedule: ReviewSchedule?,
    card: Flashcard,
    nowMillis: Long = System.currentTimeMillis(),
  ): Boolean {
    val reviews = schedule?.totalReviews ?: card.reviewCount
    if (reviews == 0L) return true
    val nextDue = effectiveNextReviewAt(schedule, card)
    return nextDue <= nowMillis
  }

  fun formatDueStatus(
    schedule: ReviewSchedule?,
    card: Flashcard,
    nowMillis: Long = System.currentTimeMillis(),
  ): String {
    val reviews = schedule?.totalReviews ?: card.reviewCount
    if (reviews == 0L) return "New · Due now"
    val nextDue = effectiveNextReviewAt(schedule, card)
    val deltaMs = nextDue - nowMillis
    if (deltaMs <= 0L) return "Due now"
    val mins = (deltaMs / MILLIS_PER_MINUTE).coerceAtLeast(1L)
    if (mins < 60L) return "Due in ${mins}m"
    val hours = mins / 60L
    if (hours < 24L) return "Due in ${hours}h"
    val days = (hours + 12L) / 24L
    return "Due in ${days}d"
  }

  fun sortCardsForReview(
    cards: List<Flashcard>,
    schedulesByCardId: Map<String, ReviewSchedule>,
    nowMillis: Long = System.currentTimeMillis(),
  ): List<Flashcard> {
    return cards.sortedWith(
      compareBy<Flashcard>(
        { !isCardDue(schedulesByCardId[it.id], it, nowMillis) },
        { effectiveNextReviewAt(schedulesByCardId[it.id], it) },
        { it.masteryLevel },
      )
    )
  }
}

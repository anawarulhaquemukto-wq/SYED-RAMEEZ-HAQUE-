package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.LiveStreakSnapshot
import com.example.core.StreakDayNode
import com.example.ui.theme.MonoFontFamily

@Composable
fun VisualStreakCounterCard(
  streak: LiveStreakSnapshot,
  isLoggingPulse: Boolean,
  onLogDailyStudyPulse: () -> Unit,
  onQuickReviewCards: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val animatedStreakCount by animateIntAsState(
    targetValue = streak.currentStreakDays,
    animationSpec = spring(dampingRatio = 0.7f, stiffness = 320f),
    label = "animated_streak_count",
  )
  val animatedGoalProgress by animateFloatAsState(
    targetValue =
      (streak.todayStudyMinutes.toFloat() / streak.dailyGoalMinutes.coerceAtLeast(1).toFloat())
        .coerceIn(0f, 1f),
    animationSpec = spring(stiffness = 280f),
    label = "animated_daily_goal_progress",
  )

  val infiniteTransition = rememberInfiniteTransition(label = "streak_live_pulse")
  val flamePulse by infiniteTransition.animateFloat(
    initialValue = 1f,
    targetValue = if (streak.studiedToday) 1.12f else 1.04f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(durationMillis = 1250),
        repeatMode = RepeatMode.Reverse,
      ),
    label = "flame_scale",
  )
  val liveDotAlpha by infiniteTransition.animateFloat(
    initialValue = 0.35f,
    targetValue = 1f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(durationMillis = 900),
        repeatMode = RepeatMode.Reverse,
      ),
    label = "live_dot_alpha",
  )

  val flameContainerColor by animateColorAsState(
    targetValue =
      if (streak.studiedToday) MaterialTheme.colorScheme.tertiaryContainer
      else MaterialTheme.colorScheme.surfaceVariant,
    animationSpec = tween(durationMillis = 300),
    label = "flame_container",
  )
  val flameTintColor by animateColorAsState(
    targetValue =
      if (streak.studiedToday) MaterialTheme.colorScheme.tertiary
      else MaterialTheme.colorScheme.onSurfaceVariant,
    animationSpec = tween(durationMillis = 300),
    label = "flame_tint",
  )

  val gradientBrush =
    Brush.linearGradient(
      colors =
        if (streak.studiedToday) {
          listOf(
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.32f),
            MaterialTheme.colorScheme.surface,
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f),
          )
        } else {
          listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
            MaterialTheme.colorScheme.surface,
          )
        }
    )

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (streak.studiedToday) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
          else MaterialTheme.colorScheme.outlineVariant,
      ),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = modifier.fillMaxWidth().testTag("visual_streak_counter_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().background(gradientBrush).padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Top Row: Animated Flame + Large Live Count + Best & Live Pill
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          modifier = Modifier.weight(1f),
        ) {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = flameContainerColor,
            modifier = Modifier.size(60.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Filled.LocalFireDepartment,
                contentDescription = stringResource(R.string.cd_streak_flame),
                tint = flameTintColor,
                modifier = Modifier.size(34.dp).scale(flamePulse),
              )
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color =
                if (streak.subjectLabel != null)
                  MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
              modifier = Modifier.testTag("streak_subject_scope_badge"),
            ) {
              Text(
                text =
                  if (streak.subjectLabel != null) "${streak.subjectLabel.uppercase()} STREAK"
                  else "ALL SUBJECTS",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color =
                  if (streak.subjectLabel != null) MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }

            Row(
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "$animatedStreakCount",
                style = MaterialTheme.typography.displaySmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("streak_days_count_text"),
              )
              Text(
                text = if (animatedStreakCount == 1) "DAY STREAK" else "DAYS STREAK",
                style = MaterialTheme.typography.labelLarge,
                color =
                  if (streak.studiedToday) MaterialTheme.colorScheme.tertiary
                  else MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 5.dp),
              )
            }
            val milestoneLine =
              if (streak.subjectLabel != null && streak.totalSubjectMinutes != null) {
                "${streak.milestoneLabel} · ${streak.totalSubjectMinutes}m total"
              } else {
                streak.milestoneLabel
              }
            Text(
              text = milestoneLine,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.secondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = liveDotAlpha))
              )
              Text(
                text = stringResource(R.string.streak_live_badge),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.EmojiEvents,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = "Best ${streak.longestStreakDays}d",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // 7-Day Real-Time Streak Strip
      Row(
        modifier = Modifier.fillMaxWidth().testTag("streak_week_strip"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        streak.weekNodes.forEach { dayNode ->
          StreakDayPill(node = dayNode)
        }
      }

      // Today's Real-Time Goal Progress
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Filled.Schedule,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(15.dp),
            )
            Text(
              text =
                if (streak.subjectLabel != null) "Today's ${streak.subjectLabel} Pulse"
                else "Today's Study Pulse",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = "${streak.todayStudyMinutes} / ${streak.dailyGoalMinutes} min",
            style = MaterialTheme.typography.labelMedium,
            fontFamily = MonoFontFamily,
            color =
              if (streak.todayStudyMinutes >= streak.dailyGoalMinutes)
                MaterialTheme.colorScheme.secondary
              else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("streak_today_minutes_text"),
          )
        }
        LinearProgressIndicator(
          progress = { animatedGoalProgress },
          modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
          color =
            if (streak.studiedToday) MaterialTheme.colorScheme.tertiary
            else MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Text(
          text = streak.statusMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      // Motivational Actions
      val checkInLabel =
        if (streak.subjectLabel != null) "Check In ${streak.subjectLabel} (+5m)"
        else stringResource(R.string.streak_check_in_cta)
      val boostLabel =
        if (streak.subjectLabel != null) "Log +5m ${streak.subjectLabel}"
        else stringResource(R.string.streak_boost_cta)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (!streak.studiedToday) {
          Button(
            onClick = onLogDailyStudyPulse,
            enabled = !isLoggingPulse,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
              ),
            modifier = Modifier.weight(1f).testTag("log_daily_streak_button"),
          ) {
            if (isLoggingPulse) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onTertiary,
              )
            } else {
              Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = checkInLabel,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        } else {
          FilledTonalButton(
            onClick = onLogDailyStudyPulse,
            enabled = !isLoggingPulse,
            modifier = Modifier.weight(1f).testTag("log_daily_streak_button"),
          ) {
            if (isLoggingPulse) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = boostLabel,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        OutlinedButton(
          onClick = onQuickReviewCards,
          modifier = Modifier.testTag("streak_quick_cards_button"),
        ) {
          Text("Review Cards")
        }
      }

      AnimatedVisibility(visible = streak.todayStudyMinutes >= streak.dailyGoalMinutes) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Check,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text =
                if (streak.subjectLabel != null)
                  "${streak.subjectLabel} daily goal complete — awesome consistency!"
                else "Daily study target complete — awesome consistency!",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StreakDayPill(node: StreakDayNode) {
  val bgColor =
    when {
      node.isCompleted && node.isToday -> MaterialTheme.colorScheme.tertiary
      node.isCompleted -> MaterialTheme.colorScheme.secondary
      node.isToday -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
      else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }

  val iconTint =
    when {
      node.isCompleted && node.isToday -> MaterialTheme.colorScheme.onTertiary
      node.isCompleted -> MaterialTheme.colorScheme.onSecondary
      node.isToday -> MaterialTheme.colorScheme.tertiary
      else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Box(
      modifier =
        Modifier.size(34.dp)
          .clip(CircleShape)
          .background(bgColor)
          .then(
            if (node.isToday) {
              Modifier.border(
                width = 2.dp,
                color = MaterialTheme.colorScheme.tertiary,
                shape = CircleShape,
              )
            } else {
              Modifier
            }
          ),
      contentAlignment = Alignment.Center,
    ) {
      when {
        node.isCompleted -> {
          Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = "${node.shortLabel} studied",
            tint = iconTint,
            modifier = Modifier.size(18.dp),
          )
        }
        node.isToday -> {
          Icon(
            imageVector = Icons.Filled.LocalFireDepartment,
            contentDescription = "Today ready to study",
            tint = iconTint,
            modifier = Modifier.size(17.dp),
          )
        }
        else -> {
          Box(
            modifier =
              Modifier.size(7.dp)
                .clip(CircleShape)
                .background(iconTint)
          )
        }
      }
    }
    Text(
      text = node.shortLabel,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = if (node.isToday) FontWeight.Bold else FontWeight.Medium,
      color =
        if (node.isToday) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
  }
}

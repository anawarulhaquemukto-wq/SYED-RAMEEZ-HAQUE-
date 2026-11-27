package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.FlashcardDeck
import com.example.model.QuizBankQuestion
import com.example.model.QuizResult
import com.example.model.SubjectProgressSummary
import com.example.model.UserProfile
import com.example.ui.theme.MonoFontFamily
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class AnalyticsChartMode(val label: String) {
  QUIZ_SCORES("Quiz Scores"),
  SUBJECT_MASTERY("Subject Mastery"),
  ACTIVITY_BREAKDOWN("Activity & Tiers"),
}

private data class SubjectBarMetric(
  val subject: String,
  val quizAvgPercent: Float,
  val flashcardMasteryPercent: Float,
  val bankAccuracyPercent: Float,
  val quizAttempts: Int,
  val masteredCards: Int,
  val totalCards: Int,
  val bankAnswered: Int,
)

/**
 * Native Jetpack Compose interactive data visualization suite backed by Firestore activity:
 * quiz score trends, per-subject mastery grouped bar comparisons, and mastery/tier breakdowns.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyAnalyticsChartsComponent(
  profile: UserProfile?,
  decks: List<FlashcardDeck>,
  quizResults: List<QuizResult>,
  questionBank: List<QuizBankQuestion>,
  subjectSummaries: List<SubjectProgressSummary>,
  modifier: Modifier = Modifier,
) {
  var selectedMode by remember { mutableStateOf(AnalyticsChartMode.QUIZ_SCORES) }

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = modifier.fillMaxWidth().testTag("study_analytics_component"),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Learning Analytics",
          style = MaterialTheme.typography.titleLarge,
        )
        Text(
          text = "Live visualizations from your Firestore quiz, flashcard & question bank activity.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AnalyticsChartMode.entries.forEach { mode ->
          val icon =
            when (mode) {
              AnalyticsChartMode.QUIZ_SCORES -> Icons.AutoMirrored.Filled.ShowChart
              AnalyticsChartMode.SUBJECT_MASTERY -> Icons.Filled.BarChart
              AnalyticsChartMode.ACTIVITY_BREAKDOWN -> Icons.Filled.PieChart
            }
          FilterChip(
            selected = selectedMode == mode,
            onClick = { selectedMode = mode },
            label = { Text(mode.label) },
            leadingIcon = {
              Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            modifier = Modifier.testTag("analytics_tab_${mode.name.lowercase()}"),
          )
        }
      }

      when (selectedMode) {
        AnalyticsChartMode.QUIZ_SCORES -> {
          QuizScoreTrendPanel(quizResults = quizResults)
        }
        AnalyticsChartMode.SUBJECT_MASTERY -> {
          SubjectMasteryBarPanel(
            subjectSummaries = subjectSummaries,
            questionBank = questionBank,
          )
        }
        AnalyticsChartMode.ACTIVITY_BREAKDOWN -> {
          ActivityAndMasteryRingPanel(
            profile = profile,
            decks = decks,
            quizResults = quizResults,
            questionBank = questionBank,
          )
        }
      }
    }
  }
}

@Composable
private fun QuizScoreTrendPanel(quizResults: List<QuizResult>) {
  val ordered = remember(quizResults) { quizResults.take(12).reversed() }
  if (ordered.isEmpty()) {
    EmptyAnalyticsPlaceholder(
      title = stringResource(R.string.empty_progress_title),
      subtitle = stringResource(R.string.empty_progress_subtitle),
    )
    return
  }

  var selectedIdx by remember(ordered) { mutableIntStateOf(ordered.lastIndex) }
  val selectedQuiz = ordered.getOrNull(selectedIdx)
  val avgScore = remember(ordered) { ordered.map { it.scorePercent.toFloat() }.average().toFloat() }
  val animProgress by animateFloatAsState(
    targetValue = 1f,
    animationSpec = tween(durationMillis = 550),
    label = "quiz_trend_anim",
  )

  val lineColor = MaterialTheme.colorScheme.secondary
  val pointColor = MaterialTheme.colorScheme.primary
  val avgLineColor = MaterialTheme.colorScheme.tertiary
  val gridColor = MaterialTheme.colorScheme.outlineVariant
  val surfaceColor = MaterialTheme.colorScheme.surface
  val labelTextColor = MaterialTheme.colorScheme.onSurfaceVariant
  val textMeasurer = rememberTextMeasurer()

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (selectedQuiz != null) {
      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("quiz_chart_selected_tooltip"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = selectedQuiz.quizTitle,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${selectedQuiz.subject} · ${selectedQuiz.correctCount}/${selectedQuiz.totalQuestions} correct · Tap points to inspect",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
            )
          }
          Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "${selectedQuiz.scorePercent}%",
              style = MaterialTheme.typography.labelLarge,
              fontFamily = MonoFontFamily,
              color = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
      }
    }

    Canvas(
      modifier =
        Modifier.fillMaxWidth()
          .height(190.dp)
          .pointerInput(ordered) {
            detectTapGestures { offset ->
              val leftPad = 36.dp.toPx()
              val rightPad = 14.dp.toPx()
              val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
              if (ordered.size == 1) {
                selectedIdx = 0
              } else {
                val stepX = chartW / (ordered.size - 1)
                val nearest =
                  ordered.indices.minByOrNull { idx ->
                    abs(offset.x - (leftPad + idx * stepX))
                  }
                if (nearest != null) selectedIdx = nearest
              }
            }
          }
          .testTag("quiz_score_trend_canvas")
    ) {
      val leftPad = 36.dp.toPx()
      val rightPad = 14.dp.toPx()
      val topPad = 12.dp.toPx()
      val bottomPad = 24.dp.toPx()
      val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
      val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

      val axisStyle =
        TextStyle(
          color = labelTextColor,
          fontSize = 10.sp,
          fontFamily = MonoFontFamily,
        )

      // Horizontal percentage gridlines
      listOf(0, 50, 100).forEach { pct ->
        val y = topPad + chartH * (1f - pct / 100f)
        drawLine(
          color = gridColor.copy(alpha = 0.7f),
          start = Offset(leftPad, y),
          end = Offset(leftPad + chartW, y),
          strokeWidth = 1.dp.toPx(),
        )
        val measured = textMeasurer.measure("$pct%", axisStyle)
        drawText(
          textLayoutResult = measured,
          topLeft = Offset(0f, y - measured.size.height / 2f),
        )
      }

      // Average reference dashed line
      val avgY = topPad + chartH * (1f - (avgScore / 100f).coerceIn(0f, 1f))
      drawLine(
        color = avgLineColor.copy(alpha = 0.8f),
        start = Offset(leftPad, avgY),
        end = Offset(leftPad + chartW, avgY),
        strokeWidth = 1.5.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
      )

      val points =
        if (ordered.size == 1) {
          val y = topPad + chartH * (1f - (ordered.first().scorePercent.toFloat() / 100f).coerceIn(0f, 1f) * animProgress)
          listOf(Offset(leftPad + chartW / 2f, y))
        } else {
          val stepX = chartW / (ordered.size - 1)
          ordered.mapIndexed { idx, res ->
            val x = leftPad + idx * stepX
            val scoreRatio = (res.scorePercent.toFloat() / 100f).coerceIn(0f, 1f) * animProgress
            val y = topPad + chartH * (1f - scoreRatio)
            Offset(x, y)
          }
        }

      if (points.size >= 2) {
        val linePath = Path()
        val areaPath = Path()
        points.forEachIndexed { idx, pt ->
          if (idx == 0) {
            linePath.moveTo(pt.x, pt.y)
            areaPath.moveTo(pt.x, topPad + chartH)
            areaPath.lineTo(pt.x, pt.y)
          } else {
            val prev = points[idx - 1]
            val midX = (prev.x + pt.x) / 2f
            linePath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
            areaPath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
          }
        }
        areaPath.lineTo(points.last().x, topPad + chartH)
        areaPath.close()

        drawPath(
          path = areaPath,
          brush =
            Brush.verticalGradient(
              colors = listOf(lineColor.copy(alpha = 0.30f), lineColor.copy(alpha = 0.02f)),
              startY = topPad,
              endY = topPad + chartH,
            ),
        )
        drawPath(
          path = linePath,
          color = lineColor,
          style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
      }

      // Draw selection guide line + points + X-axis tags
      points.forEachIndexed { idx, pt ->
        val isSelected = idx == selectedIdx
        if (isSelected) {
          drawLine(
            color = pointColor.copy(alpha = 0.35f),
            start = Offset(pt.x, topPad),
            end = Offset(pt.x, topPad + chartH),
            strokeWidth = 1.5.dp.toPx(),
          )
          drawCircle(
            color = pointColor.copy(alpha = 0.22f),
            radius = 11.dp.toPx(),
            center = pt,
          )
        }
        drawCircle(
          color = if (isSelected) pointColor else lineColor,
          radius = if (isSelected) 6.dp.toPx() else 4.5.dp.toPx(),
          center = pt,
        )
        drawCircle(
          color = surfaceColor,
          radius = if (isSelected) 2.5.dp.toPx() else 2.dp.toPx(),
          center = pt,
        )

        if (ordered.size <= 6 || idx == 0 || idx == ordered.lastIndex || idx == selectedIdx) {
          val xLabel = textMeasurer.measure("#${idx + 1}", axisStyle)
          drawText(
            textLayoutResult = xLabel,
            topLeft =
              Offset(
                x = (pt.x - xLabel.size.width / 2f).coerceIn(leftPad, leftPad + chartW - xLabel.size.width),
                y = topPad + chartH + 6.dp.toPx(),
              ),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ChartLegendDot(color = lineColor, label = "Quiz Score %")
      ChartLegendDot(color = avgLineColor, label = "Avg: ${avgScore.roundToInt()}%")
      Text(
        text = "${ordered.size} sessions",
        style = MaterialTheme.typography.labelSmall,
        fontFamily = MonoFontFamily,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectMasteryBarPanel(
  subjectSummaries: List<SubjectProgressSummary>,
  questionBank: List<QuizBankQuestion>,
) {
  val metrics =
    remember(subjectSummaries, questionBank) {
      val allSubjects =
        (subjectSummaries.map { it.subject } + questionBank.map { it.subject })
          .map { it.trim() }
          .filter { it.isNotBlank() }
          .distinct()
          .take(6)

      allSubjects.map { subject ->
        val summary = subjectSummaries.firstOrNull { it.subject.equals(subject, ignoreCase = true) }
        val bankForSubject = questionBank.filter { it.subject.equals(subject, ignoreCase = true) }
        val bankAnswered = bankForSubject.sumOf { it.timesAnswered.toInt() }
        val bankCorrect = bankForSubject.sumOf { it.timesCorrect.toInt() }
        val bankAcc =
          if (bankAnswered > 0) (bankCorrect * 100f / bankAnswered)
          else 0f
        val flashPct =
          if ((summary?.totalCards ?: 0) > 0) {
            (summary!!.masteredCards * 100f) / summary.totalCards.toFloat()
          } else 0f
        SubjectBarMetric(
          subject = subject,
          quizAvgPercent = (summary?.averageQuizPercent ?: 0).toFloat(),
          flashcardMasteryPercent = flashPct,
          bankAccuracyPercent = bankAcc,
          quizAttempts = summary?.quizAttempts ?: 0,
          masteredCards = summary?.masteredCards ?: 0,
          totalCards = summary?.totalCards ?: 0,
          bankAnswered = bankAnswered,
        )
      }
    }

  if (metrics.isEmpty()) {
    EmptyAnalyticsPlaceholder(
      title = "No subject mastery data yet",
      subtitle = "Review flashcards or complete a quiz to compare mastery across your subjects.",
    )
    return
  }

  var selectedIdx by remember(metrics) { mutableIntStateOf(0) }
  val selected = metrics.getOrNull(selectedIdx)
  val animFactor by animateFloatAsState(
    targetValue = 1f,
    animationSpec = tween(durationMillis = 550),
    label = "bar_anim",
  )

  val quizBarColor = MaterialTheme.colorScheme.primary
  val cardBarColor = MaterialTheme.colorScheme.secondary
  val bankBarColor = MaterialTheme.colorScheme.tertiary
  val gridColor = MaterialTheme.colorScheme.outlineVariant
  val labelTextColor = MaterialTheme.colorScheme.onSurfaceVariant
  val highlightBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
  val textMeasurer = rememberTextMeasurer()

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (selected != null) {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("subject_bar_tooltip"),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "${selected.subject} Breakdown (tap a subject bar group)",
            style = MaterialTheme.typography.titleSmall,
          )
          Text(
            text =
              "Quiz Avg: ${selected.quizAvgPercent.roundToInt()}% (${selected.quizAttempts}) · " +
                "Cards: ${selected.masteredCards}/${selected.totalCards} · " +
                "Bank Accuracy: ${selected.bankAccuracyPercent.roundToInt()}%",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    Canvas(
      modifier =
        Modifier.fillMaxWidth()
          .height(190.dp)
          .pointerInput(metrics) {
            detectTapGestures { offset ->
              val leftPad = 36.dp.toPx()
              val chartW = (size.width - leftPad).coerceAtLeast(1f)
              val groupW = chartW / metrics.size.coerceAtLeast(1)
              val idx = ((offset.x - leftPad) / groupW).toInt().coerceIn(0, metrics.lastIndex)
              selectedIdx = idx
            }
          }
          .testTag("subject_mastery_bar_canvas")
    ) {
      val leftPad = 36.dp.toPx()
      val topPad = 12.dp.toPx()
      val bottomPad = 26.dp.toPx()
      val chartW = (size.width - leftPad).coerceAtLeast(1f)
      val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
      val axisStyle = TextStyle(color = labelTextColor, fontSize = 10.sp, fontFamily = MonoFontFamily)

      listOf(0, 50, 100).forEach { pct ->
        val y = topPad + chartH * (1f - pct / 100f)
        drawLine(
          color = gridColor.copy(alpha = 0.7f),
          start = Offset(leftPad, y),
          end = Offset(leftPad + chartW, y),
          strokeWidth = 1.dp.toPx(),
        )
        val measured = textMeasurer.measure("$pct%", axisStyle)
        drawText(measured, topLeft = Offset(0f, y - measured.size.height / 2f))
      }

      val groupW = chartW / metrics.size
      val barW = (groupW * 0.2f).coerceIn(6.dp.toPx(), 16.dp.toPx())
      val gap = (barW * 0.35f).coerceAtLeast(2.dp.toPx())

      metrics.forEachIndexed { idx, item ->
        val groupLeft = leftPad + idx * groupW
        if (idx == selectedIdx) {
          drawRoundRect(
            color = highlightBg,
            topLeft = Offset(groupLeft + 4.dp.toPx(), topPad),
            size = Size(groupW - 8.dp.toPx(), chartH),
            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
          )
        }

        val totalClusterW = barW * 3 + gap * 2
        val startX = groupLeft + (groupW - totalClusterW) / 2f
        val values =
          listOf(
            item.quizAvgPercent to quizBarColor,
            item.flashcardMasteryPercent to cardBarColor,
            item.bankAccuracyPercent to bankBarColor,
          )
        values.forEachIndexed { bIdx, (pct, color) ->
          val normH = (pct.coerceIn(0f, 100f) / 100f) * chartH * animFactor
          val displayH = if (pct > 0f) normH.coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
          val x = startX + bIdx * (barW + gap)
          val y = topPad + chartH - displayH
          drawRoundRect(
            color = if (pct > 0f) color else gridColor.copy(alpha = 0.5f),
            topLeft = Offset(x, y),
            size = Size(barW, displayH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
          )
        }

        val shortName =
          if (item.subject.length > 7) item.subject.take(6) + "…" else item.subject
        val labelMeasured = textMeasurer.measure(shortName, axisStyle)
        drawText(
          textLayoutResult = labelMeasured,
          topLeft =
            Offset(
              x = (groupLeft + (groupW - labelMeasured.size.width) / 2f),
              y = topPad + chartH + 6.dp.toPx(),
            ),
        )
      }
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ChartLegendDot(color = quizBarColor, label = "Quiz Avg %")
      ChartLegendDot(color = cardBarColor, label = "Cards Mastered %")
      ChartLegendDot(color = bankBarColor, label = "Bank Accuracy %")
    }
  }
}

@Composable
private fun ActivityAndMasteryRingPanel(
  profile: UserProfile?,
  decks: List<FlashcardDeck>,
  quizResults: List<QuizResult>,
  questionBank: List<QuizBankQuestion>,
) {
  val totalCards = decks.sumOf { it.cardCount.toInt() }
  val masteredCards = decks.sumOf { it.masteredCount.toInt() }
  val masteredBank = questionBank.count { it.timesAnswered > 0L && it.timesCorrect * 2L >= it.timesAnswered }
  val learningBank = questionBank.count { it.timesAnswered > 0L && it.timesCorrect * 2L < it.timesAnswered }
  val unseenBank = questionBank.count { it.timesAnswered == 0L }
  val learningCards = (totalCards - masteredCards).coerceAtLeast(0)

  val masteredTotal = masteredCards + masteredBank
  val learningTotal = learningCards + learningBank
  val unseenTotal = unseenBank
  val grandTotal = (masteredTotal + learningTotal + unseenTotal).coerceAtLeast(1)
  val overallMasteryPct = ((masteredTotal * 100f) / grandTotal.toFloat()).roundToInt()

  val animSweep by animateFloatAsState(
    targetValue = 1f,
    animationSpec = tween(durationMillis = 600),
    label = "ring_anim",
  )

  val masteredColor = MaterialTheme.colorScheme.secondary
  val learningColor = MaterialTheme.colorScheme.primary
  val unseenColor = MaterialTheme.colorScheme.tertiary

  Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    // Mastery Donut Chart + Legend
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Box(
        modifier = Modifier.size(116.dp).testTag("mastery_donut_chart"),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
          val stroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Butt)
          val segments =
            listOf(
              masteredTotal to masteredColor,
              learningTotal to learningColor,
              unseenTotal to unseenColor,
            )
          if (masteredTotal + learningTotal + unseenTotal == 0) {
            drawArc(
              color = unseenColor.copy(alpha = 0.25f),
              startAngle = 0f,
              sweepAngle = 360f,
              useCenter = false,
              style = stroke,
            )
          } else {
            var startAngle = -90f
            segments.forEach { (count, color) ->
              if (count > 0) {
                val sweep = (count.toFloat() / grandTotal.toFloat()) * 360f * animSweep
                drawArc(
                  color = color,
                  startAngle = startAngle,
                  sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                  useCenter = false,
                  style = stroke,
                )
                startAngle += sweep
              }
            }
          }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = "$overallMasteryPct%",
            style = MaterialTheme.typography.titleLarge,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Mastered",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        MasteryLegendRow(color = masteredColor, label = "Mastered", count = masteredTotal)
        MasteryLegendRow(color = learningColor, label = "In Progress", count = learningTotal)
        MasteryLegendRow(color = unseenColor, label = "New / Unreviewed", count = unseenTotal)
        Text(
          text = "${quizResults.size} quizzes · ${profile?.totalStudyMinutes ?: 0}m studied",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = MonoFontFamily,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Question Bank Difficulty Tier Accuracy Breakdown
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = "Accuracy by Difficulty Tier (Question Bank)",
        style = MaterialTheme.typography.titleSmall,
      )
      val tiers =
        listOf(
          1 to "Level 1 · Foundation",
          2 to "Level 2 · Core",
          3 to "Level 3 · Challenge",
        )
      tiers.forEach { (tier, title) ->
        val tierQs = questionBank.filter { it.difficulty.toInt() == tier }
        val answered = tierQs.sumOf { it.timesAnswered.toInt() }
        val correct = tierQs.sumOf { it.timesCorrect.toInt() }
        val ratio = if (answered > 0) correct.toFloat() / answered.toFloat() else 0f
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(title, style = MaterialTheme.typography.labelMedium)
            Text(
              text =
                if (answered == 0) "${tierQs.size} saved · not attempted"
                else "${(ratio * 100).roundToInt()}% ($correct/$answered)",
              style = MaterialTheme.typography.labelSmall,
              fontFamily = MonoFontFamily,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
          LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
            color =
              when (tier) {
                1 -> MaterialTheme.colorScheme.secondary
                3 -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.primary
              },
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun MasteryLegendRow(color: Color, label: String, count: Int) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    ChartLegendDot(color = color, label = label)
    Text(
      text = "$count",
      style = MaterialTheme.typography.labelMedium,
      fontFamily = MonoFontFamily,
    )
  }
}

@Composable
private fun EmptyAnalyticsPlaceholder(title: String, subtitle: String) {
  Box(
    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        Icons.Filled.BarChart,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.size(36.dp),
      )
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.QuizBankQuestion
import com.example.ui.state.ActiveQuizSession
import com.example.ui.state.AsyncState
import com.example.ui.theme.MonoFontFamily

/**
 * Reusable Adaptive Quiz UI Component backed by Firestore's Question Bank and live
 * difficulty/weak-topic adaptation. Evaluates answers immediately with instant feedback,
 * explanation, difficulty adaptation notice, and AI Tutor escalation.
 */
@Composable
fun AdaptiveQuizComponent(
  sessionState: AsyncState<ActiveQuizSession>,
  subjectLabel: String,
  onSelectOption: (Int) -> Unit,
  onAdvanceQuiz: () -> Unit,
  onResetQuiz: () -> Unit,
  onAskTutorAboutQuestion: (QuizBankQuestion, selectedIndex: Int) -> Unit,
  onAskTutorAboutWeakTopics: (subject: String, weakTopics: List<String>) -> Unit,
  modifier: Modifier = Modifier,
) {
  when (sessionState) {
    AsyncState.Idle -> Unit
    AsyncState.Loading -> {
      Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          CircularProgressIndicator()
          Text(
            text = "Loading adaptive $subjectLabel quiz...",
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = "Pulling questions from your database bank and calibrating difficulty.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    is AsyncState.Error -> {
      BackHandler { onResetQuiz() }
      Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Card(shape = MaterialTheme.shapes.large) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text("Could not load adaptive quiz", style = MaterialTheme.typography.titleLarge)
            Text(sessionState.message, style = MaterialTheme.typography.bodyMedium)
            Button(
              onClick = onResetQuiz,
              modifier = Modifier.testTag("quiz_error_back_button"),
            ) {
              Text("Back to Quiz Setup")
            }
          }
        }
      }
    }
    is AsyncState.Success -> {
      val session = sessionState.data
      BackHandler { onResetQuiz() }
      if (session.isFinished) {
        AdaptiveQuizSummaryView(
          session = session,
          onDone = onResetQuiz,
          onAskTutor = { onAskTutorAboutWeakTopics(session.subject, session.missedSubtopics) },
          modifier = modifier,
        )
      } else {
        AdaptiveQuizRunner(
          session = session,
          onSelectOption = onSelectOption,
          onAdvanceQuiz = onAdvanceQuiz,
          onAskTutorAboutQuestion = onAskTutorAboutQuestion,
          modifier = modifier,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdaptiveQuizRunner(
  session: ActiveQuizSession,
  onSelectOption: (Int) -> Unit,
  onAdvanceQuiz: () -> Unit,
  onAskTutorAboutQuestion: (QuizBankQuestion, selectedIndex: Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val question = session.presentedQuestions.getOrNull(session.currentIndex) ?: return
  val total = session.targetCount.coerceAtLeast(session.presentedQuestions.size)
  val letters = listOf("A", "B", "C", "D")
  val selected = session.selectedOptionIndex
  val isAnswered = selected != null
  val isCorrectSelection = selected != null && selected == question.correctIndex.toInt()

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // HUD: Subject, Question Index, Source Badge, Progress Bar
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Storage,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "${session.subject} · ${session.sourceLabel}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
          )
        }
        Text(
          text = "${session.currentIndex + 1} / $total",
          style = MaterialTheme.typography.labelLarge,
          fontFamily = MonoFontFamily,
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      LinearProgressIndicator(
        progress = { (session.currentIndex + 1).toFloat() / total.toFloat() },
        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
      )
      Spacer(modifier = Modifier.height(10.dp))

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        DifficultyPill(difficulty = question.difficulty.toInt())

        if (session.currentStreak >= 1) {
          Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            shape = RoundedCornerShape(8.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.LocalFireDepartment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "${session.currentStreak} streak",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
              )
            }
          }
        }

        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(8.dp),
        ) {
          val historyLabel =
            if (question.timesAnswered == 0L) "New in Bank"
            else "Bank Mastery: ${question.timesCorrect}/${question.timesAnswered}"
          Text(
            text = historyLabel,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
    }

    // Question Prompt Card
    item {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = question.subtopic,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.tertiary,
          )
          Text(
            text = question.question,
            style = MaterialTheme.typography.titleLarge,
          )
        }
      }
    }

    // Multiple-choice Options with Immediate Evaluation Styling
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        question.options.forEachIndexed { idx, option ->
          val isCorrectOption = idx == question.correctIndex.toInt()
          val isChosen = idx == selected

          val containerColor =
            when {
              !isAnswered -> MaterialTheme.colorScheme.surface
              isCorrectOption -> MaterialTheme.colorScheme.secondaryContainer
              isChosen -> MaterialTheme.colorScheme.errorContainer
              else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
          val borderColor =
            when {
              !isAnswered -> MaterialTheme.colorScheme.outlineVariant
              isCorrectOption -> MaterialTheme.colorScheme.secondary
              isChosen -> MaterialTheme.colorScheme.error
              else -> MaterialTheme.colorScheme.outlineVariant
            }

          Surface(
            shape = MaterialTheme.shapes.medium,
            color = containerColor,
            border = BorderStroke(1.5.dp, borderColor),
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(MaterialTheme.shapes.medium)
                .clickable(enabled = !isAnswered) { onSelectOption(idx) }
                .testTag("quiz_option_$idx"),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(30.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = letters.getOrElse(idx) { "${idx + 1}" },
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFontFamily,
                  )
                }
              }
              Text(
                text = option,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
              )
              if (isAnswered && isCorrectOption) {
                Icon(
                  Icons.Filled.CheckCircle,
                  contentDescription = "Correct option",
                  tint = MaterialTheme.colorScheme.secondary,
                )
              } else if (isAnswered && isChosen) {
                Icon(
                  Icons.Filled.Close,
                  contentDescription = "Incorrect choice",
                  tint = MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      }
    }

    // Immediate Feedback & Adaptive Transition Card
    item {
      AnimatedVisibility(
        visible = isAnswered,
        enter = fadeIn() + expandVertically(),
      ) {
        if (selected != null) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
              shape = MaterialTheme.shapes.large,
              color =
                if (isCorrectSelection) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.errorContainer,
              modifier = Modifier.fillMaxWidth().testTag("quiz_feedback_card"),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector =
                      if (isCorrectSelection) Icons.Filled.CheckCircle else Icons.Filled.Close,
                    contentDescription = null,
                    tint =
                      if (isCorrectSelection) MaterialTheme.colorScheme.onSecondaryContainer
                      else MaterialTheme.colorScheme.onErrorContainer,
                  )
                  Text(
                    text = if (isCorrectSelection) "Correct! Well done." else "Not quite — review this concept",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color =
                      if (isCorrectSelection) MaterialTheme.colorScheme.onSecondaryContainer
                      else MaterialTheme.colorScheme.onErrorContainer,
                  )
                }

                Text(
                  text = question.explanation,
                  style = MaterialTheme.typography.bodyMedium,
                  color =
                    if (isCorrectSelection) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onErrorContainer,
                )

                if (session.adaptationNote.isNotBlank()) {
                  Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Icon(
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                      )
                      Text(
                        text = session.adaptationNote,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                    }
                  }
                }

                TextButton(
                  onClick = { onAskTutorAboutQuestion(question, selected) },
                  modifier = Modifier.testTag("quiz_ask_tutor_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Ask AI Tutor about this question")
                }
              }
            }

            Button(
              onClick = onAdvanceQuiz,
              modifier = Modifier.fillMaxWidth().height(52.dp).testTag("next_quiz_question_button"),
            ) {
              Text(
                if (session.presentedQuestions.size >= session.targetCount)
                  "Finish & Save Progress"
                else "Next Adaptive Question"
              )
              Spacer(modifier = Modifier.width(6.dp))
              Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DifficultyPill(difficulty: Int) {
  val (label, bg, fg) =
    when (difficulty) {
      1 ->
        Triple(
          "Level 1 · Foundation",
          MaterialTheme.colorScheme.secondaryContainer,
          MaterialTheme.colorScheme.onSecondaryContainer,
        )
      3 ->
        Triple(
          "Level 3 · Challenge",
          MaterialTheme.colorScheme.errorContainer,
          MaterialTheme.colorScheme.onErrorContainer,
        )
      else ->
        Triple(
          "Level 2 · Core",
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
  Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = fg,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdaptiveQuizSummaryView(
  session: ActiveQuizSession,
  onDone: () -> Unit,
  onAskTutor: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val correct = session.answeredCorrectly.count { it }
  val total = session.presentedQuestions.size.coerceAtLeast(1)
  val percent = (correct * 100) / total

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(24.dp).fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            Icons.Filled.Quiz,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier.size(36.dp),
          )
          Text(
            text = "$percent%",
            style = MaterialTheme.typography.displaySmall,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Text(
            text = "$correct out of $total correct · ${session.title}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Text(
            text = "Question mastery & score saved to Firestore.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
          )
        }
      }
    }

    item {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("Question-by-Question Evaluation", style = MaterialTheme.typography.titleMedium)
          session.presentedQuestions.forEachIndexed { idx, q ->
            val wasRight = session.answeredCorrectly.getOrNull(idx) == true
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = if (wasRight) Icons.Filled.CheckCircle else Icons.Filled.Close,
                contentDescription = if (wasRight) "Correct" else "Incorrect",
                tint =
                  if (wasRight) MaterialTheme.colorScheme.secondary
                  else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(q.question, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                Text(
                  text = "${q.subtopic} · Tier ${q.difficulty}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    if (session.missedSubtopics.isNotEmpty()) {
      item {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text("Subtopics to Reinforce", style = MaterialTheme.typography.titleMedium)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              session.missedSubtopics.forEach { sub ->
                Surface(
                  color = MaterialTheme.colorScheme.tertiaryContainer,
                  shape = RoundedCornerShape(8.dp),
                ) {
                  Text(
                    text = sub,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }
            Button(
              onClick = onAskTutor,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Filled.Psychology, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Ask AI Tutor to Explain These")
            }
          }
        }
      }
    }

    item {
      OutlinedButton(
        onClick = onDone,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("take_another_quiz_button"),
      ) {
        Text("Take Another Adaptive Quiz")
      }
    }
  }
}

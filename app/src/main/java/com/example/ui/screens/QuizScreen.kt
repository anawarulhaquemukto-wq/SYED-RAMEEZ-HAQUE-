package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.QuizBankQuestion
import com.example.model.SubjectProgressSummary
import com.example.ui.components.AdaptiveQuizComponent
import com.example.ui.components.ThemeToggleIconButton
import com.example.ui.state.ActiveQuizSession
import com.example.ui.state.AsyncState
import com.example.ui.state.UiState
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizScreen(
  subjects: List<String>,
  subjectSummaries: List<SubjectProgressSummary>,
  questionBankState: UiState<List<QuizBankQuestion>>,
  quizSessionState: AsyncState<ActiveQuizSession>,
  preselectedSubject: String?,
  preselectedTopic: String?,
  isDarkTheme: Boolean = false,
  onToggleTheme: () -> Unit = {},
  onStartQuiz: (subject: String, topic: String, questionCount: Int, focusWeak: Boolean, replenishWithAi: Boolean) -> Unit,
  onAddCustomQuestion: (subject: String, topic: String, subtopic: String, question: String, options: List<String>, correctIndex: Int, explanation: String, difficulty: Int) -> Unit,
  onSelectOption: (Int) -> Unit,
  onAdvanceQuiz: () -> Unit,
  onResetQuiz: () -> Unit,
  onAskTutorAboutQuestion: (QuizBankQuestion, selectedIndex: Int) -> Unit,
  onAskTutorAboutWeakTopics: (subject: String, weakTopics: List<String>) -> Unit,
  modifier: Modifier = Modifier,
) {
  val cleanSubjects = subjects.ifEmpty { listOf("Biology", "Mathematics", "History") }
  var selectedSubject by remember(preselectedSubject, cleanSubjects) {
    mutableStateOf(
      preselectedSubject?.takeIf { it.isNotBlank() } ?: cleanSubjects.first()
    )
  }
  var topic by remember(preselectedTopic) {
    mutableStateOf(preselectedTopic.orEmpty())
  }
  var questionCount by remember { mutableIntStateOf(5) }
  var focusWeakAreas by remember { mutableStateOf(true) }
  var replenishWithAi by remember { mutableStateOf(false) }
  var showAddQuestionDialog by remember { mutableStateOf(false) }

  val activeSummary =
    subjectSummaries.firstOrNull { it.subject.equals(selectedSubject, ignoreCase = true) }
  val bankQuestions = (questionBankState as? UiState.Success)?.data.orEmpty()
  val subjectBankQuestions =
    remember(bankQuestions, selectedSubject) {
      bankQuestions.filter { it.subject.equals(selectedSubject, ignoreCase = true) }
    }
  val missedOrNewCount =
    remember(subjectBankQuestions) {
      subjectBankQuestions.count { it.timesAnswered == 0L || it.timesCorrect < it.timesAnswered }
    }

  if (quizSessionState !is AsyncState.Idle) {
    AdaptiveQuizComponent(
      sessionState = quizSessionState,
      subjectLabel = selectedSubject,
      onSelectOption = onSelectOption,
      onAdvanceQuiz = onAdvanceQuiz,
      onResetQuiz = onResetQuiz,
      onAskTutorAboutQuestion = onAskTutorAboutQuestion,
      onAskTutorAboutWeakTopics = onAskTutorAboutWeakTopics,
      modifier = modifier,
    )
    return
  }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text("Adaptive Quiz Studio", style = MaterialTheme.typography.headlineMedium)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Pulls questions from your Firestore bank, adapts difficulty to your answers, and gives instant feedback.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        ThemeToggleIconButton(
          isDarkTheme = isDarkTheme,
          onToggle = onToggleTheme,
        )
      }
    }

    item {
      Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Filled.Storage,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Column {
              Text(
                text = "$selectedSubject Question Bank",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
              Text(
                text =
                  if (subjectBankQuestions.isEmpty())
                    "0 saved questions yet — starting will auto-populate the bank."
                  else
                    "${subjectBankQuestions.size} questions stored · $missedOrNewCount new or missed",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
              )
            }
          }
          OutlinedButton(
            onClick = { showAddQuestionDialog = true },
            modifier = Modifier.testTag("add_bank_question_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add")
          }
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
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text("Choose Subject", style = MaterialTheme.typography.titleMedium)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            cleanSubjects.forEach { subj ->
              FilterChip(
                selected = selectedSubject == subj,
                onClick = { selectedSubject = subj },
                label = { Text(subj) },
              )
            }
          }

          OutlinedTextField(
            value = topic,
            onValueChange = { topic = it },
            label = { Text("Topic (e.g., Photosynthesis, Derivatives)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("quiz_topic_input"),
          )

          if (activeSummary != null && activeSummary.weakTopics.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "Detected Weak Topics in $selectedSubject",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.tertiary,
              )
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                activeSummary.weakTopics.forEach { weak ->
                  FilterChip(
                    selected = topic.equals(weak, ignoreCase = true),
                    onClick = { topic = weak },
                    label = { Text(weak) },
                  )
                }
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Prioritize Weak Areas", style = MaterialTheme.typography.titleSmall)
              Text(
                "Weight database selection toward subtopics you missed previously",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = focusWeakAreas,
              onCheckedChange = { focusWeakAreas = it },
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Add Fresh AI Questions to Bank", style = MaterialTheme.typography.titleSmall)
              Text(
                "Generate new tiered questions into Firestore before starting",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = replenishWithAi,
              onCheckedChange = { replenishWithAi = it },
              modifier = Modifier.testTag("replenish_bank_switch"),
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Question Count", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(3, 5, 8).forEach { count ->
                FilterChip(
                  selected = questionCount == count,
                  onClick = { questionCount = count },
                  label = { Text("$count Questions") },
                )
              }
            }
          }

          Button(
            onClick = {
              val effectiveTopic = topic.trim().ifBlank { "$selectedSubject Core Concepts" }
              onStartQuiz(selectedSubject, effectiveTopic, questionCount, focusWeakAreas, replenishWithAi)
            },
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("start_quiz_button"),
          ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              if (subjectBankQuestions.size >= questionCount && !replenishWithAi)
                "Start Quiz from Question Bank"
              else "Start Adaptive Quiz"
            )
          }
        }
      }
    }
  }

  if (showAddQuestionDialog) {
    AddQuizQuestionDialog(
      defaultSubject = selectedSubject,
      defaultTopic = topic.ifBlank { "$selectedSubject Core Concepts" },
      onDismiss = { showAddQuestionDialog = false },
      onConfirm = { subj, t, sub, q, opts, correctIdx, exp, diff ->
        onAddCustomQuestion(subj, t, sub, q, opts, correctIdx, exp, diff)
        showAddQuestionDialog = false
      },
    )
  }
}

@Composable
private fun AddQuizQuestionDialog(
  defaultSubject: String,
  defaultTopic: String,
  onDismiss: () -> Unit,
  onConfirm: (
    subject: String,
    topic: String,
    subtopic: String,
    question: String,
    options: List<String>,
    correctIndex: Int,
    explanation: String,
    difficulty: Int,
  ) -> Unit,
) {
  var subject by remember { mutableStateOf(defaultSubject) }
  var topic by remember { mutableStateOf(defaultTopic) }
  var subtopic by remember { mutableStateOf("") }
  var questionText by remember { mutableStateOf("") }
  var optA by remember { mutableStateOf("") }
  var optB by remember { mutableStateOf("") }
  var optC by remember { mutableStateOf("") }
  var optD by remember { mutableStateOf("") }
  var correctIdx by remember { mutableIntStateOf(0) }
  var explanation by remember { mutableStateOf("") }
  var difficulty by remember { mutableIntStateOf(2) }

  val optionsList = listOf(optA, optB, optC, optD).map { it.trim() }.filter { it.isNotBlank() }
  val canSave =
    subject.isNotBlank() &&
      topic.isNotBlank() &&
      questionText.trim().length >= 3 &&
      optionsList.size >= 2 &&
      explanation.isNotBlank()

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Question to Bank") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true)
        OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("Topic") }, singleLine = true)
        OutlinedTextField(value = subtopic, onValueChange = { subtopic = it }, label = { Text("Subtopic (optional)") }, singleLine = true)
        OutlinedTextField(value = questionText, onValueChange = { questionText = it }, label = { Text("Question") })

        Text("Options (select the correct answer)", style = MaterialTheme.typography.labelLarge)
        listOf(
          Triple(0, "Option A", optA to { v: String -> optA = v }),
          Triple(1, "Option B", optB to { v: String -> optB = v }),
          Triple(2, "Option C (optional)", optC to { v: String -> optC = v }),
          Triple(3, "Option D (optional)", optD to { v: String -> optD = v }),
        ).forEach { (idx, label, pair) ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
              selected = correctIdx == idx,
              onClick = { correctIdx = idx },
            )
            OutlinedTextField(
              value = pair.first,
              onValueChange = pair.second,
              label = { Text(label) },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
        }

        OutlinedTextField(
          value = explanation,
          onValueChange = { explanation = it },
          label = { Text("Immediate Feedback Explanation") },
        )

        Text("Difficulty Tier", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(1 to "L1 Base", 2 to "L2 Core", 3 to "L3 Hard").forEach { (lvl, lbl) ->
            FilterChip(
              selected = difficulty == lvl,
              onClick = { difficulty = lvl },
              label = { Text(lbl) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onConfirm(
            subject,
            topic,
            subtopic.ifBlank { topic },
            questionText,
            optionsList,
            correctIdx.coerceIn(0, (optionsList.size - 1).coerceAtLeast(0)),
            explanation,
            difficulty,
          )
        },
        enabled = canSave,
        modifier = Modifier.testTag("save_bank_question_button"),
      ) {
        Text("Save to Bank")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.GroupQuizChallenge
import com.example.model.GroupQuizResponse
import com.example.model.StudySession
import com.example.ui.state.UiState
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupQuizChallengeTab(
  currentUserId: String,
  session: StudySession,
  challengesState: UiState<List<GroupQuizChallenge>>,
  responsesState: UiState<List<GroupQuizResponse>>,
  isGeneratingQuiz: Boolean,
  onGenerateAiChallenge: (topic: String) -> Unit,
  onPostManualChallenge: (
    topic: String,
    question: String,
    options: List<String>,
    correctIndex: Int,
    explanation: String,
    difficulty: Int,
  ) -> Unit,
  onSubmitAnswer: (GroupQuizChallenge, Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showAiDialog by remember { mutableStateOf(false) }
  var showManualDialog by remember { mutableStateOf(false) }

  val isActive = session.status == "active"
  val challenges = (challengesState as? UiState.Success)?.data.orEmpty()
  val responses = (responsesState as? UiState.Success)?.data.orEmpty()
  val responsesByChallenge = remember(responses) { responses.groupBy { it.challengeId } }

  // Live scoreboard across all responses in this study session
  val leaderboard =
    remember(responses, session.memberNames) {
      val grouped = responses.groupBy { it.responderId }
      val entries =
        grouped.values.map { list ->
          val name = list.firstOrNull()?.responderName ?: "Student"
          val correct = list.count { it.isCorrect }
          Triple(name, correct, list.size)
        }
      entries.sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenBy { it.third })
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Action Bar
    if (isActive) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { showAiDialog = true },
            enabled = !isGeneratingQuiz,
            modifier = Modifier.weight(1f).testTag("generate_group_quiz_button"),
          ) {
            if (isGeneratingQuiz) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Generating...")
            } else {
              Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("AI Challenge")
            }
          }
          OutlinedButton(
            onClick = { showManualDialog = true },
            modifier = Modifier.weight(1f).testTag("add_group_quiz_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add Question")
          }
        }
      }
    }

    // Live Group Scoreboard
    if (leaderboard.isNotEmpty() || challenges.isNotEmpty()) {
      item {
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.EmojiEvents,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Live Group Scoreboard (${challenges.size} challenges)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
            if (leaderboard.isEmpty()) {
              Text(
                text = "Answer any challenge below to post your score for the group!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                leaderboard.forEach { (name, correct, total) ->
                  Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                  ) {
                    Text(
                      text = "$name · $correct/$total",
                      style = MaterialTheme.typography.labelMedium,
                      fontFamily = MonoFontFamily,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    when (challengesState) {
      UiState.Loading -> {
        item {
          Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
      }
      is UiState.Error -> {
        item {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = challengesState.message,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
      }
      is UiState.Success -> {
        if (challenges.isEmpty()) {
          item {
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Quiz,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.size(38.dp),
                )
                Text("No quiz challenges yet", style = MaterialTheme.typography.titleMedium)
                Text(
                  text =
                    "Tap AI Challenge to generate 3 ${session.subject} questions for the group, or add your own challenge question.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        } else {
          items(challenges, key = { it.id }) { challenge ->
            val challengeResponses = responsesByChallenge[challenge.id].orEmpty()
            val myResponse = challengeResponses.firstOrNull { it.responderId == currentUserId }
            GroupChallengeQuestionCard(
              challenge = challenge,
              myResponse = myResponse,
              allResponses = challengeResponses,
              isRoomActive = isActive,
              onSelectOption = { idx -> onSubmitAnswer(challenge, idx) },
            )
          }
        }
      }
    }
  }

  if (showAiDialog) {
    GenerateGroupQuizDialog(
      defaultTopic = session.focusGoal.ifBlank { session.title },
      subject = session.subject,
      onDismiss = { showAiDialog = false },
      onConfirm = { topic ->
        onGenerateAiChallenge(topic)
        showAiDialog = false
      },
    )
  }

  if (showManualDialog) {
    AddGroupQuizQuestionDialog(
      defaultTopic = session.focusGoal.ifBlank { session.subject },
      onDismiss = { showManualDialog = false },
      onConfirm = { topic, question, options, correctIdx, explanation, difficulty ->
        onPostManualChallenge(topic, question, options, correctIdx, explanation, difficulty)
        showManualDialog = false
      },
    )
  }
}

@Composable
private fun GroupChallengeQuestionCard(
  challenge: GroupQuizChallenge,
  myResponse: GroupQuizResponse?,
  allResponses: List<GroupQuizResponse>,
  isRoomActive: Boolean,
  onSelectOption: (Int) -> Unit,
) {
  val hasAnswered = myResponse != null
  val difficultyLabel =
    when (challenge.difficulty.toInt()) {
      1 -> "Foundation"
      3 -> "Challenge"
      else -> "Core"
    }

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier.fillMaxWidth().testTag("group_challenge_card_${challenge.id}"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.primaryContainer,
        ) {
          Text(
            text = "${challenge.topic} · $difficultyLabel",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        Text(
          text = "By ${challenge.authorName}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Text(
        text = challenge.question,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Medium,
      )

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        challenge.options.forEachIndexed { idx, optionText ->
          val isCorrectOption = idx.toLong() == challenge.correctIndex
          val isMyPick = myResponse?.selectedIndex?.toInt() == idx
          val optionCount = allResponses.count { it.selectedIndex.toInt() == idx }

          val containerColor =
            when {
              !hasAnswered -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
              isCorrectOption -> MaterialTheme.colorScheme.secondaryContainer
              isMyPick -> MaterialTheme.colorScheme.errorContainer
              else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            }
          val border =
            when {
              hasAnswered && isCorrectOption -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
              hasAnswered && isMyPick -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.error)
              else -> null
            }

          Surface(
            onClick = { if (!hasAnswered && isRoomActive) onSelectOption(idx) },
            enabled = !hasAnswered && isRoomActive,
            shape = MaterialTheme.shapes.medium,
            color = containerColor,
            border = border,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("group_challenge_option_${challenge.id}_$idx"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "${'A' + idx}.",
                style = MaterialTheme.typography.labelLarge,
                fontFamily = MonoFontFamily,
              )
              Text(
                text = optionText,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
              )
              if (hasAnswered) {
                if (optionCount > 0) {
                  Text(
                    text = "$optionCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (isCorrectOption) {
                  Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Correct option",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                  )
                } else if (isMyPick) {
                  Icon(
                    imageVector = Icons.Filled.Cancel,
                    contentDescription = "Your incorrect selection",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }

      if (hasAnswered) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color =
            if (myResponse?.isCorrect == true)
              MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = if (myResponse?.isCorrect == true) "Correct!" else "Not quite — review together",
              style = MaterialTheme.typography.labelLarge,
              color =
                if (myResponse?.isCorrect == true) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.error,
            )
            Text(
              text = challenge.explanation,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      if (allResponses.isNotEmpty()) {
        val correctTotal = allResponses.count { it.isCorrect }
        val summaryNames =
          allResponses.joinToString(" · ") { resp ->
            "${resp.responderName} ${if (resp.isCorrect) "✓" else "✗"}"
          }
        Text(
          text = "${allResponses.size} answered ($correctTotal correct): $summaryNames",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun GenerateGroupQuizDialog(
  defaultTopic: String,
  subject: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var topic by remember { mutableStateOf(defaultTopic) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Generate AI Group Quiz") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Gemini will create 3 $subject challenge questions for everyone in this room to answer together.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = topic,
          onValueChange = { topic = it },
          label = { Text("Challenge Topic") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("ai_group_quiz_topic_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(topic.ifBlank { defaultTopic }) },
        modifier = Modifier.testTag("confirm_ai_group_quiz_button"),
      ) {
        Text("Generate 3 Questions")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun AddGroupQuizQuestionDialog(
  defaultTopic: String,
  onDismiss: () -> Unit,
  onConfirm: (
    topic: String,
    question: String,
    options: List<String>,
    correctIndex: Int,
    explanation: String,
    difficulty: Int,
  ) -> Unit,
) {
  var topic by remember { mutableStateOf(defaultTopic) }
  var question by remember { mutableStateOf("") }
  val options = remember { mutableStateListOf("", "", "", "") }
  var correctIndex by remember { mutableIntStateOf(0) }
  var explanation by remember { mutableStateOf("") }
  var difficulty by remember { mutableIntStateOf(2) }

  val filledOptions = options.map { it.trim() }.filter { it.isNotBlank() }
  val canSubmit = question.trim().length >= 3 && filledOptions.size >= 2

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Post Quiz Challenge") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = topic,
          onValueChange = { topic = it },
          label = { Text("Topic / Subtopic") },
          singleLine = true,
        )
        OutlinedTextField(
          value = question,
          onValueChange = { question = it },
          label = { Text("Challenge Question") },
        )
        Text("Options (tap radio for right answer)", style = MaterialTheme.typography.labelLarge)
        options.forEachIndexed { idx, value ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
              selected = correctIndex == idx,
              onClick = { correctIndex = idx },
            )
            OutlinedTextField(
              value = value,
              onValueChange = { options[idx] = it },
              label = { Text("Option ${'A' + idx}") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
        }
        OutlinedTextField(
          value = explanation,
          onValueChange = { explanation = it },
          label = { Text("Explanation (optional)") },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(1 to "Easy", 2 to "Core", 3 to "Hard").forEach { (level, label) ->
            FilterChip(
              selected = difficulty == level,
              onClick = { difficulty = level },
              label = { Text(label) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val nonBlankWithOldIdx =
            options.mapIndexedNotNull { i, s ->
              val t = s.trim()
              if (t.isBlank()) null else i to t
            }
          val mappedCorrect =
            nonBlankWithOldIdx.indexOfFirst { it.first == correctIndex }.let {
              if (it >= 0) it else 0
            }
          onConfirm(
            topic.ifBlank { defaultTopic },
            question,
            nonBlankWithOldIdx.map { it.second },
            mappedCorrect,
            explanation,
            difficulty,
          )
        },
        enabled = canSubmit,
        modifier = Modifier.testTag("confirm_manual_group_quiz_button"),
      ) {
        Text("Post")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.TutorMessage
import com.example.model.UserProfile
import com.example.ui.state.UiState
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

/**
 * Reusable chat-based UI component for the StudyPulse AI Tutor backed by the Firebase AI SDK.
 * Supports subject context filtering, personalized starter prompts, streaming responses,
 * markdown-formatted bubbles, response copying, quick follow-up chips, and error recovery.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiTutorChatComponent(
  profile: UserProfile?,
  subjectContext: String,
  messagesState: UiState<List<TutorMessage>>,
  streamingText: String?,
  tutorError: String?,
  onSelectSubjectContext: (String) -> Unit,
  onSendQuestion: (String) -> Unit,
  onClearError: () -> Unit = {},
  onRetryLastQuestion: (() -> Unit)? = null,
  initialDraft: String = "",
  showSubjectSelector: Boolean = true,
  modifier: Modifier = Modifier,
) {
  var input by rememberSaveable(initialDraft) { mutableStateOf(initialDraft) }
  val listState = rememberLazyListState()
  val messages = (messagesState as? UiState.Success)?.data.orEmpty()
  val subjects =
    remember(profile?.subjects, subjectContext) {
      (listOf("All Subjects") + profile?.subjects.orEmpty() + listOfNotNull(subjectContext.takeIf { it.isNotBlank() }))
        .distinct()
    }
  val isStreaming = streamingText != null

  LaunchedEffect(initialDraft) {
    if (initialDraft.isNotBlank()) {
      input = initialDraft
    }
  }

  LaunchedEffect(messages.size, streamingText) {
    val totalItems = messages.size + (if (streamingText != null) 1 else 0)
    if (totalItems > 0) {
      listState.animateScrollToItem(totalItems - 1)
    }
  }

  fun submitCurrentInput() {
    val trimmed = input.trim()
    if (trimmed.isNotBlank() && !isStreaming) {
      onSendQuestion(trimmed)
      input = ""
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    if (showSubjectSelector) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        subjects.forEach { subj ->
          FilterChip(
            selected = subjectContext.equals(subj, ignoreCase = true),
            onClick = { onSelectSubjectContext(subj) },
            label = { Text(subj) },
            modifier = Modifier.testTag("tutor_subject_chip_$subj"),
          )
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }

    when (messagesState) {
      UiState.Loading -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
      is UiState.Error -> {
        Box(
          modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.medium,
          ) {
            Text(
              text = messagesState.message,
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      }
      is UiState.Success -> {
        LazyColumn(
          state = listState,
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (messages.isEmpty() && streamingText == null) {
            item(key = "welcome_card") {
              AiTutorWelcomeCard(
                profile = profile,
                subjectContext = subjectContext,
                onSelectPrompt = { prompt ->
                  if (!isStreaming) onSendQuestion(prompt)
                },
              )
            }
          }

          items(messages, key = { it.id }) { msg ->
            AiTutorChatBubble(
              messageId = msg.id,
              text = msg.text,
              isUser = msg.role == "user",
              subjectTag = msg.subjectContext,
              isStreaming = false,
            )
          }

          if (streamingText != null) {
            item(key = "streaming_bubble") {
              AiTutorChatBubble(
                messageId = "streaming",
                text = streamingText.ifBlank { "Thinking through your progress..." },
                isUser = false,
                subjectTag = subjectContext,
                isStreaming = true,
              )
            }
          } else if (messages.lastOrNull()?.role == "model") {
            item(key = "followup_chips") {
              val followUps =
                listOf(
                  "Explain this more simply",
                  "Give me a concrete example",
                  "Quiz me with a practice question",
                )
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
              ) {
                followUps.forEachIndexed { idx, prompt ->
                  AssistChip(
                    onClick = { onSendQuestion(prompt) },
                    label = { Text(prompt, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("tutor_followup_chip_$idx"),
                  )
                }
              }
            }
          }
        }
      }
    }

    AnimatedVisibility(visible = !tutorError.isNullOrBlank()) {
      if (!tutorError.isNullOrBlank()) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = tutorError,
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (onRetryLastQuestion != null) {
                TextButton(
                  onClick = {
                    onClearError()
                    onRetryLastQuestion()
                  },
                  modifier = Modifier.testTag("tutor_retry_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Retry")
                }
              }
              IconButton(
                onClick = onClearError,
                modifier = Modifier.size(48.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = "Dismiss error",
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }
        }
      }
    }

    // Bottom Chat Input Composer
    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 2.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = input,
          onValueChange = { input = it },
          placeholder = {
            val focus = subjectContext.takeIf { it.isNotBlank() && it != "All Subjects" }
            Text(
              if (focus != null) "Ask about $focus..."
              else "Ask your AI tutor a question..."
            )
          },
          maxLines = 4,
          enabled = !isStreaming,
          shape = MaterialTheme.shapes.large,
          keyboardOptions =
            KeyboardOptions(
              capitalization = KeyboardCapitalization.Sentences,
              imeAction = ImeAction.Send,
            ),
          keyboardActions = KeyboardActions(onSend = { submitCurrentInput() }),
          modifier = Modifier.weight(1f).testTag("tutor_question_input"),
        )
        FilledIconButton(
          onClick = { submitCurrentInput() },
          enabled = input.isNotBlank() && !isStreaming,
          modifier = Modifier.size(48.dp).testTag("send_tutor_question_button"),
        ) {
          if (isStreaming) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = "Send question to AI tutor",
            )
          }
        }
      }
    }
  }
}

/**
 * Modal Bottom Sheet wrapper hosting [AiTutorChatComponent] so students can ask
 * the Firebase AI Tutor questions directly from Flashcards or other study screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiTutorChatBottomSheet(
  visible: Boolean,
  profile: UserProfile?,
  subjectContext: String,
  messagesState: UiState<List<TutorMessage>>,
  streamingText: String?,
  tutorError: String?,
  initialDraft: String = "",
  onSelectSubjectContext: (String) -> Unit,
  onSendQuestion: (String) -> Unit,
  onClearError: () -> Unit,
  onRetryLastQuestion: () -> Unit,
  onClearChat: () -> Unit,
  onDismiss: () -> Unit,
) {
  if (!visible) return

  BackHandler(enabled = true) { onDismiss() }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val messages = (messagesState as? UiState.Success)?.data.orEmpty()

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxHeight(0.92f),
  ) {
    Column(modifier = Modifier.fillMaxSize().imePadding()) {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
          ) {
            Image(
              painter = painterResource(id = R.drawable.img_ai_tutor_emblem),
              contentDescription = stringResource(R.string.cd_tutor_emblem),
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(38.dp).clip(CircleShape),
            )
            Column {
              Text(
                text = stringResource(R.string.ask_ai_tutor),
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text = "Context: ${subjectContext.ifBlank { "All Subjects" }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (messages.isNotEmpty()) {
              IconButton(onClick = onClearChat, modifier = Modifier.size(48.dp)) {
                Icon(
                  imageVector = Icons.Filled.DeleteSweep,
                  contentDescription = "Clear tutor conversation",
                )
              }
            }
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.size(48.dp).testTag("close_tutor_sheet_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.cd_close_tutor_sheet),
              )
            }
          }
        }
      }

      AiTutorChatComponent(
        profile = profile,
        subjectContext = subjectContext,
        messagesState = messagesState,
        streamingText = streamingText,
        tutorError = tutorError,
        onSelectSubjectContext = onSelectSubjectContext,
        onSendQuestion = onSendQuestion,
        onClearError = onClearError,
        onRetryLastQuestion = onRetryLastQuestion,
        initialDraft = initialDraft,
        showSubjectSelector = true,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun AiTutorWelcomeCard(
  profile: UserProfile?,
  subjectContext: String,
  onSelectPrompt: (String) -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          Icons.Filled.AutoAwesome,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.tertiary,
        )
        Text("Ask Anything About Your Studies", style = MaterialTheme.typography.titleMedium)
      }
      Text(
        text =
          "I use your ${profile?.gradeLevel ?: "class"} level, quiz scores, weak subtopics, and flashcard progress to give personalized answers.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      val activeSubject =
        subjectContext.takeIf { it.isNotBlank() && it != "All Subjects" }
          ?: (profile?.subjects?.firstOrNull() ?: "my next exam")
      val quickPrompts =
        listOf(
          "How should I study today based on my progress?",
          "Explain my weakest topic step-by-step",
          "Give me 3 practice questions right now",
          "Make a 25-minute study plan for $activeSubject",
        )
      quickPrompts.forEachIndexed { idx, prompt ->
        AssistChip(
          onClick = { onSelectPrompt(prompt) },
          label = { Text(prompt) },
          modifier = Modifier.testTag("tutor_starter_prompt_$idx"),
        )
      }
    }
  }
}

@Composable
private fun AiTutorChatBubble(
  messageId: String,
  text: String,
  isUser: Boolean,
  subjectTag: String,
  isStreaming: Boolean,
) {
  val clipboardManager = LocalClipboardManager.current
  var copiedRecently by remember { mutableStateOf(false) }

  LaunchedEffect(copiedRecently) {
    if (copiedRecently) {
      delay(1600L)
      copiedRecently = false
    }
  }

  val codeBackground =
    if (isUser) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
    else MaterialTheme.colorScheme.surfaceVariant
  val formattedText =
    remember(text, isUser, codeBackground) {
      formatTutorMarkdown(text = text, codeBackground = codeBackground)
    }

  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
  ) {
    if (!isUser) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(bottom = 4.dp, start = 4.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.AutoAwesome,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.tertiary,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text =
            if (subjectTag.isNotBlank()) "AI Tutor · $subjectTag" else "AI Tutor",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.secondary,
        )
      }
    }

    Surface(
      shape =
        RoundedCornerShape(
          topStart = 18.dp,
          topEnd = 18.dp,
          bottomStart = if (isUser) 18.dp else 4.dp,
          bottomEnd = if (isUser) 4.dp else 18.dp,
        ),
      color =
        if (isUser) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surface,
      tonalElevation = if (isUser) 0.dp else 1.dp,
      modifier = Modifier.widthIn(max = 540.dp),
    ) {
      Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(
          text = formattedText,
          style = MaterialTheme.typography.bodyMedium,
          color =
            if (isUser) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
        )
        if (isStreaming) {
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(12.dp),
              strokeWidth = 1.8.dp,
              color = MaterialTheme.colorScheme.secondary,
            )
            Text(
              text = "Streaming response...",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
        } else if (!isUser && text.isNotBlank()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = {
                clipboardManager.setText(AnnotatedString(text))
                copiedRecently = true
              },
              modifier = Modifier.size(48.dp).testTag("tutor_copy_button_$messageId"),
            ) {
              Icon(
                imageVector = if (copiedRecently) Icons.Filled.Check else Icons.Filled.ContentCopy,
                contentDescription = stringResource(R.string.cd_copy_message),
                tint =
                  if (copiedRecently) MaterialTheme.colorScheme.secondary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Lightweight inline Markdown formatter for AI tutor messages supporting
 * bullet prefixes (`- ` / `* `), `**bold**`, `*italic*`, and `` `code` ``.
 */
private fun formatTutorMarkdown(
  text: String,
  codeBackground: androidx.compose.ui.graphics.Color,
): AnnotatedString = buildAnnotatedString {
  val lines = text.lines()
  lines.forEachIndexed { lineIdx, rawLine ->
    val line =
      when {
        rawLine.startsWith("- ") -> "•  ${rawLine.removePrefix("- ")}"
        rawLine.startsWith("* ") -> "•  ${rawLine.removePrefix("* ")}"
        rawLine.startsWith("### ") -> "**${rawLine.removePrefix("### ")}**"
        rawLine.startsWith("## ") -> "**${rawLine.removePrefix("## ")}**"
        rawLine.startsWith("# ") -> "**${rawLine.removePrefix("# ")}**"
        else -> rawLine
      }
    var i = 0
    while (i < line.length) {
      when {
        line.startsWith("**", i) -> {
          val end = line.indexOf("**", i + 2)
          if (end != -1) {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
              append(line.substring(i + 2, end))
            }
            i = end + 2
          } else {
            append(line[i])
            i++
          }
        }
        line.startsWith("`", i) -> {
          val end = line.indexOf("`", i + 1)
          if (end != -1) {
            withStyle(
              SpanStyle(
                fontFamily = MonoFontFamily,
                background = codeBackground,
              )
            ) {
              append(" ${line.substring(i + 1, end)} ")
            }
            i = end + 1
          } else {
            append(line[i])
            i++
          }
        }
        line.startsWith("*", i) && !line.startsWith("**", i) -> {
          val end = line.indexOf("*", i + 1)
          if (end != -1 && end > i + 1) {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
              append(line.substring(i + 1, end))
            }
            i = end + 1
          } else {
            append(line[i])
            i++
          }
        }
        else -> {
          append(line[i])
          i++
        }
      }
    }
    if (lineIdx < lines.lastIndex) {
      append('\n')
    }
  }
}

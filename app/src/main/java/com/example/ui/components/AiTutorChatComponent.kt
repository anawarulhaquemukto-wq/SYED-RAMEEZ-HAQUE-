package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.TutorMessage
import com.example.model.UserProfile
import com.example.ui.state.UiState
import com.example.ui.theme.MonoFontFamily
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Reusable conversational chatbot UI for the StudyPulse AI Tutor backed by Firebase AI Logic.
 * Features bot avatar & live online/typing status, grouped chat bubbles with timestamps,
 * animated 3-dot typing indicator, smart contextual quick replies, copy actions, and stop control.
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
  onStopStreaming: (() -> Unit)? = null,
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
      (listOf("All Subjects") +
          profile?.subjects.orEmpty() +
          listOfNotNull(subjectContext.takeIf { it.isNotBlank() }))
        .distinct()
    }
  val isStreaming = streamingText != null

  LaunchedEffect(initialDraft) {
    if (initialDraft.isNotBlank()) {
      input = initialDraft
    }
  }

  LaunchedEffect(messages.size, streamingText) {
    val totalItems =
      if (messages.isEmpty() && streamingText == null) 1
      else messages.size + (if (streamingText != null) 1 else 0)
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
            label = { Text(subj, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (messages.isEmpty() && streamingText == null) {
            item(key = "welcome_chat_bubble") {
              AiTutorWelcomeBubble(
                profile = profile,
                subjectContext = subjectContext,
                onSelectPrompt = { prompt ->
                  if (!isStreaming) onSendQuestion(prompt)
                },
              )
            }
          }

          itemsIndexed(messages, key = { _, msg -> msg.id }) { index, msg ->
            val isUser = msg.role == "user"
            val prevSameSender = index > 0 && messages[index - 1].role == msg.role
            val nextSameSender =
              index < messages.lastIndex && messages[index + 1].role == msg.role
            val showBotAvatar = !isUser && !prevSameSender
            val showTimestamp = !nextSameSender || index == messages.lastIndex

            AiTutorChatBubble(
              messageId = msg.id,
              text = msg.text,
              isUser = isUser,
              subjectTag = msg.subjectContext,
              timestampLabel = if (showTimestamp) formatChatTime(msg.createdAt) else "",
              showBotHeader = showBotAvatar,
              isGroupedFollowUp = prevSameSender,
              isStreaming = false,
            )
          }

          if (streamingText != null) {
            item(key = "streaming_bubble") {
              val prevWasBot = messages.lastOrNull()?.role == "model"
              AiTutorChatBubble(
                messageId = "streaming",
                text = streamingText,
                isUser = false,
                subjectTag = subjectContext,
                timestampLabel = "",
                showBotHeader = !prevWasBot,
                isGroupedFollowUp = prevWasBot,
                isStreaming = true,
              )
            }
          }
        }
      }
    }

    // Smart Context-Aware Quick Replies above composer
    val lastModelMsg = if (!isStreaming) messages.lastOrNull()?.takeIf { it.role == "model" } else null
    if (lastModelMsg != null) {
      val quickReplies =
        remember(lastModelMsg.id, lastModelMsg.text) {
          buildContextualQuickReplies(lastModelMsg.text)
        }
      LazyRow(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        itemsIndexed(quickReplies) { idx, reply ->
          AssistChip(
            onClick = { onSendQuestion(reply.prompt) },
            label = {
              Text(
                text = reply.label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
              )
            },
            leadingIcon = {
              Icon(
                imageVector = reply.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
            },
            modifier = Modifier.testTag("tutor_followup_chip_$idx"),
          )
        }
      }
    }

    AnimatedVisibility(visible = !tutorError.isNullOrBlank()) {
      if (!tutorError.isNullOrBlank()) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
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

    // Modern Pill Chatbot Composer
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
              if (focus != null) "Message StudyPulse about $focus..."
              else "Message StudyPulse chatbot..."
            )
          },
          maxLines = 4,
          enabled = !isStreaming,
          shape = RoundedCornerShape(24.dp),
          keyboardOptions =
            KeyboardOptions(
              capitalization = KeyboardCapitalization.Sentences,
              imeAction = ImeAction.Send,
            ),
          keyboardActions = KeyboardActions(onSend = { submitCurrentInput() }),
          modifier = Modifier.weight(1f).testTag("tutor_question_input"),
        )
        if (isStreaming && onStopStreaming != null) {
          FilledIconButton(
            onClick = onStopStreaming,
            colors =
              IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
              ),
            modifier = Modifier.size(48.dp).testTag("stop_tutor_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Stop,
              contentDescription = stringResource(R.string.cd_stop_tutor_reply),
            )
          }
        } else {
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
                contentDescription = "Send message to AI chatbot",
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun TutorBotAvatar(
  size: Dp = 42.dp,
  isTyping: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val dotColor =
    if (isTyping) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
  Box(modifier = modifier.size(size)) {
    Image(
      painter = painterResource(id = R.drawable.img_ai_tutor_emblem),
      contentDescription = stringResource(R.string.cd_tutor_emblem),
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize().clip(CircleShape),
    )
    Box(
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .size((size * 0.28f).coerceAtLeast(9.dp))
          .clip(CircleShape)
          .background(dotColor)
          .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
    )
  }
}

/**
 * Modal Bottom Sheet wrapper hosting [AiTutorChatComponent] so students can chat with
 * the StudyPulse AI Chatbot directly from Flashcards or Quiz screens.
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
  onStopStreaming: (() -> Unit)? = null,
  onClearError: () -> Unit,
  onRetryLastQuestion: () -> Unit,
  onClearChat: () -> Unit,
  onDismiss: () -> Unit,
) {
  if (!visible) return

  BackHandler(enabled = true) { onDismiss() }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val messages = (messagesState as? UiState.Success)?.data.orEmpty()
  val isTyping = streamingText != null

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
            TutorBotAvatar(size = 40.dp, isTyping = isTyping)
            Column {
              Text(
                text = stringResource(R.string.tutor_bot_name),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  if (isTyping) stringResource(R.string.tutor_status_typing)
                  else "Online · ${subjectContext.ifBlank { "All Subjects" }}",
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (isTyping) MaterialTheme.colorScheme.tertiary
                  else MaterialTheme.colorScheme.secondary,
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (messages.isNotEmpty() || isTyping) {
              IconButton(onClick = onClearChat, modifier = Modifier.size(48.dp)) {
                Icon(
                  imageVector = Icons.Filled.AddComment,
                  contentDescription = stringResource(R.string.cd_new_tutor_chat),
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
        onStopStreaming = onStopStreaming,
        onClearError = onClearError,
        onRetryLastQuestion = onRetryLastQuestion,
        initialDraft = initialDraft,
        showSubjectSelector = true,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiTutorWelcomeBubble(
  profile: UserProfile?,
  subjectContext: String,
  onSelectPrompt: (String) -> Unit,
) {
  val firstName = profile?.displayName?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "there"
  val grade = profile?.gradeLevel ?: "your class"
  val activeSubject =
    subjectContext.takeIf { it.isNotBlank() && it != "All Subjects" }
      ?: (profile?.subjects?.firstOrNull() ?: "my next exam")

  Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Incoming greeting message from the chatbot
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.Bottom,
      modifier = Modifier.fillMaxWidth(),
    ) {
      TutorBotAvatar(size = 30.dp, isTyping = false)
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "StudyPulse Bot · Online",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.padding(start = 4.dp),
        )
        Surface(
          shape =
            RoundedCornerShape(
              topStart = 18.dp,
              topEnd = 18.dp,
              bottomStart = 4.dp,
              bottomEnd = 18.dp,
            ),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
          tonalElevation = 1.dp,
          modifier = Modifier.widthIn(max = 520.dp),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text =
                "Hey $firstName! I'm your $grade AI study chatbot. Ask me a doubt, paste a tricky problem, or tap a conversation starter below to chat.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Ready now",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // Conversational Starter Prompts
    Column(
      modifier = Modifier.fillMaxWidth().padding(start = 38.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Try saying…",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      val quickPrompts =
        listOf(
          "Hey! What should I study today based on my progress?",
          "Walk me through my weakest topic step-by-step",
          "Quiz me with one $activeSubject question right now",
          "Help me plan a quick 20-minute $activeSubject chat",
        )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        quickPrompts.forEachIndexed { idx, prompt ->
          AssistChip(
            onClick = { onSelectPrompt(prompt) },
            label = { Text(prompt, style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.testTag("tutor_starter_prompt_$idx"),
          )
        }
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
  timestampLabel: String,
  showBotHeader: Boolean,
  isGroupedFollowUp: Boolean,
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

  val bubbleShape =
    if (isUser) {
      RoundedCornerShape(
        topStart = 18.dp,
        topEnd = if (isGroupedFollowUp) 8.dp else 18.dp,
        bottomStart = 18.dp,
        bottomEnd = 4.dp,
      )
    } else {
      RoundedCornerShape(
        topStart = if (isGroupedFollowUp) 8.dp else 18.dp,
        topEnd = 18.dp,
        bottomStart = 4.dp,
        bottomEnd = 18.dp,
      )
    }

  Column(
    modifier = Modifier.fillMaxWidth().padding(top = if (isGroupedFollowUp) 0.dp else 4.dp),
    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
  ) {
    if (isUser) {
      Surface(
        shape = bubbleShape,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.widthIn(max = 500.dp).padding(start = 42.dp),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = formattedText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          if (timestampLabel.isNotBlank()) {
            Text(
              text = timestampLabel,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f),
              modifier = Modifier.align(Alignment.End),
            )
          }
        }
      }
    } else {
      Row(
        modifier = Modifier.fillMaxWidth().padding(end = 36.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        if (showBotHeader) {
          TutorBotAvatar(size = 30.dp, isTyping = isStreaming)
        } else {
          Spacer(modifier = Modifier.width(30.dp))
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          if (showBotHeader) {
            Text(
              text =
                if (subjectTag.isNotBlank() && subjectTag != "All Subjects")
                  "StudyPulse Bot · $subjectTag"
                else "StudyPulse Bot",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.padding(start = 4.dp),
            )
          }

          Surface(
            shape = bubbleShape,
            color = MaterialTheme.colorScheme.surface,
            border =
              BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
              ),
            tonalElevation = 1.dp,
            modifier = Modifier.widthIn(max = 520.dp),
          ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
              if (isStreaming && text.isBlank()) {
                TypingIndicatorDots(
                  modifier = Modifier.padding(vertical = 4.dp).testTag("tutor_typing_indicator")
                )
              } else {
                Text(
                  text = formattedText,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }

              if (isStreaming && text.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  TypingIndicatorDots()
                  Text(
                    text = stringResource(R.string.tutor_status_typing),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                  )
                }
              } else if (!isStreaming && text.isNotBlank()) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = timestampLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  IconButton(
                    onClick = {
                      clipboardManager.setText(AnnotatedString(text))
                      copiedRecently = true
                    },
                    modifier = Modifier.size(48.dp).testTag("tutor_copy_button_$messageId"),
                  ) {
                    Icon(
                      imageVector =
                        if (copiedRecently) Icons.Filled.Check else Icons.Filled.ContentCopy,
                      contentDescription = stringResource(R.string.cd_copy_message),
                      tint =
                        if (copiedRecently) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(17.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TypingIndicatorDots(modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "chatbot_typing_dots")
  val offsets =
    (0..2).map { index ->
      transition.animateFloat(
        initialValue = 0f,
        targetValue = -4f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 420, delayMillis = index * 120),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "typing_dot_$index",
      )
    }

  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    offsets.forEach { anim ->
      Box(
        modifier =
          Modifier.offset(y = anim.value.dp)
            .size(7.dp)
            .clip(CircleShape)
            .alpha(if (anim.value < -1f) 1f else 0.55f)
            .background(MaterialTheme.colorScheme.primary)
      )
    }
  }
}

private data class QuickChatReply(
  val label: String,
  val prompt: String,
  val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

private fun buildContextualQuickReplies(lastBotMessage: String): List<QuickChatReply> {
  val lower = lastBotMessage.lowercase()
  val looksLikeQuestion =
    lastBotMessage.contains("?") ||
      lower.contains("try solving") ||
      lower.contains("what do you think") ||
      lower.contains("practice question") ||
      lower.contains("which option")

  return if (looksLikeQuestion) {
    listOf(
      QuickChatReply("Give me a hint", "Give me a small hint without spoiling the answer.", Icons.Filled.Lightbulb),
      QuickChatReply("Show the answer", "Show me the full answer and walk me through why.", Icons.Filled.Check),
      QuickChatReply("Explain simpler", "Explain this concept much more simply.", Icons.Filled.AutoAwesome),
      QuickChatReply("Another question", "Ask me another quick practice question!", Icons.Filled.Quiz),
    )
  } else {
    listOf(
      QuickChatReply("Explain simpler", "Can you explain that in simpler terms?", Icons.Filled.AutoAwesome),
      QuickChatReply("Real-life example", "Give me a quick real-world example of this.", Icons.Filled.Lightbulb),
      QuickChatReply("Quiz me on this", "Quiz me with one quick question on what we just discussed!", Icons.Filled.Quiz),
      QuickChatReply("3-bullet recap", "Summarize that in 3 short bullet points.", Icons.Filled.Refresh),
    )
  }
}

private fun formatChatTime(timestamp: Timestamp?): String {
  if (timestamp == null) return ""
  return try {
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(timestamp.toDate())
  } catch (_: Exception) {
    ""
  }
}

/**
 * Lightweight inline Markdown formatter for AI chatbot messages supporting
 * bullet prefixes (`- ` / `* `), headings, `**bold**`, `*italic*`, and `` `code` ``.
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

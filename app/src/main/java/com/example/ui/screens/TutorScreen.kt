package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.TutorMessage
import com.example.model.UserProfile
import com.example.ui.components.AiTutorChatComponent
import com.example.ui.components.ThemeToggleIconButton
import com.example.ui.components.TutorBotAvatar
import com.example.ui.state.UiState

@Composable
fun TutorScreen(
  profile: UserProfile?,
  subjectContext: String,
  messagesState: UiState<List<TutorMessage>>,
  streamingText: String?,
  tutorError: String?,
  isDarkTheme: Boolean = false,
  onToggleTheme: () -> Unit = {},
  onSelectSubjectContext: (String) -> Unit,
  onSendQuestion: (String) -> Unit,
  onStopStreaming: () -> Unit = {},
  onClearError: () -> Unit,
  onRetryLastQuestion: () -> Unit,
  onClearChat: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val messages = (messagesState as? UiState.Success)?.data.orEmpty()
  val isTyping = streamingText != null

  Column(modifier = modifier.fillMaxSize()) {
    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 1.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          TutorBotAvatar(size = 44.dp, isTyping = isTyping)
          Column {
            Text(
              text = stringResource(R.string.tutor_bot_name),
              style = MaterialTheme.typography.titleLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                if (isTyping) stringResource(R.string.tutor_status_typing)
                else "Online · ${profile?.gradeLevel ?: "Class 1–12"} Study Buddy",
              style = MaterialTheme.typography.bodySmall,
              color =
                if (isTyping) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.secondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ThemeToggleIconButton(
            isDarkTheme = isDarkTheme,
            onToggle = onToggleTheme,
          )
          if (messages.isNotEmpty() || isTyping) {
            IconButton(
              onClick = onClearChat,
              modifier = Modifier.size(48.dp).testTag("clear_tutor_chat_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.AddComment,
                contentDescription = stringResource(R.string.cd_new_tutor_chat),
              )
            }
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
      showSubjectSelector = true,
      modifier = Modifier.weight(1f),
    )
  }
}

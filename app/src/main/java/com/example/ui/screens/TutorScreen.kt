package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.TutorMessage
import com.example.model.UserProfile
import com.example.ui.components.AiTutorChatComponent
import com.example.ui.components.ThemeToggleIconButton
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
  onClearError: () -> Unit,
  onRetryLastQuestion: () -> Unit,
  onClearChat: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val messages = (messagesState as? UiState.Success)?.data.orEmpty()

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
          Image(
            painter = painterResource(id = R.drawable.img_ai_tutor_emblem),
            contentDescription = stringResource(R.string.cd_tutor_emblem),
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(44.dp).clip(CircleShape),
          )
          Column {
            Text("AI Study Tutor", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "Aware of your ${profile?.gradeLevel ?: "class"}, subjects & progress",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.secondary,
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
          if (messages.isNotEmpty()) {
            IconButton(
              onClick = onClearChat,
              modifier = Modifier.size(48.dp).testTag("clear_tutor_chat_button"),
            ) {
              Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear tutor conversation")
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
      onClearError = onClearError,
      onRetryLastQuestion = onRetryLastQuestion,
      showSubjectSelector = true,
      modifier = Modifier.weight(1f),
    )
  }
}

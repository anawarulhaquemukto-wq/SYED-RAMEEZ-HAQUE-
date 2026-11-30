package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import java.util.Locale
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.GroupMessage
import com.example.model.GroupQuizChallenge
import com.example.model.GroupQuizResponse
import com.example.model.SharedFlashcard
import com.example.model.StudySession
import com.example.ui.components.GroupQuizChallengeTab
import com.example.ui.components.ThemeToggleIconButton
import com.example.ui.state.UiState
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

@Composable
fun GroupStudyScreen(
  currentUserId: String,
  subjects: List<String>,
  sessionsState: UiState<List<StudySession>>,
  activeSessionId: String?,
  activeSessionState: UiState<StudySession?>,
  groupMessagesState: UiState<List<GroupMessage>>,
  sharedCardsState: UiState<List<SharedFlashcard>>,
  groupQuizChallengesState: UiState<List<GroupQuizChallenge>>,
  groupQuizResponsesState: UiState<List<GroupQuizResponse>>,
  isGeneratingGroupQuiz: Boolean,
  isDarkTheme: Boolean = false,
  onToggleTheme: () -> Unit = {},
  onOpenSession: (String?) -> Unit,
  onCreateSession: (title: String, subject: String, goal: String, minutes: Long, deckTitle: String) -> Unit,
  onJoinSession: (code: String) -> Unit,
  onToggleTimer: (StudySession, Boolean) -> Unit,
  onSendMessage: (StudySession, String, String) -> Unit,
  onShareCard: (StudySession, String, String) -> Unit,
  onGenerateAiChallenge: (StudySession, String) -> Unit,
  onPostManualChallenge: (StudySession, String, String, List<String>, Int, String, Int) -> Unit,
  onSubmitChallengeAnswer: (StudySession, GroupQuizChallenge, Int) -> Unit,
  onEndSession: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showCreateDialog by remember { mutableStateOf(false) }
  var showJoinDialog by remember { mutableStateOf(false) }

  val activeSession = (activeSessionState as? UiState.Success)?.data
  if (!activeSessionId.isNullOrBlank() && activeSession != null) {
    BackHandler { onOpenSession(null) }
    LiveStudyRoomView(
      currentUserId = currentUserId,
      session = activeSession,
      messagesState = groupMessagesState,
      sharedCardsState = sharedCardsState,
      challengesState = groupQuizChallengesState,
      responsesState = groupQuizResponsesState,
      isGeneratingQuiz = isGeneratingGroupQuiz,
      isDarkTheme = isDarkTheme,
      onToggleTheme = onToggleTheme,
      onBack = { onOpenSession(null) },
      onToggleTimer = { start -> onToggleTimer(activeSession, start) },
      onSendMessage = { text, kind -> onSendMessage(activeSession, text, kind) },
      onShareCard = { front, back -> onShareCard(activeSession, front, back) },
      onGenerateAiChallenge = { topic -> onGenerateAiChallenge(activeSession, topic) },
      onPostManualChallenge = { topic, q, opts, correctIdx, exp, diff ->
        onPostManualChallenge(activeSession, topic, q, opts, correctIdx, exp, diff)
      },
      onSubmitChallengeAnswer = { challenge, idx ->
        onSubmitChallengeAnswer(activeSession, challenge, idx)
      },
      onEndSession = { onEndSession(activeSession.id) },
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
          Text("Study Groups", style = MaterialTheme.typography.headlineMedium)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Join collaborative sessions to share study notes, solve quiz challenges together, and run synchronized focus timers.",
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
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_group_study_banner),
          contentDescription = stringResource(R.string.cd_group_banner),
          contentScale = ContentScale.Crop,
          modifier =
            Modifier.fillMaxWidth()
              .height(150.dp)
              .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
        )
        Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { showCreateDialog = true },
            modifier = Modifier.weight(1f).testTag("create_group_session_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Create Room")
          }
          OutlinedButton(
            onClick = { showJoinDialog = true },
            modifier = Modifier.weight(1f).testTag("join_group_session_button"),
          ) {
            Icon(Icons.Filled.MeetingRoom, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Join Code")
          }
        }
      }
    }

    when (sessionsState) {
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
              text = sessionsState.message,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      }
      is UiState.Success -> {
        val sessions = sessionsState.data
        if (sessions.isEmpty()) {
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
                  Icons.Filled.Groups,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.size(42.dp),
                )
                Text(stringResource(R.string.empty_groups_title), style = MaterialTheme.typography.titleMedium)
                Text(
                  stringResource(R.string.empty_groups_subtitle),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        } else {
          item {
            Text("Your Study Sessions", style = MaterialTheme.typography.titleLarge)
          }
          items(sessions, key = { it.id }) { session ->
            Card(
              shape = MaterialTheme.shapes.large,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier =
                Modifier.fillMaxWidth()
                  .clip(MaterialTheme.shapes.large)
                  .clickable { onOpenSession(session.id) },
            ) {
              Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color =
                      if (session.status == "active") MaterialTheme.colorScheme.secondaryContainer
                      else MaterialTheme.colorScheme.surfaceVariant,
                  ) {
                    Text(
                      text = "${session.subject} · ${session.status.uppercase()}",
                      style = MaterialTheme.typography.labelMedium,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                  }
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                  ) {
                    Text(
                      text = session.joinCode,
                      style = MaterialTheme.typography.labelLarge,
                      fontFamily = MonoFontFamily,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                  }
                }
                Text(session.title, style = MaterialTheme.typography.titleLarge)
                if (session.focusGoal.isNotBlank()) {
                  Text(
                    session.focusGoal,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Text(
                  text = "${session.memberNames.size} participant(s) · Host: ${session.hostName}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }

  if (showCreateDialog) {
    CreateStudySessionDialog(
      subjects = subjects.ifEmpty { listOf("Biology", "Mathematics", "History") },
      onDismiss = { showCreateDialog = false },
      onConfirm = { title, subj, goal, mins, deck ->
        onCreateSession(title, subj, goal, mins, deck)
        showCreateDialog = false
      },
    )
  }

  if (showJoinDialog) {
    JoinSessionDialog(
      onDismiss = { showJoinDialog = false },
      onConfirm = { code ->
        onJoinSession(code)
        showJoinDialog = false
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveStudyRoomView(
  currentUserId: String,
  session: StudySession,
  messagesState: UiState<List<GroupMessage>>,
  sharedCardsState: UiState<List<SharedFlashcard>>,
  challengesState: UiState<List<GroupQuizChallenge>>,
  responsesState: UiState<List<GroupQuizResponse>>,
  isGeneratingQuiz: Boolean,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onBack: () -> Unit,
  onToggleTimer: (Boolean) -> Unit,
  onSendMessage: (String, String) -> Unit,
  onShareCard: (String, String) -> Unit,
  onGenerateAiChallenge: (String) -> Unit,
  onPostManualChallenge: (String, String, List<String>, Int, String, Int) -> Unit,
  onSubmitChallengeAnswer: (GroupQuizChallenge, Int) -> Unit,
  onEndSession: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  var messageText by remember { mutableStateOf("") }
  var composeKind by remember { mutableStateOf("note") }
  var messageFilter by remember { mutableStateOf("all") }
  var showShareCardDialog by remember { mutableStateOf(false) }
  val clipboardManager = LocalClipboardManager.current

  var remainingSeconds by remember(session.timerDurationMinutes, session.timerRunning, session.timerStartedAtMillis) {
    mutableLongStateOf(session.timerDurationMinutes * 60L)
  }

  LaunchedEffect(session.timerRunning, session.timerStartedAtMillis, session.timerDurationMinutes) {
    val totalSecs = session.timerDurationMinutes * 60L
    if (!session.timerRunning || session.timerStartedAtMillis <= 0L) {
      remainingSeconds = totalSecs
    } else {
      while (true) {
        val elapsed = (System.currentTimeMillis() - session.timerStartedAtMillis) / 1000L
        remainingSeconds = (totalSecs - elapsed).coerceAtLeast(0L)
        delay(1000L)
      }
    }
  }

  val mins = remainingSeconds / 60L
  val secs = remainingSeconds % 60L
  val formattedTimer = String.format(Locale.ROOT, "%02d:%02d", mins, secs)
  val isHost = session.hostId == currentUserId
  val isActive = session.status == "active"

  Column(modifier = modifier.fillMaxSize()) {
    // Top Room Header & Synchronized Timer
    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 2.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            IconButton(onClick = onBack) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
            Column {
              Text(session.title, style = MaterialTheme.typography.titleMedium)
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "Code: ${session.joinCode} · ${session.subject}",
                  style = MaterialTheme.typography.labelMedium,
                  fontFamily = MonoFontFamily,
                  color = MaterialTheme.colorScheme.secondary,
                )
                IconButton(
                  onClick = { clipboardManager.setText(AnnotatedString(session.joinCode)) },
                  modifier = Modifier.size(28.dp).testTag("copy_room_code_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Copy room code",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.secondary,
                  )
                }
              }
            }
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            ThemeToggleIconButton(
              isDarkTheme = isDarkTheme,
              onToggle = onToggleTheme,
            )
            if (isHost && isActive) {
              TextButton(
                onClick = onEndSession,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
              ) {
                Icon(Icons.Filled.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("End")
              }
            }
          }
        }

        // Synchronized Pomodoro Card
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                Icons.Filled.Timer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Column {
                Text(
                  text = formattedTimer,
                  style = MaterialTheme.typography.headlineSmall,
                  fontFamily = MonoFontFamily,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                  text = if (session.timerRunning) "Group focus active" else "Timer paused",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
              }
            }
            if (isActive) {
              Button(
                onClick = { onToggleTimer(!session.timerRunning) },
                modifier = Modifier.testTag("toggle_group_timer_button"),
              ) {
                Icon(
                  if (session.timerRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (session.timerRunning) "Pause" else "Start")
              }
            }
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          session.memberNames.forEach { name ->
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
              Text(
                text = name,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }

        TabRow(selectedTabIndex = selectedTab) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = { Text("Notes & Chat") },
            modifier = Modifier.testTag("group_tab_notes"),
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = { Text("Quiz Challenge") },
            modifier = Modifier.testTag("group_tab_quiz"),
          )
          Tab(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            text = { Text("Shared Cards") },
            modifier = Modifier.testTag("group_tab_cards"),
          )
        }
      }
    }

    when (selectedTab) {
      0 -> {
        val allMsgs = (messagesState as? UiState.Success)?.data.orEmpty()
        val filteredMsgs =
          remember(allMsgs, messageFilter) {
            when (messageFilter) {
              "note" -> allMsgs.filter { it.kind == "note" }
              "chat" -> allMsgs.filter { it.kind == "chat" }
              else -> allMsgs
            }
          }

        // Filter bar for Notes vs Chat
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = messageFilter == "all",
            onClick = { messageFilter = "all" },
            label = { Text("All (${allMsgs.size})") },
          )
          FilterChip(
            selected = messageFilter == "note",
            onClick = { messageFilter = "note" },
            label = { Text("Study Notes (${allMsgs.count { it.kind == "note" }})") },
            leadingIcon = {
              Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            modifier = Modifier.testTag("filter_group_notes_chip"),
          )
          FilterChip(
            selected = messageFilter == "chat",
            onClick = { messageFilter = "chat" },
            label = { Text("Chat") },
          )
        }

        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (filteredMsgs.isEmpty()) {
            item {
              Text(
                text =
                  if (messageFilter == "note") "No study notes shared yet. Switch to Study Note below to post key takeaways for your group!"
                  else "Start the session conversation or post study notes below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp),
              )
            }
          } else {
            items(filteredMsgs, key = { it.id }) { msg ->
              val isMine = msg.senderId == currentUserId
              when (msg.kind) {
                "system" -> {
                  Text(
                    text = msg.text,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                  )
                }
                "note" -> {
                  Card(
                    shape = MaterialTheme.shapes.medium,
                    colors =
                      CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                      ),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(
                      modifier = Modifier.padding(14.dp),
                      verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.EditNote,
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.secondary,
                          modifier = Modifier.size(18.dp),
                        )
                        Text(
                          text = "Study Note · ${msg.senderName}",
                          style = MaterialTheme.typography.labelMedium,
                          color = MaterialTheme.colorScheme.onSecondaryContainer,
                          fontWeight = FontWeight.SemiBold,
                        )
                      }
                      Text(
                        text = msg.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                    }
                  }
                }
                else -> {
                  Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                  ) {
                    Text(
                      text = msg.senderName,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                      shape = MaterialTheme.shapes.medium,
                      color =
                        if (isMine) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surface,
                      tonalElevation = 1.dp,
                    ) {
                      Text(
                        text = msg.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color =
                          if (isMine) MaterialTheme.colorScheme.onPrimary
                          else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        if (isActive) {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                  selected = composeKind == "note",
                  onClick = { composeKind = "note" },
                  label = { Text("Post Study Note") },
                  leadingIcon = {
                    Icon(
                      Icons.Filled.EditNote,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  modifier = Modifier.testTag("compose_kind_note_chip"),
                )
                FilterChip(
                  selected = composeKind == "chat",
                  onClick = { composeKind = "chat" },
                  label = { Text("Quick Chat") },
                  modifier = Modifier.testTag("compose_kind_chat_chip"),
                )
              }
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = messageText,
                  onValueChange = { messageText = it },
                  placeholder = {
                    Text(
                      if (composeKind == "note") "Write a study note or formula summary..."
                      else "Send a quick message..."
                    )
                  },
                  maxLines = if (composeKind == "note") 4 else 2,
                  modifier = Modifier.weight(1f).testTag("group_message_input"),
                )
                IconButton(
                  onClick = {
                    if (messageText.isNotBlank()) {
                      onSendMessage(messageText, composeKind)
                      messageText = ""
                    }
                  },
                  modifier = Modifier.size(48.dp).testTag("send_group_message_button"),
                ) {
                  Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send group message")
                }
              }
            }
          }
        }
      }
      1 -> {
        GroupQuizChallengeTab(
          currentUserId = currentUserId,
          session = session,
          challengesState = challengesState,
          responsesState = responsesState,
          isGeneratingQuiz = isGeneratingQuiz,
          onGenerateAiChallenge = onGenerateAiChallenge,
          onPostManualChallenge = onPostManualChallenge,
          onSubmitAnswer = onSubmitChallengeAnswer,
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      }
      else -> {
        val sharedCards = (sharedCardsState as? UiState.Success)?.data.orEmpty()
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (isActive) {
            item {
              Button(
                onClick = { showShareCardDialog = true },
                modifier = Modifier.fillMaxWidth().testTag("share_card_in_group_button"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share a Flashcard with Group")
              }
            }
          }
          if (sharedCards.isEmpty()) {
            item {
              Text(
                text = "No shared cards yet. Contribute a question so classmates can practice together!",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp),
              )
            }
          } else {
            items(sharedCards, key = { it.id }) { card ->
              var showBack by remember(card.id) { mutableStateOf(false) }
              Card(
                shape = MaterialTheme.shapes.medium,
                colors =
                  CardDefaults.cardColors(
                    containerColor =
                      if (showBack) MaterialTheme.colorScheme.secondaryContainer
                      else MaterialTheme.colorScheme.surface
                  ),
                modifier = Modifier.fillMaxWidth().clickable { showBack = !showBack },
              ) {
                Column(
                  modifier = Modifier.padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = "By ${card.authorName}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.secondary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(Icons.Filled.Flip, contentDescription = null, modifier = Modifier.size(14.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text(
                        text = if (showBack) "Answer" else "Tap to flip",
                        style = MaterialTheme.typography.labelSmall,
                      )
                    }
                  }
                  Text(
                    text = if (showBack) card.back else card.front,
                    style = MaterialTheme.typography.titleMedium,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showShareCardDialog) {
    ShareGroupCardDialog(
      onDismiss = { showShareCardDialog = false },
      onConfirm = { front, back ->
        onShareCard(front, back)
        showShareCardDialog = false
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateStudySessionDialog(
  subjects: List<String>,
  onDismiss: () -> Unit,
  onConfirm: (String, String, String, Long, String) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var selectedSubject by remember { mutableStateOf(subjects.first()) }
  var goal by remember { mutableStateOf("") }
  var duration by remember { mutableLongStateOf(25L) }
  var deckTitle by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Create Group Study Room") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Room Title") }, singleLine = true)
        Text("Subject", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          subjects.forEach { subj ->
            FilterChip(
              selected = selectedSubject == subj,
              onClick = { selectedSubject = subj },
              label = { Text(subj) },
            )
          }
        }
        OutlinedTextField(value = goal, onValueChange = { goal = it }, label = { Text("Focus Goal (optional)") }, singleLine = true)
        Text("Pomodoro Timer", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(15L, 25L, 45L).forEach { mins ->
            FilterChip(
              selected = duration == mins,
              onClick = { duration = mins },
              label = { Text("${mins}m") },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(title, selectedSubject, goal, duration, deckTitle) },
        enabled = title.isNotBlank(),
      ) {
        Text("Create Room")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun JoinSessionDialog(
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var code by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Join Group Study Room") },
    text = {
      OutlinedTextField(
        value = code,
        onValueChange = { code = it.uppercase().take(6) },
        label = { Text("6-Character Room Code") },
        singleLine = true,
      )
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(code) },
        enabled = code.trim().length == 6,
      ) {
        Text("Join")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun ShareGroupCardDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, String) -> Unit,
) {
  var front by remember { mutableStateOf("") }
  var back by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Share Flashcard") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = front, onValueChange = { front = it }, label = { Text("Question / Prompt") })
        OutlinedTextField(value = back, onValueChange = { back = it }, label = { Text("Answer") })
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(front, back) },
        enabled = front.isNotBlank() && back.isNotBlank(),
      ) {
        Text("Share")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

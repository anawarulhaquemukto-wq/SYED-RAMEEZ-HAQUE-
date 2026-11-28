package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Flashcard
import com.example.model.FlashcardDeck
import com.example.ui.components.ThemeToggleIconButton
import com.example.ui.state.UiState
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlashcardsScreen(
  subjects: List<String>,
  decksState: UiState<List<FlashcardDeck>>,
  selectedDeckId: String?,
  selectedDeckCardsState: UiState<List<Flashcard>>,
  isGeneratingDeck: Boolean,
  isDarkTheme: Boolean = false,
  onToggleTheme: () -> Unit = {},
  onSelectDeck: (String?) -> Unit,
  onCreateManualDeck: (title: String, subject: String, desc: String, front: String, back: String) -> Unit,
  onGenerateAiDeck: (subject: String, topic: String, count: Int) -> Unit,
  onAddCard: (deckId: String, front: String, back: String, hint: String) -> Unit,
  onGradeCard: (FlashcardDeck, Flashcard, Int, List<Flashcard>) -> Unit,
  onDeleteDeck: (String) -> Unit,
  onAskTutorAboutCard: (subject: String, front: String, back: String) -> Unit = { _, _, _ -> },
  modifier: Modifier = Modifier,
) {
  var selectedSubjectFilter by remember { mutableStateOf("All") }
  var showCreateDialog by remember { mutableStateOf(false) }
  var showAiDialog by remember { mutableStateOf(false) }
  var showAddCardDialog by remember { mutableStateOf(false) }
  var isStudying by remember { mutableStateOf(false) }

  val decks = (decksState as? UiState.Success)?.data.orEmpty()
  val activeDeck = decks.firstOrNull { it.id == selectedDeckId }
  val activeCards = (selectedDeckCardsState as? UiState.Success)?.data.orEmpty()

  if (isStudying && activeDeck != null) {
    BackHandler { isStudying = false }
    FlashcardStudyPlayer(
      deck = activeDeck,
      cards = activeCards,
      isDarkTheme = isDarkTheme,
      onToggleTheme = onToggleTheme,
      onGradeCard = { card, quality -> onGradeCard(activeDeck, card, quality, activeCards) },
      onAskTutor = { card -> onAskTutorAboutCard(activeDeck.subject, card.front, card.back) },
      onExit = { isStudying = false },
      modifier = modifier,
    )
    return
  }

  if (activeDeck != null) {
    BackHandler { onSelectDeck(null) }
    DeckDetailView(
      deck = activeDeck,
      cardsState = selectedDeckCardsState,
      isDarkTheme = isDarkTheme,
      onToggleTheme = onToggleTheme,
      onBack = { onSelectDeck(null) },
      onStartStudy = { isStudying = true },
      onOpenAddCard = { showAddCardDialog = true },
      modifier = modifier,
    )

    if (showAddCardDialog) {
      AddFlashcardDialog(
        onDismiss = { showAddCardDialog = false },
        onConfirm = { front, back, hint ->
          onAddCard(activeDeck.id, front, back, hint)
          showAddCardDialog = false
        },
      )
    }
    return
  }

  Column(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text("Flashcard Library", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Spaced repetition schedules each card right before you forget it.",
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
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { showAiDialog = true },
            enabled = !isGeneratingDeck,
            modifier = Modifier.weight(1f).testTag("ai_generate_deck_button"),
          ) {
            if (isGeneratingDeck) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
              )
            } else {
              Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text("AI Deck")
          }
          OutlinedButton(
            onClick = { showCreateDialog = true },
            modifier = Modifier.weight(1f).testTag("create_manual_deck_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("New Deck")
          }
        }
      }

      item {
        val filterSubjects = (listOf("All") + subjects + decks.map { it.subject }).distinct()
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          filterSubjects.forEach { subj ->
            FilterChip(
              selected = selectedSubjectFilter.equals(subj, ignoreCase = true),
              onClick = { selectedSubjectFilter = subj },
              label = { Text(subj) },
            )
          }
        }
      }

      when (decksState) {
        UiState.Loading -> {
          item {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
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
                text = decksState.message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(16.dp),
              )
            }
          }
        }
        is UiState.Success -> {
          val filtered =
            if (selectedSubjectFilter == "All") decks
            else decks.filter { it.subject.equals(selectedSubjectFilter, ignoreCase = true) }
          if (filtered.isEmpty()) {
            item {
              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(24.dp).fillMaxWidth(),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    Icons.Filled.Style,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(44.dp),
                  )
                  Text(
                    stringResource(R.string.empty_decks_title),
                    style = MaterialTheme.typography.titleMedium,
                  )
                  Text(
                    stringResource(R.string.empty_decks_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            }
          } else {
            items(filtered, key = { it.id }) { deck ->
              val ratio =
                if (deck.cardCount > 0) (deck.masteredCount.toFloat() / deck.cardCount.toFloat())
                else 0f
              Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onSelectDeck(deck.id) }
                    .testTag("deck_card_${deck.id}"),
              ) {
                Column(
                  modifier = Modifier.padding(18.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                      Text(
                        text = deck.subject,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                      )
                    }
                    IconButton(onClick = { onDeleteDeck(deck.id) }) {
                      Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete deck ${deck.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  Text(deck.title, style = MaterialTheme.typography.titleLarge)
                  if (deck.description.isNotBlank()) {
                    Text(
                      deck.description,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  LinearProgressIndicator(
                    progress = { ratio.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "${deck.masteredCount}/${deck.cardCount} mastered · ${deck.lastAccuracyPercent}% acc",
                      style = MaterialTheme.typography.labelMedium,
                      fontFamily = MonoFontFamily,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = "Open Deck →",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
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

  if (showCreateDialog) {
    CreateManualDeckDialog(
      defaultSubject = subjects.firstOrNull() ?: "Biology",
      onDismiss = { showCreateDialog = false },
      onConfirm = { title, subj, desc, front, back ->
        onCreateManualDeck(title, subj, desc, front, back)
        showCreateDialog = false
      },
    )
  }

  if (showAiDialog) {
    GenerateAiDeckDialog(
      subjects = subjects.ifEmpty { listOf("Biology", "Mathematics", "History") },
      onDismiss = { showAiDialog = false },
      onConfirm = { subj, topic, count ->
        onGenerateAiDeck(subj, topic, count)
        showAiDialog = false
      },
    )
  }
}

@Composable
private fun DeckDetailView(
  deck: FlashcardDeck,
  cardsState: UiState<List<Flashcard>>,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onBack: () -> Unit,
  onStartStudy: () -> Unit,
  onOpenAddCard: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val cards = (cardsState as? UiState.Success)?.data.orEmpty()
  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IconButton(onClick = onBack) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(deck.subject, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
          Text(deck.title, style = MaterialTheme.typography.headlineSmall)
        }
        ThemeToggleIconButton(
          isDarkTheme = isDarkTheme,
          onToggle = onToggleTheme,
        )
      }
    }
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onStartStudy,
          enabled = cards.isNotEmpty(),
          modifier = Modifier.weight(1f).testTag("start_flashcard_study_button"),
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Study (${cards.size})")
        }
        OutlinedButton(
          onClick = onOpenAddCard,
          modifier = Modifier.weight(1f).testTag("add_card_button"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Add Card")
        }
      }
    }
    when (cardsState) {
      UiState.Loading -> {
        item {
          Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
      }
      is UiState.Error -> {
        item {
          Text(cardsState.message, color = MaterialTheme.colorScheme.error)
        }
      }
      is UiState.Success -> {
        if (cards.isEmpty()) {
          item {
            Text(
              "No cards in this deck yet. Tap Add Card to create your first question.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          items(cards, key = { it.id }) { card ->
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "Mastery ${card.masteryLevel}/5",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.secondary,
                  )
                  Text(
                    text = "${card.reviewCount} reviews",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Text(card.front, style = MaterialTheme.typography.titleMedium)
                Text(
                  card.back,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FlashcardStudyPlayer(
  deck: FlashcardDeck,
  cards: List<Flashcard>,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onGradeCard: (Flashcard, Int) -> Unit,
  onAskTutor: (Flashcard) -> Unit,
  onExit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var index by remember { mutableIntStateOf(0) }
  var flipped by remember { mutableStateOf(false) }
  var showHint by remember { mutableStateOf(false) }
  var completedCount by remember { mutableIntStateOf(0) }

  val currentCard = cards.getOrNull(index)
  val rotation by animateFloatAsState(
    targetValue = if (flipped) 180f else 0f,
    animationSpec = tween(durationMillis = 360),
    label = "card_flip",
  )

  Column(
    modifier = modifier.fillMaxSize().padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      IconButton(onClick = onExit) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
      }
      Text(
        text = "${deck.title} · ${(index + 1).coerceAtMost(cards.size)}/${cards.size}",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.weight(1f),
        textAlign = TextAlign.Center,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        ThemeToggleIconButton(
          isDarkTheme = isDarkTheme,
          onToggle = onToggleTheme,
        )
        if (currentCard != null && completedCount < cards.size) {
          IconButton(
            onClick = { onAskTutor(currentCard) },
            modifier = Modifier.size(48.dp).testTag("flashcard_ask_tutor_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.AutoAwesome,
              contentDescription = stringResource(R.string.ask_ai_tutor),
              tint = MaterialTheme.colorScheme.tertiary,
            )
          }
        }
      }
    }

    if (currentCard == null || completedCount >= cards.size) {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth().weight(1f),
      ) {
        Column(
          modifier = Modifier.fillMaxSize().padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text("Session Complete!", style = MaterialTheme.typography.headlineMedium)
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            "You reviewed $completedCount flashcards in ${deck.title}. Your spaced-repetition intervals have been updated.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(20.dp))
          Button(onClick = onExit) { Text("Back to Deck") }
        }
      }
    } else {
      LinearProgressIndicator(
        progress = { (completedCount.toFloat() / cards.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
      )

      Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors =
          CardDefaults.cardColors(
            containerColor =
              if (rotation <= 90f) MaterialTheme.colorScheme.surface
              else MaterialTheme.colorScheme.primaryContainer
          ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f)
            .graphicsLayer {
              rotationY = rotation
              cameraDistance = 12f * density
            }
            .clickable { flipped = !flipped }
            .testTag("flashcard_flip_surface"),
      ) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .padding(24.dp)
              .graphicsLayer { if (rotation > 90f) rotationY = 180f },
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Filled.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
              Text(
                text = if (rotation <= 90f) "QUESTION · TAP TO FLIP" else "ANSWER",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
              )
            }
            Text(
              text = if (rotation <= 90f) currentCard.front else currentCard.back,
              style = MaterialTheme.typography.headlineSmall,
              textAlign = TextAlign.Center,
            )
            if (rotation <= 90f && currentCard.hint.isNotBlank()) {
              AnimatedVisibility(visible = showHint) {
                Surface(
                  color = MaterialTheme.colorScheme.tertiaryContainer,
                  shape = MaterialTheme.shapes.small,
                ) {
                  Text(
                    text = "Hint: ${currentCard.hint}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  )
                }
              }
              if (!showHint) {
                TextButton(onClick = { showHint = true }) {
                  Icon(Icons.Filled.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Show Hint")
                }
              }
            }
          }
        }
      }

      if (flipped) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val gradeActions =
            listOf(
              Triple(0, "Again", MaterialTheme.colorScheme.error),
              Triple(1, "Hard", MaterialTheme.colorScheme.tertiary),
              Triple(2, "Good", MaterialTheme.colorScheme.secondary),
              Triple(3, "Easy", MaterialTheme.colorScheme.primary),
            )
          gradeActions.forEach { (quality, label, color) ->
            Button(
              onClick = {
                onGradeCard(currentCard, quality)
                completedCount++
                flipped = false
                showHint = false
                if (index + 1 < cards.size) index++
              },
              colors = ButtonDefaults.buttonColors(containerColor = color),
              modifier = Modifier.weight(1f).testTag("grade_card_$label"),
              contentPadding = PaddingValues(vertical = 12.dp, horizontal = 4.dp),
            ) {
              Text(label, style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      } else {
        Button(
          onClick = { flipped = true },
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("reveal_answer_button"),
        ) {
          Text("Reveal Answer")
        }
      }
    }
  }
}

@Composable
private fun CreateManualDeckDialog(
  defaultSubject: String,
  onDismiss: () -> Unit,
  onConfirm: (String, String, String, String, String) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var subject by remember { mutableStateOf(defaultSubject) }
  var desc by remember { mutableStateOf("") }
  var front by remember { mutableStateOf("") }
  var back by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Create Flashcard Deck") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Deck Title") }, singleLine = true)
        OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true)
        OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description (optional)") })
        OutlinedTextField(value = front, onValueChange = { front = it }, label = { Text("First Card Question (optional)") })
        OutlinedTextField(value = back, onValueChange = { back = it }, label = { Text("First Card Answer (optional)") })
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(title, subject, desc, front, back) },
        enabled = title.isNotBlank() && subject.isNotBlank(),
      ) {
        Text("Create")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenerateAiDeckDialog(
  subjects: List<String>,
  onDismiss: () -> Unit,
  onConfirm: (String, String, Int) -> Unit,
) {
  var selectedSubject by remember { mutableStateOf(subjects.first()) }
  var topic by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Generate AI Flashcards") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Select Subject", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          subjects.forEach { subj ->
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
          label = { Text("Topic (e.g., Cellular Respiration)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(selectedSubject, topic, 6) },
        enabled = topic.isNotBlank(),
      ) {
        Text("Generate 6 Cards")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun AddFlashcardDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, String, String) -> Unit,
) {
  var front by remember { mutableStateOf("") }
  var back by remember { mutableStateOf("") }
  var hint by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Flashcard") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = front, onValueChange = { front = it }, label = { Text("Front (Question / Term)") })
        OutlinedTextField(value = back, onValueChange = { back = it }, label = { Text("Back (Answer / Definition)") })
        OutlinedTextField(value = hint, onValueChange = { hint = it }, label = { Text("Hint (optional)") })
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(front, back, hint) },
        enabled = front.isNotBlank() && back.isNotBlank(),
      ) {
        Text("Save Card")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

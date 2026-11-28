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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Schedule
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.SpacedRepetitionEngine
import com.example.model.Flashcard
import com.example.model.FlashcardDeck
import com.example.model.ReviewSchedule
import com.example.ui.components.ThemeToggleIconButton
import com.example.ui.state.UiState
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlashcardsScreen(
  subjects: List<String>,
  decksState: UiState<List<FlashcardDeck>>,
  selectedDeckId: String?,
  selectedDeckCardsState: UiState<List<Flashcard>>,
  reviewSchedules: List<ReviewSchedule> = emptyList(),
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
  var studyDueOnly by remember { mutableStateOf(true) }

  val decks = (decksState as? UiState.Success)?.data.orEmpty()
  val activeDeck = decks.firstOrNull { it.id == selectedDeckId }
  val activeCards = (selectedDeckCardsState as? UiState.Success)?.data.orEmpty()

  val schedulesByCardId =
    remember(reviewSchedules) { reviewSchedules.associateBy { it.cardId.ifBlank { it.id } } }
  val schedulesByDeckId =
    remember(reviewSchedules) { reviewSchedules.groupBy { it.deckId } }
  val nowMillis = remember(reviewSchedules, activeCards, isStudying) { System.currentTimeMillis() }

  if (isStudying && activeDeck != null) {
    BackHandler { isStudying = false }
    val sessionCards =
      remember(activeDeck.id, studyDueOnly) {
        val sorted = SpacedRepetitionEngine.sortCardsForReview(activeCards, schedulesByCardId, nowMillis)
        if (studyDueOnly) {
          sorted.filter { SpacedRepetitionEngine.isCardDue(schedulesByCardId[it.id], it, nowMillis) }
            .ifEmpty { sorted }
        } else {
          sorted
        }
      }
    FlashcardStudyPlayer(
      deck = activeDeck,
      cards = sessionCards,
      allDeckCards = activeCards,
      schedulesByCardId = schedulesByCardId,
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
      schedulesByCardId = schedulesByCardId,
      isDarkTheme = isDarkTheme,
      onToggleTheme = onToggleTheme,
      onBack = { onSelectDeck(null) },
      onStartStudy = { dueOnly ->
        studyDueOnly = dueOnly
        isStudying = true
      },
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

  val totalDueCards =
    remember(reviewSchedules, decks, nowMillis) {
      val activeDeckIds = decks.map { it.id }.toSet()
      val relevantSchedules = reviewSchedules.filter { it.deckId in activeDeckIds }
      if (relevantSchedules.isNotEmpty()) {
        relevantSchedules.count { it.totalReviews == 0L || it.nextReviewAtMillis <= nowMillis }
      } else {
        decks.sumOf { (it.cardCount - it.masteredCount).coerceAtLeast(0L).toInt() }
      }
    }
  val avgRetentionPct =
    remember(reviewSchedules) {
      val reviewed = reviewSchedules.filter { it.totalReviews > 0L }
      if (reviewed.isEmpty()) null
      else ((reviewed.map { it.averagePerformance }.average()) * 100.0).toInt().coerceIn(0, 100)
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
              text = "SM-2 spaced repetition schedules every review right before recall fades.",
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

      if (decks.isNotEmpty()) {
        item {
          Card(
            shape = MaterialTheme.shapes.large,
            colors =
              CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
              ),
            modifier = Modifier.fillMaxWidth().testTag("spaced_repetition_queue_card"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondary,
              ) {
                Icon(
                  imageVector = Icons.Filled.Schedule,
                  contentDescription = stringResource(R.string.sr_queue_title),
                  tint = MaterialTheme.colorScheme.onSecondary,
                  modifier = Modifier.padding(10.dp).size(22.dp),
                )
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = stringResource(R.string.sr_queue_title),
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                  text =
                    if (totalDueCards > 0) {
                      "$totalDueCards card${if (totalDueCards == 1) "" else "s"} due now" +
                        (avgRetentionPct?.let { " · $it% SM-2 retention" } ?: "")
                    } else {
                      "All scheduled cards up to date" +
                        (avgRetentionPct?.let { " · $it% retention" } ?: "")
                    },
                  style = MaterialTheme.typography.bodySmall,
                  fontFamily = MonoFontFamily,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }
          }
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
              val deckSchedules = schedulesByDeckId[deck.id].orEmpty()
              val deckDueCount =
                if (deckSchedules.isNotEmpty()) {
                  deckSchedules.count { it.totalReviews == 0L || it.nextReviewAtMillis <= nowMillis }
                } else {
                  (deck.cardCount - deck.masteredCount).coerceAtLeast(0L).toInt()
                }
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
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                      if (deck.cardCount > 0L) {
                        Surface(
                          shape = RoundedCornerShape(8.dp),
                          color =
                            if (deckDueCount > 0) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                          Text(
                            text = if (deckDueCount > 0) "$deckDueCount due" else "Caught up",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color =
                              if (deckDueCount > 0) MaterialTheme.colorScheme.onTertiaryContainer
                              else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                          )
                        }
                      }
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
  schedulesByCardId: Map<String, ReviewSchedule>,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onBack: () -> Unit,
  onStartStudy: (dueOnly: Boolean) -> Unit,
  onOpenAddCard: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val cards = (cardsState as? UiState.Success)?.data.orEmpty()
  val nowMillis = remember(cards, schedulesByCardId) { System.currentTimeMillis() }
  val sortedCards =
    remember(cards, schedulesByCardId, nowMillis) {
      SpacedRepetitionEngine.sortCardsForReview(cards, schedulesByCardId, nowMillis)
    }
  val dueCount =
    remember(sortedCards, schedulesByCardId, nowMillis) {
      sortedCards.count { SpacedRepetitionEngine.isCardDue(schedulesByCardId[it.id], it, nowMillis) }
    }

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

    if (cards.isNotEmpty()) {
      item {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color =
            if (dueCount > 0) MaterialTheme.colorScheme.tertiaryContainer
            else MaterialTheme.colorScheme.secondaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Schedule,
              contentDescription = null,
              tint =
                if (dueCount > 0) MaterialTheme.colorScheme.onTertiaryContainer
                else MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text =
                if (dueCount > 0) {
                  "$dueCount of ${cards.size} card${if (cards.size == 1) "" else "s"} due now in your SM-2 queue"
                } else {
                  stringResource(R.string.sr_caught_up_subtitle)
                },
              style = MaterialTheme.typography.bodySmall,
              color =
                if (dueCount > 0) MaterialTheme.colorScheme.onTertiaryContainer
                else MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = { onStartStudy(dueCount > 0) },
          enabled = cards.isNotEmpty(),
          modifier = Modifier.weight(1f).testTag("start_flashcard_study_button"),
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (dueCount > 0) "Review Due ($dueCount)" else "Practice All (${cards.size})")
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
      if (dueCount in 1 until cards.size) {
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(
          onClick = { onStartStudy(false) },
          modifier = Modifier.fillMaxWidth().testTag("practice_all_cards_button"),
        ) {
          Text("Practice Full Deck (${cards.size} cards)")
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
        if (sortedCards.isEmpty()) {
          item {
            Text(
              "No cards in this deck yet. Tap Add Card to create your first question.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          items(sortedCards, key = { it.id }) { card ->
            val schedule = schedulesByCardId[card.id]
            val dueStatus = SpacedRepetitionEngine.formatDueStatus(schedule, card, nowMillis)
            val isDue = SpacedRepetitionEngine.isCardDue(schedule, card, nowMillis)
            val easeFactor = schedule?.easeFactor ?: 2.5
            val intervalText =
              if (schedule != null && schedule.totalReviews > 0L) {
                SpacedRepetitionEngine.formatInterval(schedule.intervalDays, schedule.intervalMinutes)
              } else {
                "New"
              }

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
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color =
                      if (isDue) MaterialTheme.colorScheme.tertiaryContainer
                      else MaterialTheme.colorScheme.surfaceVariant,
                  ) {
                    Text(
                      text = dueStatus,
                      style = MaterialTheme.typography.labelSmall,
                      fontFamily = MonoFontFamily,
                      color =
                        if (isDue) MaterialTheme.colorScheme.onTertiaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                  }
                  Text(
                    text =
                      String.format(
                        Locale.US,
                        "EF %.2f · %s · M%d/5",
                        easeFactor,
                        intervalText,
                        card.masteryLevel,
                      ),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.secondary,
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
  allDeckCards: List<Flashcard>,
  schedulesByCardId: Map<String, ReviewSchedule>,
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
  var sessionAnchorMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

  val currentCard =
    cards.getOrNull(index)?.let { queued ->
      allDeckCards.firstOrNull { it.id == queued.id } ?: queued
    }
  val currentSchedule = currentCard?.let { schedulesByCardId[it.id] }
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
            "You reviewed $completedCount flashcards in ${deck.title}. Your SM-2 spaced-repetition schedules have been saved to Firestore.",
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

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val ef = currentSchedule?.easeFactor ?: 2.5
        val reps = currentSchedule?.repetitions ?: 0L
        Text(
          text = String.format(Locale.US, "SM-2 · Ease %.2f · Streak %d", ef, reps),
          style = MaterialTheme.typography.labelSmall,
          fontFamily = MonoFontFamily,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = SpacedRepetitionEngine.formatDueStatus(currentSchedule, currentCard, sessionAnchorMs),
          style = MaterialTheme.typography.labelSmall,
          fontFamily = MonoFontFamily,
          color = MaterialTheme.colorScheme.secondary,
        )
      }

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
            val preview =
              remember(currentCard.id, currentSchedule?.totalReviews, quality) {
                SpacedRepetitionEngine.previewIntervalLabel(currentSchedule, currentCard, quality)
              }
            Button(
              onClick = {
                onGradeCard(currentCard, quality)
                completedCount++
                flipped = false
                showHint = false
                sessionAnchorMs = System.currentTimeMillis()
                if (index + 1 < cards.size) index++
              },
              colors = ButtonDefaults.buttonColors(containerColor = color),
              modifier = Modifier.weight(1f).heightIn(min = 54.dp).testTag("grade_card_$label"),
              contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(
                  text = preview,
                  style = MaterialTheme.typography.labelSmall,
                  fontFamily = MonoFontFamily,
                )
              }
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

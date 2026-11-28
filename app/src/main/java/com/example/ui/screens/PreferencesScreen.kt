package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppThemeMode
import com.example.model.StudyMode
import com.example.model.UserProfile
import com.example.ui.components.ThemeModeSelectorCard
import com.example.ui.components.ThemeToggleIconButton
import kotlin.math.roundToInt

private data class GradeBand(
  val title: String,
  val subtitle: String,
  val grades: IntRange,
  val recommendedSubjects: List<String>,
)

private val GRADE_BANDS =
  listOf(
    GradeBand(
      title = "Primary School",
      subtitle = "Class 1 – 5",
      grades = 1..5,
      recommendedSubjects =
        listOf("English", "Mathematics", "Environmental Studies", "Science", "General Knowledge"),
    ),
    GradeBand(
      title = "Middle School",
      subtitle = "Class 6 – 8",
      grades = 6..8,
      recommendedSubjects =
        listOf(
          "Mathematics",
          "Science",
          "English",
          "Social Studies",
          "Computer Science",
          "History",
          "Geography",
        ),
    ),
    GradeBand(
      title = "High School",
      subtitle = "Class 9 – 12",
      grades = 9..12,
      recommendedSubjects =
        listOf(
          "Mathematics",
          "Physics",
          "Chemistry",
          "Biology",
          "English",
          "Computer Science",
          "Economics",
        ),
    ),
  )

private val ALL_SUBJECT_PRESETS =
  listOf(
    "Mathematics",
    "Science",
    "English",
    "Physics",
    "Chemistry",
    "Biology",
    "Computer Science",
    "Social Studies",
    "Environmental Studies",
    "History",
    "Geography",
    "Economics",
    "Literature",
    "Art & Design",
    "General Knowledge",
  )

private fun parseGradeNumber(gradeLevel: String?): Int {
  val digits = gradeLevel?.filter { it.isDigit() }?.toIntOrNull()
  return digits?.coerceIn(1, 12) ?: 10
}

private fun bandForGrade(grade: Int): GradeBand =
  GRADE_BANDS.firstOrNull { grade in it.grades } ?: GRADE_BANDS.last()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PreferencesScreen(
  existingProfile: UserProfile?,
  defaultName: String,
  isMandatoryOnboarding: Boolean,
  isSaving: Boolean,
  themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  isDarkTheme: Boolean = false,
  onSelectThemeMode: (AppThemeMode) -> Unit = {},
  snackbarMessage: String? = null,
  onClearSnackbar: () -> Unit = {},
  onBack: (() -> Unit)?,
  onSave: (
    displayName: String,
    gradeLevel: String,
    subjects: List<String>,
    preferredStudyMode: StudyMode,
    dailyGoalMinutes: Long,
  ) -> Unit,
  modifier: Modifier = Modifier,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(snackbarMessage) {
    snackbarMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      onClearSnackbar()
    }
  }

  val initialGrade = remember(existingProfile) { parseGradeNumber(existingProfile?.gradeLevel) }
  var selectedGrade by remember(existingProfile) { mutableIntStateOf(initialGrade) }
  var displayName by remember(existingProfile) {
    mutableStateOf(existingProfile?.displayName?.ifBlank { defaultName } ?: defaultName)
  }
  val selectedSubjects = remember(existingProfile) {
    mutableStateListOf<String>().apply {
      val initial =
        existingProfile?.subjects?.ifEmpty { null }
          ?: bandForGrade(initialGrade).recommendedSubjects.take(4)
      addAll(initial)
    }
  }
  var customSubject by remember { mutableStateOf("") }
  var subjectValidationHint by remember { mutableStateOf<String?>(null) }
  var selectedMode by remember(existingProfile) {
    mutableStateOf(StudyMode.fromKey(existingProfile?.preferredStudyMode))
  }
  var dailyGoal by remember(existingProfile) {
    mutableFloatStateOf((existingProfile?.dailyGoalMinutes ?: 30L).toFloat())
  }

  val activeBand = remember(selectedGrade) { bandForGrade(selectedGrade) }
  val gradeLabel = "Class $selectedGrade"

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text =
              if (isMandatoryOnboarding) stringResource(R.string.preferences_title_onboarding)
              else stringResource(R.string.preferences_title_edit),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          if (!isMandatoryOnboarding && onBack != null) {
            IconButton(
              onClick = onBack,
              enabled = !isSaving,
              modifier = Modifier.testTag("preferences_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
              )
            }
          }
        },
        actions = {
          ThemeToggleIconButton(
            isDarkTheme = isDarkTheme,
            onToggle = {
              onSelectThemeMode(if (isDarkTheme) AppThemeMode.LIGHT else AppThemeMode.DARK)
            },
            modifier = Modifier.padding(end = 8.dp),
          )
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          ),
      )
    },
    bottomBar = {
      Surface(
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface,
      ) {
        Box(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = gradeLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text =
                  "${selectedSubjects.size} ${if (selectedSubjects.size == 1) "subject" else "subjects"} · ${dailyGoal.roundToInt()}m/day",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (!isMandatoryOnboarding && onBack != null) {
              OutlinedButton(
                onClick = onBack,
                enabled = !isSaving,
                modifier = Modifier.testTag("preferences_cancel_button"),
              ) {
                Text("Cancel")
              }
            }
            Button(
              onClick = {
                onSave(
                  displayName.trim().ifBlank { defaultName },
                  gradeLabel,
                  selectedSubjects.toList(),
                  selectedMode,
                  dailyGoal.roundToInt().toLong(),
                )
              },
              enabled = !isSaving && selectedSubjects.isNotEmpty(),
              modifier = Modifier.testTag("save_preferences_button"),
            ) {
              if (isSaving) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Saving...")
              } else {
                Icon(
                  imageVector = Icons.Filled.Check,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  if (isMandatoryOnboarding) stringResource(R.string.preferences_save_onboarding)
                  else stringResource(R.string.preferences_save_changes)
                )
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        // Intro banner card
        item {
          Card(
            shape = MaterialTheme.shapes.large,
            colors =
              CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
              ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(18.dp),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                  )
                }
              }
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = "$gradeLabel · ${activeBand.title}",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = stringResource(R.string.preferences_subtitle),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        // Student Display Name
        item {
          Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text("Student Profile", style = MaterialTheme.typography.titleMedium)
              OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
              )
            }
          }
        }

        // Grade Level Selector (Class 1 to Class 12)
        item {
          Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Select Your Grade Level (1–12)",
                    style = MaterialTheme.typography.titleMedium,
                  )
                  Text(
                    text = "Currently selected: $gradeLabel (${activeBand.title})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                  )
                }
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                  Text(
                    text = gradeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }

              GRADE_BANDS.forEach { band ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(
                    text = "${band.title} (${band.subtitle})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    band.grades.forEach { gradeNum ->
                      val isSelected = selectedGrade == gradeNum
                      FilterChip(
                        selected = isSelected,
                        onClick = { selectedGrade = gradeNum },
                        label = { Text("Class $gradeNum") },
                        leadingIcon =
                          if (isSelected) {
                            {
                              Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                              )
                            }
                          } else null,
                        colors =
                          FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                          ),
                        modifier = Modifier.testTag("grade_chip_$gradeNum"),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Subjects Selector
        item {
          Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Book,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Column {
                    Text(
                      text = "Select Your Subjects",
                      style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                      text = "${selectedSubjects.size} of 12 max selected",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                TextButton(
                  onClick = {
                    selectedSubjects.clear()
                    selectedSubjects.addAll(activeBand.recommendedSubjects)
                    subjectValidationHint = null
                  },
                  modifier = Modifier.testTag("apply_recommended_subjects_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Class $selectedGrade Picks")
                }
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                (ALL_SUBJECT_PRESETS + selectedSubjects)
                  .distinctBy { it.lowercase() }
                  .forEach { subject ->
                    val isSelected = selectedSubjects.any { it.equals(subject, ignoreCase = true) }
                    val isRecommended =
                      activeBand.recommendedSubjects.any { it.equals(subject, ignoreCase = true) }
                    FilterChip(
                      selected = isSelected,
                      onClick = {
                        if (isSelected) {
                          if (selectedSubjects.size <= 1) {
                            subjectValidationHint = "Select at least 1 subject."
                          } else {
                            selectedSubjects.removeAll { it.equals(subject, ignoreCase = true) }
                            subjectValidationHint = null
                          }
                        } else {
                          if (selectedSubjects.size >= 12) {
                            subjectValidationHint = "You can select up to 12 subjects."
                          } else {
                            selectedSubjects.add(subject)
                            subjectValidationHint = null
                          }
                        }
                      },
                      label = {
                        Text(if (isRecommended && !isSelected) "$subject ★" else subject)
                      },
                      leadingIcon =
                        if (isSelected) {
                          {
                            Icon(
                              imageVector = Icons.Filled.Check,
                              contentDescription = null,
                              modifier = Modifier.size(16.dp),
                            )
                          }
                        } else null,
                      colors =
                        FilterChipDefaults.filterChipColors(
                          selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                          selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                      modifier =
                        Modifier.testTag(
                          "subject_chip_${subject.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
                        ),
                    )
                  }
              }

              subjectValidationHint?.let { hint ->
                Text(
                  text = hint,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.error,
                )
              }

              HorizontalDivider()

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = customSubject,
                  onValueChange = { customSubject = it },
                  label = { Text("Add custom subject") },
                  placeholder = { Text("e.g., French, Accounts, Robotics") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("add_custom_subject_input"),
                )
                IconButton(
                  onClick = {
                    val trimmed = customSubject.trim()
                    when {
                      trimmed.isBlank() -> Unit
                      selectedSubjects.any { it.equals(trimmed, ignoreCase = true) } -> {
                        subjectValidationHint = "\"$trimmed\" is already selected."
                      }
                      selectedSubjects.size >= 12 -> {
                        subjectValidationHint = "You can select up to 12 subjects."
                      }
                      else -> {
                        selectedSubjects.add(trimmed)
                        customSubject = ""
                        subjectValidationHint = null
                      }
                    }
                  },
                  modifier = Modifier.size(48.dp).testTag("add_custom_subject_button"),
                ) {
                  Icon(Icons.Filled.Add, contentDescription = "Add custom subject")
                }
              }
            }
          }
        }

        // Study Mode & Daily Goal
        item {
          Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text("Preferred Study Mode & Daily Goal", style = MaterialTheme.typography.titleMedium)

              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StudyMode.entries.forEach { mode ->
                  val isSelected = selectedMode == mode
                  Surface(
                    onClick = { selectedMode = mode },
                    shape = MaterialTheme.shapes.medium,
                    color =
                      if (isSelected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border =
                      if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
                      else null,
                    modifier = Modifier.fillMaxWidth().testTag("study_mode_${mode.key}"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = mode.label,
                          style = MaterialTheme.typography.labelLarge,
                          color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                          text = mode.tagline,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      if (isSelected) {
                        Icon(
                          imageVector = Icons.Filled.CheckCircle,
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.secondary,
                        )
                      }
                    }
                  }
                }
              }

              Spacer(modifier = Modifier.height(4.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("Daily Study Goal", style = MaterialTheme.typography.titleSmall)
                Text(
                  text = "${dailyGoal.roundToInt()} min / day",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.secondary,
                )
              }
              Slider(
                value = dailyGoal,
                onValueChange = { dailyGoal = it },
                valueRange = 10f..120f,
                steps = 10,
                modifier = Modifier.testTag("daily_goal_slider"),
              )
            }
          }
        }

        // Appearance & Eye Comfort (Light / Night Dark / System)
        item {
          ThemeModeSelectorCard(
            themeMode = themeMode,
            isDarkTheme = isDarkTheme,
            onSelectMode = onSelectThemeMode,
          )
        }
      }
    }
  }
}

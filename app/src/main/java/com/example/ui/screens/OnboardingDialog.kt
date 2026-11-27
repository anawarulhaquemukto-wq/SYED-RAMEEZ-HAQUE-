package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.StudyMode
import com.example.model.UserProfile
import kotlin.math.roundToInt

private val CLASS_PRESETS = (1..12).map { "Class $it" }

private val SUBJECT_PRESETS =
  listOf(
    "Mathematics",
    "Science",
    "English",
    "Social Studies",
    "Biology",
    "Chemistry",
    "Physics",
    "History",
    "Geography",
    "Literature",
    "Computer Science",
    "Economics",
  )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSetupDialog(
  existingProfile: UserProfile?,
  defaultName: String,
  isMandatoryOnboarding: Boolean,
  onDismiss: () -> Unit,
  onSave: (
    displayName: String,
    gradeLevel: String,
    subjects: List<String>,
    preferredStudyMode: StudyMode,
    dailyGoalMinutes: Long,
  ) -> Unit,
) {
  var name by remember(existingProfile) {
    mutableStateOf(existingProfile?.displayName?.ifBlank { defaultName } ?: defaultName)
  }
  var gradeLevel by remember(existingProfile) {
    mutableStateOf(existingProfile?.gradeLevel ?: "Class 10")
  }
  val selectedSubjects = remember(existingProfile) {
    mutableStateListOf<String>().apply {
      addAll(existingProfile?.subjects?.ifEmpty { listOf("Biology", "Mathematics") }
        ?: listOf("Biology", "Mathematics"))
    }
  }
  var customSubject by remember { mutableStateOf("") }
  var selectedMode by remember(existingProfile) {
    mutableStateOf(StudyMode.fromKey(existingProfile?.preferredStudyMode))
  }
  var dailyGoal by remember(existingProfile) {
    mutableFloatStateOf((existingProfile?.dailyGoalMinutes ?: 30L).toFloat())
  }

  Dialog(
    onDismissRequest = { if (!isMandatoryOnboarding) onDismiss() },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Card(
      shape = MaterialTheme.shapes.large,
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.padding(16.dp).fillMaxWidth().widthIn(max = 560.dp),
    ) {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(
          text =
            if (isMandatoryOnboarding) "Personalize Your Study Studio"
            else "Edit Class, Subjects & Study Style",
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text =
            "StudyPulse adapts flashcards, quizzes, and AI tutor explanations to your grade level and subjects.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Your Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Class (Class 1 to Class 12)", style = MaterialTheme.typography.titleSmall)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            CLASS_PRESETS.forEach { preset ->
              FilterChip(
                selected = gradeLevel.equals(preset, ignoreCase = true),
                onClick = { gradeLevel = preset },
                label = { Text(preset) },
                leadingIcon =
                  if (gradeLevel.equals(preset, ignoreCase = true)) {
                    { Icon(Icons.Filled.Check, contentDescription = null) }
                  } else null,
                modifier = Modifier.testTag("class_chip_${preset.lowercase().replace(" ", "_")}"),
              )
            }
          }
          OutlinedTextField(
            value = gradeLevel,
            onValueChange = { gradeLevel = it },
            label = { Text("Selected Class (e.g., Class 1 – Class 12)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("profile_class_input"),
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Your Subjects (${selectedSubjects.size} selected)", style = MaterialTheme.typography.titleSmall)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            (SUBJECT_PRESETS + selectedSubjects).distinct().forEach { subject ->
              val isSelected = selectedSubjects.any { it.equals(subject, ignoreCase = true) }
              FilterChip(
                selected = isSelected,
                onClick = {
                  if (isSelected && selectedSubjects.size > 1) {
                    selectedSubjects.removeAll { it.equals(subject, ignoreCase = true) }
                  } else if (!isSelected && selectedSubjects.size < 12) {
                    selectedSubjects.add(subject)
                  }
                },
                label = { Text(subject) },
              )
            }
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = customSubject,
              onValueChange = { customSubject = it },
              label = { Text("Add another subject") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = {
                val trimmed = customSubject.trim()
                if (trimmed.isNotBlank() &&
                  selectedSubjects.none { it.equals(trimmed, ignoreCase = true) } &&
                  selectedSubjects.size < 12
                ) {
                  selectedSubjects.add(trimmed)
                  customSubject = ""
                }
              }
            ) {
              Icon(Icons.Filled.Add, contentDescription = "Add subject")
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Preferred Study Approach", style = MaterialTheme.typography.titleSmall)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            StudyMode.entries.forEach { mode ->
              FilterChip(
                selected = selectedMode == mode,
                onClick = { selectedMode = mode },
                label = { Text(mode.label) },
              )
            }
          }
          Text(
            text = selectedMode.tagline,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Column {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Daily Study Goal", style = MaterialTheme.typography.titleSmall)
            Text(
              "${dailyGoal.roundToInt()} min / day",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
          Slider(
            value = dailyGoal,
            onValueChange = { dailyGoal = it },
            valueRange = 10f..120f,
            steps = 10,
          )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        ) {
          if (!isMandatoryOnboarding) {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
          }
          Button(
            onClick = {
              onSave(
                name.trim().ifBlank { defaultName },
                gradeLevel.trim().ifBlank { "Class 10" },
                selectedSubjects.toList(),
                selectedMode,
                dailyGoal.roundToInt().toLong(),
              )
            },
            modifier = Modifier.testTag("save_profile_button"),
          ) {
            Text(if (isMandatoryOnboarding) "Start Studying" else "Save Changes")
          }
        }
      }
    }
  }
}

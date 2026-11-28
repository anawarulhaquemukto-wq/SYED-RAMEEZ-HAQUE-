package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppThemeMode

@Composable
fun ThemeToggleIconButton(
  isDarkTheme: Boolean,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
  testTag: String = "global_theme_toggle_button",
) {
  val contentDesc =
    if (isDarkTheme) stringResource(R.string.cd_switch_to_light_mode)
    else stringResource(R.string.cd_switch_to_dark_mode)

  FilledTonalIconButton(
    onClick = onToggle,
    colors =
      IconButtonDefaults.filledTonalIconButtonColors(
        containerColor =
          if (isDarkTheme) MaterialTheme.colorScheme.tertiaryContainer
          else MaterialTheme.colorScheme.secondaryContainer,
        contentColor =
          if (isDarkTheme) MaterialTheme.colorScheme.onTertiaryContainer
          else MaterialTheme.colorScheme.onSecondaryContainer,
      ),
    modifier = modifier.size(48.dp).testTag(testTag),
  ) {
    Crossfade(
      targetState = isDarkTheme,
      animationSpec = spring(),
      label = "theme_icon_crossfade",
    ) { dark ->
      Icon(
        imageVector = if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
        contentDescription = contentDesc,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeModeSelectorCard(
  themeMode: AppThemeMode,
  isDarkTheme: Boolean,
  onSelectMode: (AppThemeMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = modifier.fillMaxWidth(),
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
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color =
              if (isDarkTheme) MaterialTheme.colorScheme.tertiaryContainer
              else MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(38.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (isDarkTheme) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                contentDescription = null,
                tint =
                  if (isDarkTheme) MaterialTheme.colorScheme.onTertiaryContainer
                  else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
              )
            }
          }
          Column {
            Text(
              text = stringResource(R.string.theme_card_title),
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text =
                if (isDarkTheme) stringResource(R.string.theme_card_subtitle_dark)
                else stringResource(R.string.theme_card_subtitle_light),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        val switchLabel =
          if (isDarkTheme) stringResource(R.string.cd_switch_to_light_mode)
          else stringResource(R.string.cd_switch_to_dark_mode)
        Switch(
          checked = isDarkTheme,
          onCheckedChange = { enabled ->
            onSelectMode(if (enabled) AppThemeMode.DARK else AppThemeMode.LIGHT)
          },
          modifier =
            Modifier.semantics { contentDescription = switchLabel }
              .testTag("theme_night_study_switch"),
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AppThemeMode.entries.forEach { mode ->
          val selected = themeMode == mode
          val icon =
            when (mode) {
              AppThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
              AppThemeMode.LIGHT -> Icons.Filled.LightMode
              AppThemeMode.DARK -> Icons.Filled.DarkMode
            }
          FilterChip(
            selected = selected,
            onClick = { onSelectMode(mode) },
            label = { Text(mode.label) },
            leadingIcon = {
              Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
            modifier = Modifier.testTag("theme_mode_${mode.key}"),
          )
        }
      }
    }
  }
}

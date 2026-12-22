package com.kotoyomi.app.ui.backup

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoyomi.app.R
import com.kotoyomi.app.data.backup.BackupProblem
import com.kotoyomi.app.data.backup.BackupRepository
import com.kotoyomi.app.data.backup.BackupState
import com.kotoyomi.app.ui.components.BackButton
import com.kotoyomi.app.ui.components.SettingRow
import com.kotoyomi.app.ui.components.TitledScaffold
import java.time.LocalDate

/** Some file managers do not recognise zip files and label them as plain data. */
private val ZIP_TYPES =
  arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

@Composable
fun BackupScreen(backup: BackupRepository, onBack: () -> Unit, modifier: Modifier = Modifier) {
  val state by backup.state.collectAsStateWithLifecycle()
  val create =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument("application/zip")
    ) {
      if (it != null) backup.create(it)
    }
  val restore =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
      if (it != null) backup.restore(it)
    }
  val isWorking = state is BackupState.Working

  TitledScaffold(
    title = stringResource(R.string.backup),
    modifier = modifier,
    navigationIcon = { BackButton(onBack) },
  ) { padding ->
    Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
      SettingRow(
        icon = R.drawable.ic_backup,
        title = stringResource(R.string.backup_create),
        summary = stringResource(R.string.backup_create_summary),
        enabled = !isWorking,
        onClick = {
          try {
            create.launch("Kotoyomi ${LocalDate.now()}.zip")
          } catch (_: ActivityNotFoundException) {
            // Only on devices without any file manager.
          }
        },
      )
      SettingRow(
        icon = R.drawable.ic_history,
        title = stringResource(R.string.backup_restore),
        summary = stringResource(R.string.backup_restore_summary),
        enabled = !isWorking,
        onClick = {
          try {
            restore.launch(ZIP_TYPES)
          } catch (_: ActivityNotFoundException) {
            // Only on devices without any file manager.
          }
        },
      )
      (state as? BackupState.Working)?.let { working ->
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
        Text(
          stringResource(
            if (working.restoring) R.string.backup_restoring else R.string.backup_creating
          ),
          modifier = Modifier.padding(horizontal = 16.dp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }

  messageFor(state)?.let { message ->
    AlertDialog(
      onDismissRequest = backup::resultShown,
      text = { Text(message) },
      confirmButton = {
        TextButton(backup::resultShown) { Text(stringResource(R.string.ok)) }
      },
    )
  }
}

@Composable
private fun messageFor(state: BackupState): String? =
  when (state) {
    BackupState.Idle,
    is BackupState.Working -> null
    is BackupState.Created ->
      pluralStringResource(R.plurals.backup_created, state.books, state.books)
    is BackupState.Restored -> {
      val added = pluralStringResource(R.plurals.backup_restored, state.added, state.added)
      if (state.missing == 0) added
      else
        added +
          "\n\n" +
          pluralStringResource(R.plurals.backup_missing, state.missing, state.missing)
    }
    is BackupState.Failed ->
      stringResource(
        when (state.problem) {
          BackupProblem.CannotWrite -> R.string.backup_cannot_write
          BackupProblem.CannotRead -> R.string.backup_cannot_read
          BackupProblem.NotABackup -> R.string.backup_not_a_backup
          BackupProblem.TooNew -> R.string.backup_too_new
        }
      )
  }

package com.local.notiguard.ui

import com.local.notiguard.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.local.notiguard.I18n
import com.local.notiguard.MainViewModel
import com.local.notiguard.shizuku.ShizukuManager
import com.local.notiguard.tr
import com.local.notiguard.ui.theme.LocalStatusColors

/**
 * First-run setup in the app's own Nothing style. Every permission is granted on its system
 * settings page instead of a system prompt over the app: for this targetSdk-22 app Android kills
 * the process after a grant made in its permission dialog (see [com.local.notiguard.Permissions]).
 * State is re-read when the user comes back ([MainViewModel.onResume]).
 */
@Composable
fun SetupScreen(vm: MainViewModel) {
    val shizuku by vm.shizukuState.collectAsState()
    val status = LocalStatusColors.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { NothingTopBar("NotiGuard") { LangSwitch(I18n.lang) { vm.setLanguage(it) } } },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeader(tr(R.string.text_first_run_setup))
            Text(
                tr(R.string.text_each_permission_is_turned_on_in_its_system_settings_page_come_bac),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SetupStep(
                number = "01",
                title = tr(R.string.text_notifications),
                desc = tr(R.string.text_lets_fcm_guard_show_a_silent_persistent_notification_so_hyperos_d),
                done = vm.notifReady,
                optional = false,
                action = tr(R.string.text_open_notification_settings),
                onAction = { vm.openNotificationSettings() },
                okColor = status.ok,
            )
            SetupStep(
                number = "02",
                title = tr(R.string.text_modify_system_settings),
                desc = tr(R.string.text_fcm_guard_writes_the_background_no_restrict_list_without_root_or),
                done = vm.fcmCanWrite,
                optional = false,
                action = tr(R.string.text_grant),
                onAction = { vm.openWriteSettings() },
                okColor = status.ok,
            )
            SetupStep(
                number = "03",
                title = "Shizuku",
                desc = tr(R.string.text_needed_for_system_tweaks_and_app_checks_shizuku_shows_its_own_dia),
                done = shizuku == ShizukuManager.State.READY,
                optional = true,
                action = when (shizuku) {
                    ShizukuManager.State.NEEDS_PERMISSION -> tr(R.string.text_grant_shizuku)
                    ShizukuManager.State.UNAVAILABLE -> tr(R.string.text_open_shizuku)
                    ShizukuManager.State.READY -> null
                },
                onAction = {
                    if (shizuku == ShizukuManager.State.NEEDS_PERMISSION) vm.requestPermission() else vm.openShizukuApp()
                },
                okColor = status.ok,
            )

            Spacer(Modifier.height(4.dp))
            Button(onClick = { vm.finishSetup() }, modifier = Modifier.fillMaxWidth()) {
                Text(tr(R.string.text_continue))
            }
            Text(
                tr(R.string.text_you_can_do_this_later_cards_in_the_app_point_out_what_is_missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SetupStep(
    number: String,
    title: String,
    desc: String,
    done: Boolean,
    optional: Boolean,
    action: String?,
    onAction: () -> Unit,
    okColor: Color,
) {
    val (label, color) = when {
        done -> tr(R.string.text_done_2) to okColor
        optional -> tr(R.string.text_optional) to MaterialTheme.colorScheme.onSurfaceVariant
        else -> tr(R.string.text_not_set) to LocalStatusColors.current.bad
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics(mergeDescendants = true) { stateDescription = label },
            ) {
                Text(number, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                StatusDot(color, Modifier.height(8.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = color)
            }
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!done && action != null) {
                OutlinedButton(onClick = onAction, modifier = Modifier.fillMaxWidth()) { Text(action) }
            }
        }
    }
}

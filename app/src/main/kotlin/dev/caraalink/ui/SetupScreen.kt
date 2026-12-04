package dev.caraalink.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import dev.caraalink.R
import dev.caraalink.settings.AppSettings
import dev.caraalink.ui.theme.Dash

private fun Context.hasNotificationsPermission(): Boolean =
    NotificationManagerCompat.from(this).areNotificationsEnabled()

/**
 * CarGate's first-run connection assistant.
 *
 * The embedded AAP engine owns USB projection; Android Auto's developer
 * head-unit server and the separate AARE app are not setup dependencies.
 * Optional permissions are requested only when the user reaches this step.
 */
@Composable
fun SetupScreen(onDone: () -> Unit, onOpenNearby: () -> Unit) {
    val context = LocalContext.current
    var page by remember { mutableIntStateOf(0) }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // Notifications are helpful for connection status, but never block setup.
        page = 2
    }

    fun finishSetup() {
        AppSettings.setSetupComplete(context, true)
        onDone()
    }

    Surface(
        Modifier.fillMaxSize().dashGlow(Dash.GlowIdle),
        color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = Dash.Text,
    ) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrandBar()
            SetupProgress(page)
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text(
                    stringResource(R.string.setup_v2_step, page + 1),
                    color = Dash.Muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.setup_v2_eyebrow),
                    color = Dash.Teal,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    when (page) {
                        0 -> stringResource(R.string.setup_v2_welcome_title)
                        1 -> stringResource(R.string.setup_v2_permissions_title)
                        else -> stringResource(R.string.setup_v2_connect_title)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    when (page) {
                        0 -> stringResource(R.string.setup_v2_welcome_body)
                        1 -> stringResource(R.string.setup_v2_permissions_body)
                        else -> stringResource(R.string.setup_v2_connect_body)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(22.dp))

                when (page) {
                    0 -> {
                        SetupInfoCard(
                            stringResource(R.string.setup_v2_embedded_title),
                            stringResource(R.string.setup_v2_embedded_body),
                        )
                        Spacer(Modifier.height(12.dp))
                        SetupInfoCard(
                            stringResource(R.string.setup_v2_no_server_title),
                            stringResource(R.string.setup_v2_no_server_body),
                        )
                        Spacer(Modifier.height(22.dp))
                        GlowButton(text = stringResource(R.string.setup_v2_begin), onClick = { page = 1 })
                    }
                    1 -> {
                        SetupInfoCard(
                            stringResource(R.string.setup_v2_notifications_title),
                            if (context.hasNotificationsPermission())
                                stringResource(R.string.setup_v2_notifications_enabled)
                            else
                                stringResource(R.string.setup_v2_notifications_optional),
                        )
                        Spacer(Modifier.height(18.dp))
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !context.hasNotificationsPermission()
                        ) {
                            GlowButton(
                                text = stringResource(R.string.setup_v2_allow_notifications),
                                onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            )
                            TextButton(
                                onClick = { page = 2 },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.setup_v2_skip)) }
                        } else {
                            GlowButton(text = stringResource(R.string.setup_v2_continue), onClick = { page = 2 })
                        }
                    }
                    else -> {
                        SetupInfoCard(
                            stringResource(R.string.setup_v2_usb_title),
                            stringResource(R.string.setup_v2_usb_body),
                        )
                        Spacer(Modifier.height(12.dp))
                        SetupInfoCard(
                            stringResource(R.string.setup_v2_wireless_title),
                            stringResource(R.string.setup_v2_wireless_body),
                        )
                        Spacer(Modifier.height(22.dp))
                        GlowButton(text = stringResource(R.string.setup_v2_finish), onClick = { finishSetup() })
                        TextButton(
                            onClick = onOpenNearby,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.setup_v2_find_car)) }
                    }
                }

                Spacer(Modifier.height(12.dp))
                if (page > 0) {
                    TextButton(onClick = { page -= 1 }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.setup_v2_back))
                    }
                }
                Spacer(Modifier.height(20.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SendLogsLink() }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SetupInfoCard(title: String, body: String) {
    androidx.compose.material3.Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Dash.TileBorder),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Dash.Tile),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 7.dp).size(9.dp).clip(CircleShape).background(Dash.Teal))
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = Dash.Muted)
            }
        }
    }
}

@Composable
private fun SetupProgress(page: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        repeat(3) { step ->
            Box(
                Modifier.weight(1f).height(4.dp).clip(CircleShape)
                    .background(if (step <= page) Dash.Teal else Dash.TileBorder),
            )
        }
    }
}

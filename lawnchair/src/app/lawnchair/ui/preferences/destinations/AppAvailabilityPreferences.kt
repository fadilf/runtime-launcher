package app.lawnchair.ui.preferences.destinations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.availability.AppAvailability
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.AppItem
import app.lawnchair.ui.preferences.components.AppItemPlaceholder
import app.lawnchair.ui.preferences.components.layout.PreferenceLazyColumn
import app.lawnchair.ui.preferences.components.layout.PreferenceScaffold
import app.lawnchair.ui.preferences.components.layout.preferenceGroupItems
import app.lawnchair.util.App
import app.lawnchair.util.appComparator
import app.lawnchair.util.appsState
import com.android.launcher3.R
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun AppAvailabilityPreferences(
    modifier: Modifier = Modifier,
) {
    val apps by appsState(comparator = appComparator)
    var selectedApp by remember { mutableStateOf<App?>(null) }

    PreferenceScaffold(
        label = stringResource(R.string.manage_app_availability),
        modifier = modifier,
        isExpandedScreen = LocalIsExpandedScreen.current,
    ) { paddingValues ->
        PreferenceLazyColumn(paddingValues) {
            if (apps.isEmpty()) {
                preferenceGroupItems(count = 12, isFirstChild = true, dividerStartIndent = 40.dp) {
                    AppItemPlaceholder()
                }
            } else {
                preferenceGroupItems(
                    items = apps,
                    isFirstChild = true,
                    dividerStartIndent = 40.dp,
                ) { _, app ->
                    val isAvailable = AppAvailability.isAvailable(
                        context = androidx.compose.ui.platform.LocalContext.current,
                        component = app.key.componentName,
                        user = app.key.user,
                    )
                    AppItem(
                        app = app,
                        onClick = { selectedApp = app },
                        endWidget = {
                            Text(
                                stringResource(
                                    if (isAvailable) R.string.available_today else R.string.unavailable_today,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }

    selectedApp?.let { app ->
        AppAvailabilityDialog(app = app, onDismiss = { selectedApp = null })
    }
}

@Composable
private fun AppAvailabilityDialog(
    app: App,
    onDismiss: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val initialDays = remember(app.key) {
        AppAvailability.availableDays(context, app.key.componentName, app.key.user)
    }
    var availableDays by remember(app.key) { mutableStateOf(initialDays) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.label) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                DayOfWeek.entries.forEach { day ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(day.getDisplayName(TextStyle.FULL, Locale.getDefault()))
                        Switch(
                            checked = day in availableDays,
                            onCheckedChange = { enabled ->
                                availableDays = if (enabled) availableDays + day else availableDays - day
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AppAvailability.setAvailableDays(
                        context,
                        app.key.componentName,
                        app.key.user,
                        availableDays,
                    )
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

package net.cardolan.pbill.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import net.cardolan.pbill.R
import net.cardolan.pbill.domain.TabCurrencies
import net.cardolan.pbill.data.Repository
import net.cardolan.pbill.data.Settings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(
    repository: Repository,
    settings: Settings,
    onOpenGroup: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val viewModel = rememberViewModel { GroupsViewModel(repository) }
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val defaultCurrency by settings.defaultCurrency.collectAsStateWithLifecycle()
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Back on the main screen asks for a second press, then really quits (finishes the
    // activity) instead of leaving the app in the background. The second press counts while
    // the message is shown.
    var exitArmed by remember { mutableStateOf(false) }
    BackHandler {
        if (exitArmed) {
            (context as? Activity)?.finish()
        } else {
            exitArmed = true
            scope.launch {
                try {
                    snackbar.showSnackbar(context.getString(R.string.press_back_again), duration = SnackbarDuration.Short)
                } finally {
                    exitArmed = false
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_settings)) },
                            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onOpenSettings()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_about)) },
                            leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onOpenAbout()
                            },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.action_new_group)) },
            )
        },
    ) { padding ->
        val list = groups ?: return@Scaffold
        if (list.isEmpty()) {
            EmptyHint(stringResource(R.string.groups_empty), Modifier.padding(padding))
        } else {
            LazyColumn(contentPadding = padding) {
                items(list, key = { it.id }) { group ->
                    ListItem(
                        headlineContent = { Text(group.name) },
                        supportingContent = {
                            Text(if (group.currency == group.memberCurrency) group.currency else "${group.currency} → ${group.memberCurrency}")
                        },
                        modifier = Modifier.clickable { onOpenGroup(group.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    if (showCreate) {
        GroupDialog(
            title = stringResource(R.string.group_new_title),
            confirmLabel = stringResource(R.string.action_create),
            initialName = "",
            // The participants' default currency is also the one of the payments, until changed
            initialCurrencies = TabCurrencies.single(defaultCurrency),
            onDismiss = { showCreate = false },
            onConfirm = { name, currencies ->
                showCreate = false
                viewModel.createGroup(name, currencies, onOpenGroup)
            },
        )
    }
}

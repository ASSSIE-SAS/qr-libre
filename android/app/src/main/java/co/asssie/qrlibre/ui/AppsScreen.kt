package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.preferences.SelectedApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SEARCH_THRESHOLD = 12

@Composable
internal fun AppsScreen(
    imeVisible: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember { SelectedApps(context) }
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var selected by remember { mutableStateOf(preferences.selected()) }
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
        ) {
            val density = LocalDensity.current
            val chrome =
                resolveAppsChrome(
                    imeVisible = imeVisible,
                    viewportHeightDp = maxHeight.value,
                    fontScale = density.fontScale,
                )
            AppsContent(
                chrome = chrome,
                apps = apps,
                selected = selected,
                query = query,
                onQueryChange = { query = it },
                onCheckedChange = { packageName, checked ->
                    selected = preferences.setSelected(packageName, checked)
                },
            )
        }
    }
}

@Composable
private fun AppsContent(
    chrome: AppsChrome,
    apps: List<AppEntry>?,
    selected: Set<String>,
    query: String,
    onQueryChange: (String) -> Unit,
    onCheckedChange: (String, Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (chrome != AppsChrome.SEARCH_ONLY) {
            AppsHeader(compact = chrome == AppsChrome.COMPACT)
        }

        val loaded = apps
        when {
            loaded == null ->
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                ) {
                    // Mirrors of the app rows that are coming: icon block, label,
                    // and the switch slot on the right, breathing while it loads.
                    repeat(7) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SkeletonBlock(
                                height = 40.dp,
                                modifier = Modifier.size(40.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            SkeletonBlock(
                                height = 16.dp,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .padding(end = 64.dp),
                            )
                        }
                    }
                }

            loaded.isEmpty() ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(20.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    EmptyCard(stringResource(R.string.apps_empty))
                }

            else -> {
                val filtered =
                    remember(loaded, query) {
                        if (query.isBlank()) {
                            loaded
                        } else {
                            loaded.filter { it.label.contains(query, ignoreCase = true) }
                        }
                    }
                if (loaded.size > SEARCH_THRESHOLD) {
                    SearchField(
                        query = query,
                        onQueryChange = onQueryChange,
                        tight = chrome == AppsChrome.SEARCH_ONLY,
                    )
                }
                if (filtered.isEmpty()) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(20.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        EmptyCard(stringResource(R.string.apps_no_matches))
                    }
                    if (chrome == AppsChrome.COMPACT) {
                        SelectionSummary(count = selected.size)
                    }
                } else {
                    LazyColumn(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        contentPadding =
                            PaddingValues(
                                top = if (chrome == AppsChrome.SEARCH_ONLY) 4.dp else 8.dp,
                                bottom = 4.dp,
                            ),
                    ) {
                        itemsIndexed(
                            items = filtered,
                            key = { _, app -> app.packageName },
                        ) { index, app ->
                            AppRow(
                                app = app,
                                checked = selected.contains(app.packageName),
                                showDivider = index < filtered.lastIndex,
                                onCheckedChange = { checked ->
                                    onCheckedChange(app.packageName, checked)
                                },
                            )
                        }
                        if (chrome == AppsChrome.COMPACT) {
                            item(key = "apps-selection-summary") {
                                SelectionSummary(count = selected.size)
                            }
                        }
                    }
                    if (chrome == AppsChrome.FULL) {
                        SelectionSummary(count = selected.size)
                    }
                }
            }
        }
    }
}

/** Full chrome in portrait; compact mode drops the long description. */

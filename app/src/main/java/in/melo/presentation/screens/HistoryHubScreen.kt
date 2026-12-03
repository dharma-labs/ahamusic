/*
 * The one place the two records live.
 *
 * The list answers "what did I play, and when"; the recap answers "what does that add up to".
 * Both read the same files on this device, so they belong behind the same door rather than
 * scattered one in the dial and one in the settings.
 */
package `in`.melo.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import `in`.melo.MeloModel
import `in`.melo.R
import `in`.melo.presentation.components.MeloCard
import `in`.melo.presentation.components.MeloGroupedList
import `in`.melo.presentation.components.MeloIconButton
import `in`.melo.presentation.components.MeloPageScaffold
import `in`.melo.presentation.components.meloPageBarColors
import `in`.melo.presentation.icons.MeloIcons
import `in`.melo.presentation.navigation.Screen
import `in`.melo.presentation.navigation.navigateSafely
import `in`.melo.ui.theme.GoogleSansRounded
import `in`.melo.ui.theme.MeloLayout

/** The door that holds the listening history and the recap behind it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryHubScreen(model: MeloModel, navController: NavHostController) {
    MeloPageScaffold(
        topBar = {
            TopAppBar(
                colors = meloPageBarColors(),
                title = {
                    Text(
                        stringResource(R.string.home_dial_source_history),
                        fontFamily = GoogleSansRounded,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                },
                navigationIcon = {
                    MeloIconButton(
                        icon = MeloIcons.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        onClick = { navController.popBackStack() },
                        modifier = Modifier.padding(start = MeloLayout.Space2),
                    )
                },
            )
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).padding(horizontal = MeloLayout.PageGutter)) {
            MeloGroupedList(Modifier.fillMaxWidth()) {
                HubRow(
                    stringResource(R.string.history_title),
                    stringResource(R.string.settings_history_subtitle),
                    MeloIcons.History,
                ) { navController.navigateSafely(Screen.ListeningHistory.route) }
                HubRow(
                    stringResource(R.string.recap_title),
                    stringResource(R.string.recap_subtitle),
                    MeloIcons.ShowChart,
                ) { navController.navigateSafely(Screen.AhamRecap.route) }
            }
            Text(
                stringResource(R.string.history_hub_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = MeloLayout.Space4, start = 4.dp),
            )
        }
    }
}

@Composable
private fun HubRow(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    MeloCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        SettingsRow(
            title = title,
            subtitle = subtitle,
            leadingIcon = { Icon(icon, null, Modifier.size(MeloLayout.IconDefault), tint = MaterialTheme.colorScheme.onSurface) },
        ) { SettingsChevron() }
    }
}

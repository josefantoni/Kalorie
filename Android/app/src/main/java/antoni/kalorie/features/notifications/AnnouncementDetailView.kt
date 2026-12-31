package antoni.kalorie.features.notifications

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import antoni.kalorie.components.PrimaryButton
import antoni.kalorie.components.PrimaryButtonStyle
import antoni.kalorie.components.SectionCard
import antoni.kalorie.components.SectionCardDivider
import antoni.kalorie.components.SectionStack
import antoni.kalorie.components.bottomOnly
import antoni.kalorie.components.excludingBottom
import antoni.kalorie.components.sheetBottomBar
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnouncementDetailView(
    announcement: Announcement,
    onShown: suspend () -> Unit,
    onActionTapped: (Announcement.Action) -> Unit,
    onBack: () -> Unit,
) {
    // MARK: - Properties

    LaunchedEffect(Unit) { onShown() }
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())

    // MARK: - Body

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(announcement.titleRes)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
        bottomBar = {
            announcement.action?.let { action ->
                PrimaryButton(
                    text = stringResource(action.titleRes),
                    onClick = { onActionTapped(action) },
                    style = PrimaryButtonStyle.PRIMARY,
                    modifier = Modifier.sheetBottomBar().fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        },
    ) { innerPadding ->
        SectionStack(modifier = Modifier.padding(innerPadding.excludingBottom()), contentPadding = innerPadding.bottomOnly()) {
            SectionCard {
                Text(
                    text = stringResource(announcement.bodyRes),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
                SectionCardDivider()
                Text(
                    text = formatter.format(announcement.publishedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

private val Announcement.Action.titleRes: Int
    get() = when (this) {
        is Announcement.Action.OpenGoals -> titleRes
        is Announcement.Action.OpenPrivacyPolicy -> titleRes
    }

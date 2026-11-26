package antoni.kalorie.features.dashboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import antoni.kalorie.R
import antoni.kalorie.components.PromptCard
import antoni.kalorie.components.PromptCardClose

// MARK: - Body

@Composable
fun ReviewPromptCard(
    onRate: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PromptCard(
        icon = Icons.Filled.Favorite,
        title = stringResource(R.string.reviewPrompt_title),
        message = stringResource(R.string.reviewPrompt_body, stringResource(R.string.reviewPrompt_storeName_googlePlay)),
        actionTitle = stringResource(R.string.reviewPrompt_actionRate),
        onAction = onRate,
        modifier = modifier,
        close = PromptCardClose(stringResource(R.string.reviewPrompt_actionNotNow), onNotNow),
    )
}

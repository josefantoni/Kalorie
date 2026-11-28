package antoni.kalorie.core.utils

import androidx.annotation.StringRes
import antoni.kalorie.R
import java.util.UUID

data class AlertItem(
    @StringRes val titleRes: Int,
    @StringRes val messageRes: Int? = R.string.common_error_unknown_message.takeIf { titleRes == R.string.common_error_unknown },
    val id: UUID = UUID.randomUUID(),
)

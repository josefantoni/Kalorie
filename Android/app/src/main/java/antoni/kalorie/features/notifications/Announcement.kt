package antoni.kalorie.features.notifications

import androidx.annotation.StringRes
import antoni.kalorie.R
import java.time.Instant

data class Announcement(
    val id: String,
    val publishedAt: Instant,
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    val action: Action? = null,
) {

    // MARK: - Types

    sealed interface Action {
        data class OpenGoals(@StringRes val titleRes: Int) : Action
        data class OpenPrivacyPolicy(@StringRes val titleRes: Int) : Action
    }

    // MARK: - Properties

    val rowId: String
        get() = "announcement/$id"
}

object Announcements {

    // MARK: - Properties

    val all: List<Announcement> = listOf(
        Announcement(
            id = "goals_2026_12",
            publishedAt = Instant.ofEpochSecond(1_796_342_400),
            titleRes = R.string.notifications_announcement_goals_2026_12_title,
            bodyRes = R.string.notifications_announcement_goals_2026_12_body,
            action = Announcement.Action.OpenGoals(R.string.notifications_announcement_goals_2026_12_action),
        ),
        Announcement(
            id = "stats_2027_01",
            publishedAt = Instant.ofEpochSecond(1_798_761_600),
            titleRes = R.string.notifications_announcement_stats_2027_01_title,
            bodyRes = R.string.notifications_announcement_stats_2027_01_body,
            action = Announcement.Action.OpenPrivacyPolicy(R.string.notifications_announcement_stats_2027_01_action),
        ),
    )
}

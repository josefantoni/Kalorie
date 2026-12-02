package antoni.kalorie.features.notifications

import android.content.Context
import androidx.core.content.edit
import antoni.kalorie.core.utils.Constants

interface AnnouncementsStoreProtocol {
    var seenIds: Set<String>
    var hiddenIds: Set<String>
}

class AnnouncementsStore(context: Context) : AnnouncementsStoreProtocol {

    // MARK: - Properties

    private val preferences = context.getSharedPreferences(Constants.Announcements.PREFERENCES, Context.MODE_PRIVATE)

    override var seenIds: Set<String>
        get() = preferences.getStringSet(SEEN_IDS_KEY, null)?.toSet() ?: emptySet()
        set(value) = preferences.edit { putStringSet(SEEN_IDS_KEY, value.toSet()) }

    override var hiddenIds: Set<String>
        get() = preferences.getStringSet(HIDDEN_IDS_KEY, null)?.toSet() ?: emptySet()
        set(value) = preferences.edit { putStringSet(HIDDEN_IDS_KEY, value.toSet()) }

    private companion object {
        const val SEEN_IDS_KEY = "announcementsSeenIds"
        const val HIDDEN_IDS_KEY = "announcementsHiddenIds"
    }
}

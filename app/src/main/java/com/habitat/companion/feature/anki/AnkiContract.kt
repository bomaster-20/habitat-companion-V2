package com.habitat.companion.feature.anki

/**
 * Verified official AnkiDroid ContentProvider contract constants from
 * `github.com/ankidroid/Anki-Android` (`com.ichi2.anki.FlashCardsContract`).
 *
 * Read-only usage: Habitat Companion NEVER modifies, suspends, or deletes AnkiDroid cards.
 */
object AnkiContract {
    const val PACKAGE_NAME = "com.ichi2.anki"
    const val AUTHORITY = "com.ichi2.anki.flashcards"
    const val READ_WRITE_DATABASE_PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"

    const val DECKS_URI_STRING = "content://$AUTHORITY/decks"
    const val NOTES_URI_STRING = "content://$AUTHORITY/notes"

    /** Columns exposed by `FlashCardsContract.Deck`. */
    object Deck {
        const val DECK_ID = "deck_id"
        const val DECK_NAME = "deck_name"
        /**
         * Singular `"deck_count"` — JSONArray string ordered `[learn, review, new]`.
         */
        const val DECK_COUNTS = "deck_count"
        const val OPTIONS = "options"
    }

    /** Columns exposed by `FlashCardsContract.Note`. */
    object Note {
        const val ID = "_id"
    }
}

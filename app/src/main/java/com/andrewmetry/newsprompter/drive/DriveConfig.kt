package com.andrewmetry.newsprompter.drive

/**
 * The owner's existing Google Drive layout. kiko-sender uses the same IDs
 * (see kiko-sender/drive_common.py) — change both together if folders move.
 */
object DriveConfig {
    /** "News Prompter" root folder — the app writes fcm-token.txt here. */
    const val ROOT_FOLDER_ID = "1TGj5nADXIIUkHD19-9daPMuojsupneto"

    /** "Recordings" — the app uploads finished MP4s here. */
    const val RECORDINGS_FOLDER_ID = "1us27jLYODf7DZedXeNTHe0ZlJl6LIR4D"

    /** "Assignments" — the assistant writes one JSON file per assignment here. */
    const val ASSIGNMENTS_FOLDER_ID = "1aF4zJ5_8e4LP6Ru-DmOZpogMsdI7-dyx"

    /** Full Drive scope: the app must read files written by the assistant's account. */
    const val SCOPE_DRIVE = "https://www.googleapis.com/auth/drive"

    /** The account this personal app is meant for (shown as a warning if a different one is used). */
    const val EXPECTED_ACCOUNT = "andrewadel982023@gmail.com"

    const val FCM_TOKEN_FILE = "fcm-token.txt"
    const val DONE_PREFIX = "DONE_"
}

package za.kilowatch.ultimatefilemanager.settings

import android.content.Context

/**
 * Stores user visibility toggles for per-row metadata in file lists
 * (file size, modified date, and folder item count).
 * File extension visibility reuses [ScrollingTextPreferenceManager.isShowFileExtensions].
 */
object FileListMetadataPreferenceManager {
    private const val PREFS_NAME = "ufm_list_metadata_prefs"
    private const val KEY_SHOW_SIZE = "show_file_size"
    private const val KEY_SHOW_DATE = "show_modified_date"
    private const val KEY_SHOW_ITEM_COUNT = "show_folder_item_count"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isShowSize(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_SIZE, true)
    fun setShowSize(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_SIZE, show).apply()
    }

    fun isShowDate(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_DATE, true)
    fun setShowDate(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_DATE, show).apply()
    }

    fun isShowItemCount(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_ITEM_COUNT, true)
    fun setShowItemCount(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_ITEM_COUNT, show).apply()
    }

    fun signature(context: Context): String =
        "${isShowSize(context)}:${isShowDate(context)}:${isShowItemCount(context)}"
}

package za.kilowatch.ultimatefilemanager.storage

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Environment
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import za.kilowatch.ultimatefilemanager.R
import java.io.File

/**
 * Compact mobile home-screen strip exposing two horizontal pill rows:
 *  1. Category media library shortcuts (Images, Videos, Audio, Docs, Archives, APKs)
 *  2. Quick-access received-file folders (WeChat, QQ, Downloads, Telegram)
 */
object HomeQuickHubHelper {

    private data class CategoryPill(
        val labelRes: Int,
        val iconRes: Int,
        val filterType: SortFilterSheet.FilterType
    )

    private data class FolderCandidate(
        val titleRes: Int,
        val relativePath: String,
        val isProtected: Boolean = false
    )

    private data class QuickFolderPill(
        val labelRes: Int,
        val iconRes: Int,
        val candidates: List<FolderCandidate>,
        val openDirectlyIfSingle: Boolean = false
    )

    private val categories = listOf(
        CategoryPill(R.string.cat_lib_images, R.drawable.ic_file_image, SortFilterSheet.FilterType.IMAGES),
        CategoryPill(R.string.cat_lib_videos, R.drawable.ic_file_video, SortFilterSheet.FilterType.VIDEOS),
        CategoryPill(R.string.cat_lib_audio, R.drawable.ic_file_audio, SortFilterSheet.FilterType.AUDIO),
        CategoryPill(R.string.cat_lib_documents, R.drawable.ic_file_text, SortFilterSheet.FilterType.DOCUMENTS),
        CategoryPill(R.string.cat_lib_archives, R.drawable.ic_file_archive, SortFilterSheet.FilterType.ARCHIVES),
        CategoryPill(R.string.cat_lib_apks, R.drawable.ic_file_apk, SortFilterSheet.FilterType.APKS)
    )

    private val quickFolders = listOf(
        QuickFolderPill(
            labelRes = R.string.quick_folder_wechat,
            iconRes = R.drawable.ic_message,
            candidates = listOf(
                FolderCandidate(R.string.quick_folder_wechat_files, "Download/WeiXin"),
                FolderCandidate(R.string.quick_folder_wechat_images, "Pictures/WeiXin"),
                FolderCandidate(
                    R.string.quick_folder_wechat_data,
                    "Android/data/com.tencent.mm/MicroMsg/Download",
                    isProtected = true
                )
            )
        ),
        QuickFolderPill(
            labelRes = R.string.quick_folder_qq,
            iconRes = R.drawable.ic_message,
            candidates = listOf(
                FolderCandidate(
                    R.string.quick_folder_qq_recv,
                    "Android/data/com.tencent.mobileqq/Tencent/QQfile_recv",
                    isProtected = true
                ),
                FolderCandidate(R.string.quick_folder_qq_legacy, "Tencent/QQfile_recv"),
                FolderCandidate(R.string.quick_folder_qq_images, "Pictures/QQ")
            )
        ),
        QuickFolderPill(
            labelRes = R.string.quick_folder_downloads,
            iconRes = R.drawable.ic_download,
            candidates = listOf(
                FolderCandidate(R.string.quick_folder_downloads, Environment.DIRECTORY_DOWNLOADS)
            ),
            openDirectlyIfSingle = true
        ),
        QuickFolderPill(
            labelRes = R.string.quick_folder_telegram,
            iconRes = R.drawable.ic_folder_special,
            candidates = listOf(
                FolderCandidate(R.string.quick_folder_tg_downloads, "Download/Telegram"),
                FolderCandidate(
                    R.string.quick_folder_tg_data,
                    "Android/data/org.telegram.messenger/files/Telegram",
                    isProtected = true
                )
            )
        )
    )

    fun bind(activity: Activity, container: LinearLayout?, visible: Boolean) {
        if (container == null) return
        if (!visible) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE
        if (container.childCount > 0) return

        val density = activity.resources.displayMetrics.density
        val sidePad = activity.resources.getDimensionPixelSize(R.dimen.margin_md)
        val rowGap = (8 * density).toInt()
        val itemGap = (8 * density).toInt()

        // Row 1: Category media library
        val catRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(sidePad, 0, sidePad, 0)
        }
        categories.forEachIndexed { idx, cat ->
            val label = activity.getString(cat.labelRes)
            val pill = buildPill(activity, label, cat.iconRes, density, if (idx < categories.lastIndex) itemGap else 0)
            pill.setOnClickListener {
                val intent = Intent(activity, CategoryFilesActivity::class.java).apply {
                    putExtra(CategoryFilesActivity.EXTRA_CATEGORY_NAME, label)
                    putExtra(CategoryFilesActivity.EXTRA_FILTER_TYPE, cat.filterType.ordinal)
                }
                activity.startActivity(intent)
            }
            catRow.addView(pill)
        }
        container.addView(wrapScroll(activity, catRow, rowGap))

        // Row 2: Quick received-file folders
        val folderRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(sidePad, 0, sidePad, 0)
        }
        quickFolders.forEachIndexed { idx, group ->
            val label = activity.getString(group.labelRes)
            val pill = buildPill(activity, label, group.iconRes, density, if (idx < quickFolders.lastIndex) itemGap else 0)
            pill.setOnClickListener { handleQuickFolderClick(activity, group, label) }
            folderRow.addView(pill)
        }
        container.addView(wrapScroll(activity, folderRow, 0))
    }

    private fun wrapScroll(activity: Activity, child: View, bottomMarginPx: Int): HorizontalScrollView {
        return HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = bottomMarginPx
            }
            addView(child)
        }
    }

    private fun buildPill(
        activity: Activity,
        label: String,
        iconRes: Int,
        density: Float,
        endMarginPx: Int
    ): LinearLayout {
        val hPad = (12 * density).toInt()
        val vPad = (7 * density).toInt()
        val iconSize = (16 * density).toInt()
        val iconGap = (6 * density).toInt()
        val textColor = ContextCompat.getColor(activity, R.color.mobile_text_primary)
        val iconTint = ContextCompat.getColor(activity, R.color.mobile_icon_tint)

        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            background = ContextCompat.getDrawable(activity, R.drawable.bg_reindex_option_card)
            setPadding(hPad, vPad, hPad, vPad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = endMarginPx
            }

            addView(ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                    marginEnd = iconGap
                }
                setImageResource(iconRes)
                setColorFilter(iconTint)
                contentDescription = null
            })

            addView(TextView(activity).apply {
                text = label
                textSize = 12.5f
                setTextColor(textColor)
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
            })
        }
    }

    private fun internalRoot(): File {
        val ext = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        return if (ext != null && ext.absolutePath.isNotBlank()) ext else File("/storage/emulated/0")
    }

    private fun handleQuickFolderClick(activity: Activity, group: QuickFolderPill, groupLabel: String) {
        if (group.openDirectlyIfSingle && group.candidates.size == 1) {
            openCandidate(activity, group.candidates.first())
            return
        }
        val protectedHint = activity.getString(R.string.quick_folder_protected_hint)
        val labels = group.candidates.map { candidate ->
            val title = activity.getString(candidate.titleRes)
            if (candidate.isProtected) {
                "$title\n${candidate.relativePath} ($protectedHint)"
            } else {
                "$title\n${candidate.relativePath}"
            }
        }.toTypedArray()

        MaterialAlertDialogBuilder(activity, R.style.UFM_Dialog)
            .setTitle(activity.getString(R.string.quick_folder_choose_title, groupLabel))
            .setItems(labels) { _, which ->
                openCandidate(activity, group.candidates[which])
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun openCandidate(activity: Activity, candidate: FolderCandidate) {
        val target = if (candidate.relativePath == Environment.DIRECTORY_DOWNLOADS) {
            runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }
                .getOrNull() ?: File(internalRoot(), candidate.relativePath)
        } else {
            File(internalRoot(), candidate.relativePath)
        }

        if (!candidate.isProtected && (!target.exists() || !target.isDirectory)) {
            Toast.makeText(activity, R.string.quick_folder_not_found, Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(activity, FileBrowserActivity::class.java).apply {
            putExtra(FileBrowserActivity.EXTRA_MOUNT_PATH, target.absolutePath)
            putExtra(FileBrowserActivity.EXTRA_STORAGE_LABEL, activity.getString(candidate.titleRes))
        }
        activity.startActivity(intent)
    }
}

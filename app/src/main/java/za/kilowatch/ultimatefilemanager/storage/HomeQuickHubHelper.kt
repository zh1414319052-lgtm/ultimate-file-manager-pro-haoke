package za.kilowatch.ultimatefilemanager.storage

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.text.TextUtils
import android.text.format.Formatter
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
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
 * Glacier Editorial Light / Slate-Cobalt Dark home-screen dashboard composer (mobile only).
 *
 * Renders the top home header section:
 *  1. Search pill (no fake voice-search icon; launches [SearchActivity])
 *  2. Real-time Internal Storage hero card + optional removable SD/USB sub-rows
 *  3. 6-column mineral pastel category squircle grid (Images, Videos, Audio, Docs, Archives, APKs)
 *  4. 4 quick-access received-file folder pills (WeChat, QQ, Downloads, Telegram; native semantic icons)
 *
 * And the featured section below "Devices & Features":
 *  5. "Common Tools" 2×3 card grid (Twin Window, Recent Files, Storage Analyzer, Apps, Recycle Bin, Vault)
 *  6. "Network & Cloud" grouped 3-row inset card (Network Shares, Online Storages, File Server)
 *  7. "All Devices & Tiles" sub-header row with compact add-tile action
 */
object HomeQuickHubHelper {

    /** Optional truthful byte breakdown (other, video, image, audio) summing to <= usedBytes. */
    data class StorageBreakdown(
        val otherBytes: Long,
        val videoBytes: Long,
        val imageBytes: Long,
        val audioBytes: Long
    )

    private data class CategoryTile(
        val labelRes: Int,
        val iconRes: Int,
        val bgColorRes: Int,
        val fgColorRes: Int,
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

    private data class FeaturedEntry(
        val tileId: String,
        val titleRes: Int,
        val subtitleRes: Int,
        val iconRes: Int
    )

    private class HeroViews(
        val internalRow: View,
        val txtTitle: TextView,
        val txtIndexed: TextView,
        val txtPercent: TextView,
        val txtUsed: TextView,
        val txtFree: TextView,
        val bar: SegmentedStorageBarView,
        val removableContainer: LinearLayout
    )

    private val categories = listOf(
        CategoryTile(R.string.cat_lib_images, R.drawable.ic_file_image, R.color.glacier_cat_img_bg, R.color.glacier_cat_img_fg, SortFilterSheet.FilterType.IMAGES),
        CategoryTile(R.string.cat_lib_videos, R.drawable.ic_file_video, R.color.glacier_cat_vid_bg, R.color.glacier_cat_vid_fg, SortFilterSheet.FilterType.VIDEOS),
        CategoryTile(R.string.cat_lib_audio, R.drawable.ic_file_audio, R.color.glacier_cat_aud_bg, R.color.glacier_cat_aud_fg, SortFilterSheet.FilterType.AUDIO),
        CategoryTile(R.string.cat_lib_documents, R.drawable.ic_file_text, R.color.glacier_cat_doc_bg, R.color.glacier_cat_doc_fg, SortFilterSheet.FilterType.DOCUMENTS),
        CategoryTile(R.string.cat_lib_archives, R.drawable.ic_glacier_archive, R.color.glacier_cat_arc_bg, R.color.glacier_cat_arc_fg, SortFilterSheet.FilterType.ARCHIVES),
        CategoryTile(R.string.cat_lib_apks, R.drawable.ic_file_apk, R.color.glacier_cat_apk_bg, R.color.glacier_cat_apk_fg, SortFilterSheet.FilterType.APKS)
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

    private val commonTools = listOf(
        FeaturedEntry("twin_window_tile", R.string.twin_window_title, R.string.home_sub_twin, R.drawable.ic_twin_window),
        FeaturedEntry("recent_files_tile", R.string.recent_files_title, R.string.home_sub_recent, R.drawable.ic_history),
        FeaturedEntry("analyzer_tile", R.string.analyzer_title, R.string.home_sub_analyzer, R.drawable.ic_analyzer),
        FeaturedEntry("apps_tile", R.string.perm_query_apps_title, R.string.home_sub_apps, R.drawable.ic_apps),
        FeaturedEntry("recycle_bin_tile", R.string.recycle_bin_title, R.string.home_sub_recycle, R.drawable.ic_delete),
        FeaturedEntry("vault_tile", R.string.vault_title, R.string.home_sub_vault, R.drawable.ic_lock)
    )

    private val networkCloud = listOf(
        FeaturedEntry("network_tile", R.string.network_tile_title, R.string.home_sub_network, R.drawable.ic_share),
        FeaturedEntry("online_storages_tile", R.string.online_storages_title, R.string.home_sub_online, R.drawable.ic_cloud),
        FeaturedEntry("file_server_tile", R.string.file_server_title, R.string.home_sub_server, R.drawable.ic_file_server)
    )

    fun bind(
        activity: Activity,
        container: LinearLayout?,
        visible: Boolean,
        onSearchClick: () -> Unit = {},
        onInternalClick: () -> Unit = {}
    ) {
        if (container == null) return
        if (!visible) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE
        if (container.childCount > 0) return

        val d = activity.resources.displayMetrics.density
        val side = dp(d, 16f)

        // 1. Search pill
        container.addView(buildSearchPill(activity, d, side, onSearchClick))

        // 2. Storage hero card (populated immediately with best available StatFs, updated when volumes load)
        val (heroCard, heroViews) = buildStorageHeroCard(activity, d, side, onInternalClick)
        container.setTag(R.id.layoutHomeQuickHub, heroViews)
        container.addView(heroCard)
        populateStatFsFallback(activity, heroViews)

        // 3. 6-column mineral category squircles
        container.addView(buildCategoryRow(activity, d))

        // 4. 4 quick-access received-file folder pills
        container.addView(buildQuickFolderRow(activity, d, side))
    }

    fun updateStorageHero(
        activity: Activity,
        container: LinearLayout?,
        volumes: List<StorageItem>,
        breakdown: StorageBreakdown?,
        onInternalClick: (StorageItem?) -> Unit,
        onRemovableClick: (StorageItem) -> Unit
    ) {
        val hero = container?.getTag(R.id.layoutHomeQuickHub) as? HeroViews ?: return
        val localPhysical = volumes.filter { item ->
            item.isActualStorage &&
                !item.isOnlineStorage &&
                item.networkShare == null &&
                !item.isSafCustomLocation &&
                !item.isDocumentProviderTile &&
                item.totalBytes > 0L
        }
        val internal = localPhysical.firstOrNull { !it.isRemovable }
        val removables = localPhysical.filter { it.isRemovable }

        val total: Long
        val used: Long
        val label: String
        val isIndexed: Boolean
        if (internal != null) {
            total = internal.totalBytes
            used = internal.usedBytes.coerceIn(0L, total)
            label = internal.label.ifBlank { activity.getString(R.string.internal_storage) }
            isIndexed = internal.isIndexed
        } else {
            val pair = readExternalStatFs()
            total = pair.first
            used = pair.second
            label = activity.getString(R.string.internal_storage)
            isIndexed = false
        }

        hero.internalRow.setOnClickListener { onInternalClick(internal) }
        applyInternalStats(activity, hero, label, total, used, isIndexed, breakdown)

        val d = activity.resources.displayMetrics.density
        hero.removableContainer.removeAllViews()
        if (removables.isEmpty()) {
            hero.removableContainer.visibility = View.GONE
        } else {
            hero.removableContainer.visibility = View.VISIBLE
            for (rem in removables) {
                hero.removableContainer.addView(buildRemovableSubRow(activity, d, rem, onRemovableClick))
            }
        }
    }

    /**
     * Queries truthful media bucket sizes from [MediaStore] on a background thread.
     * Returns null if access is unavailable or yields zero across all media buckets.
     */
    fun queryMediaBreakdown(context: Context, totalUsedBytes: Long): StorageBreakdown? {
        if (totalUsedBytes <= 0L) return null
        return runCatching {
            val uri = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.Files.FileColumns.MEDIA_TYPE,
                MediaStore.Files.FileColumns.SIZE
            )
            val selection = "${MediaStore.Files.FileColumns.SIZE} > 0"
            var images = 0L
            var videos = 0L
            var audio = 0L
            context.contentResolver.query(uri, projection, selection, null, null)?.use { cursor ->
                val typeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                if (typeIdx < 0 || sizeIdx < 0) return@runCatching null
                while (cursor.moveToNext()) {
                    val sz = cursor.getLong(sizeIdx)
                    if (sz <= 0L) continue
                    when (cursor.getInt(typeIdx)) {
                        MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> images += sz
                        MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> videos += sz
                        MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> audio += sz
                    }
                }
            }
            val mediaSum = images + videos + audio
            if (mediaSum <= 0L) return@runCatching null
            val other = (totalUsedBytes - mediaSum).coerceAtLeast(0L)
            StorageBreakdown(otherBytes = other, videoBytes = videos, imageBytes = images, audioBytes = audio)
        }.getOrNull()
    }

    fun bindFeaturedSection(
        activity: Activity,
        container: LinearLayout?,
        visible: Boolean,
        onTileIdClick: (String) -> Unit,
        onAddTileClick: () -> Unit
    ) {
        if (container == null) return
        if (!visible) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE
        if (container.childCount > 0) return

        val d = activity.resources.displayMetrics.density
        val side = dp(d, 16f)

        // Sub-label: Common Tools
        container.addView(buildSubLabel(activity, R.string.home_section_common_tools, d, side, topDp = 6f, bottomDp = 6f))

        // 2x3 Tool Cards Grid
        val gutter = dp(d, 9f)
        val rowGap = dp(d, 7f)
        var i = 0
        while (i < commonTools.size) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = side
                    marginEnd = side
                    bottomMargin = if (i + 2 < commonTools.size) rowGap else 0
                }
            }
            val left = commonTools[i]
            val right = commonTools.getOrNull(i + 1)
            row.addView(buildToolCard(activity, d, left, endMargin = if (right != null) gutter else 0, onTileIdClick))
            if (right != null) {
                row.addView(buildToolCard(activity, d, right, endMargin = 0, onTileIdClick))
            }
            container.addView(row)
            i += 2
        }

        // Sub-label: Network & Cloud
        container.addView(buildSubLabel(activity, R.string.home_section_network_cloud, d, side, topDp = 11f, bottomDp = 6f))

        // Grouped 3-row Inset Card
        val groupCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(activity, R.drawable.bg_glacier_group_card)
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = side
                marginEnd = side
            }
        }
        val dividerColor = ContextCompat.getColor(activity, R.color.ufm_outline_variant)
        networkCloud.forEachIndexed { idx, entry ->
            groupCard.addView(buildGroupRow(activity, d, entry, onTileIdClick))
            if (idx < networkCloud.lastIndex) {
                groupCard.addView(View(activity).apply {
                    setBackgroundColor(dividerColor)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(d, 1f).coerceAtLeast(1)
                    ).apply {
                        marginStart = dp(d, 48f)
                    }
                })
            }
        }
        container.addView(groupCard)

        // Sub-header: All Devices & Tiles + compact add button
        val allRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = side
                marginEnd = side
                topMargin = dp(d, 16f)
                bottomMargin = dp(d, 2f)
            }
        }
        allRow.addView(TextView(activity).apply {
            text = activity.getString(R.string.home_section_all_tiles)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
            setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        allRow.addView(ImageView(activity).apply {
            setImageResource(R.drawable.ic_add)
            contentDescription = activity.getString(R.string.custom_tile_add_button)
            setColorFilter(ContextCompat.getColor(activity, R.color.mobile_icon_tint))
            background = ContextCompat.getDrawable(activity, R.drawable.bg_glacier_pill_chip)
            isClickable = true
            isFocusable = true
            val p = dp(d, 5f)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(dp(d, 28f), dp(d, 28f))
            setOnClickListener { onAddTileClick() }
        })
        container.addView(allRow)
    }

    private fun buildSearchPill(activity: Activity, d: Float, side: Int, onClick: () -> Unit): View {
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ContextCompat.getDrawable(activity, R.drawable.bg_glacier_search_pill)
            isClickable = true
            isFocusable = true
            setPadding(dp(d, 14f), 0, dp(d, 14f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 43f)).apply {
                marginStart = side
                marginEnd = side
            }
            addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_search)
                setColorFilter(ContextCompat.getColor(activity, R.color.mobile_text_hint))
                contentDescription = null
                layoutParams = LinearLayout.LayoutParams(dp(d, 19f), dp(d, 19f)).apply {
                    marginEnd = dp(d, 10f)
                }
            })
            addView(TextView(activity).apply {
                text = activity.getString(R.string.home_search_hint)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_hint))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            setOnClickListener { onClick() }
            attachPressScale(this, 0.985f)
        }
    }

    private fun buildStorageHeroCard(
        activity: Activity,
        d: Float,
        side: Int,
        onInternalClick: () -> Unit
    ): Pair<View, HeroViews> {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(activity, R.drawable.bg_glacier_group_card)
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            setPadding(dp(d, 15f), dp(d, 12f), dp(d, 15f), dp(d, 12f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = side
                marginEnd = side
                topMargin = dp(d, 10f)
            }
        }

        val internalRow = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            setOnClickListener { onInternalClick() }
            val outVal = TypedValue()
            if (activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, outVal, true)) {
                foreground = ContextCompat.getDrawable(activity, outVal.resourceId)
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val topLine = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val iconBox = FrameLayout(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8f * d
                setColor(ContextCompat.getColor(activity, R.color.ufm_primary_blue_light))
            }
            layoutParams = LinearLayout.LayoutParams(dp(d, 28f), dp(d, 28f)).apply {
                marginEnd = dp(d, 8f)
            }
            addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_storage_internal)
                setColorFilter(ContextCompat.getColor(activity, R.color.ufm_primary))
                contentDescription = null
                layoutParams = FrameLayout.LayoutParams(dp(d, 16f), dp(d, 16f), Gravity.CENTER)
            })
        }
        topLine.addView(iconBox)

        val txtTitle = TextView(activity).apply {
            text = activity.getString(R.string.internal_storage)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_primary))
            setTypeface(Typeface.create("sans-serif-bold", Typeface.BOLD))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        topLine.addView(txtTitle)

        val txtIndexed = TextView(activity).apply {
            text = activity.getString(R.string.home_storage_indexed)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTextColor(ContextCompat.getColor(activity, R.color.ufm_indexed_text))
            setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            background = ContextCompat.getDrawable(activity, R.drawable.bg_glacier_indexed_badge)
            setPadding(dp(d, 7f), dp(d, 2f), dp(d, 7f), dp(d, 2f))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(d, 8f)
            }
        }
        topLine.addView(txtIndexed)

        val spacer = View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        topLine.addView(spacer)

        val txtPercent = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(ContextCompat.getColor(activity, R.color.ufm_primary))
            setTypeface(Typeface.create("sans-serif-bold", Typeface.BOLD))
            fontFeatureSettings = "tnum"
        }
        topLine.addView(txtPercent)
        internalRow.addView(topLine)

        val metaLine = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(d, 7f)
            }
        }
        val txtUsed = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
            fontFeatureSettings = "tnum"
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val txtFree = TextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
            fontFeatureSettings = "tnum"
            maxLines = 1
        }
        metaLine.addView(txtUsed)
        metaLine.addView(txtFree)
        internalRow.addView(metaLine)

        val bar = SegmentedStorageBarView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 9f)).apply {
                topMargin = dp(d, 7f)
            }
        }
        internalRow.addView(bar)
        card.addView(internalRow)

        val removableContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        card.addView(removableContainer)

        val views = HeroViews(internalRow, txtTitle, txtIndexed, txtPercent, txtUsed, txtFree, bar, removableContainer)
        return card to views
    }

    private fun buildRemovableSubRow(
        activity: Activity,
        d: Float,
        item: StorageItem,
        onClick: (StorageItem) -> Unit
    ): View {
        val wrap = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick(item) }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        wrap.addView(View(activity).apply {
            setBackgroundColor(ContextCompat.getColor(activity, R.color.ufm_outline_variant))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 1f).coerceAtLeast(1)).apply {
                topMargin = dp(d, 12f)
                bottomMargin = dp(d, 10f)
            }
        })
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val iconRes = StorageItem.iconForType(true, item.label)
        row.addView(ImageView(activity).apply {
            setImageResource(iconRes)
            setColorFilter(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
            contentDescription = null
            layoutParams = LinearLayout.LayoutParams(dp(d, 16f), dp(d, 16f)).apply {
                marginEnd = dp(d, 6f)
            }
        })
        row.addView(TextView(activity).apply {
            text = item.label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_primary))
            setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(d, 8f)
            }
        })
        val used = item.usedBytes.coerceIn(0L, item.totalBytes)
        val free = (item.totalBytes - used).coerceAtLeast(0L)
        row.addView(TextView(activity).apply {
            text = activity.getString(
                R.string.home_storage_removable_summary,
                Formatter.formatShortFileSize(activity, used),
                Formatter.formatShortFileSize(activity, item.totalBytes),
                Formatter.formatShortFileSize(activity, free)
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
            fontFeatureSettings = "tnum"
            maxLines = 1
        })
        wrap.addView(row)

        val frac = if (item.totalBytes > 0L) (used.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
        wrap.addView(SegmentedStorageBarView(activity).apply {
            setSingleFraction(frac, ContextCompat.getColor(activity, R.color.ufm_primary))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 4f)).apply {
                topMargin = dp(d, 7f)
            }
        })
        return wrap
    }

    private fun populateStatFsFallback(activity: Activity, hero: HeroViews) {
        val (total, used) = readExternalStatFs()
        applyInternalStats(activity, hero, activity.getString(R.string.internal_storage), total, used, false, null)
    }

    private fun readExternalStatFs(): Pair<Long, Long> {
        return runCatching {
            val sf = StatFs(internalRoot().absolutePath)
            val total = sf.totalBytes
            val avail = sf.availableBytes
            total to (total - avail).coerceAtLeast(0L)
        }.getOrDefault(0L to 0L)
    }

    private fun applyInternalStats(
        activity: Activity,
        hero: HeroViews,
        label: String,
        total: Long,
        used: Long,
        isIndexed: Boolean,
        breakdown: StorageBreakdown?
    ) {
        hero.txtTitle.text = label
        hero.txtIndexed.visibility = if (isIndexed) View.VISIBLE else View.GONE
        if (total <= 0L) {
            hero.txtPercent.text = "—"
            hero.txtUsed.text = ""
            hero.txtFree.text = ""
            hero.bar.setSingleFraction(0f, ContextCompat.getColor(activity, R.color.glacier_seg_1))
            return
        }
        val pct = ((used.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        val free = (total - used).coerceAtLeast(0L)
        hero.txtPercent.text = "$pct%"
        hero.txtUsed.text = activity.getString(
            R.string.home_storage_used_of,
            Formatter.formatShortFileSize(activity, used),
            Formatter.formatShortFileSize(activity, total)
        )
        hero.txtFree.text = activity.getString(
            R.string.home_storage_free,
            Formatter.formatShortFileSize(activity, free)
        )
        if (breakdown != null) {
            val totalF = total.toFloat()
            val fracs = floatArrayOf(
                (breakdown.otherBytes / totalF).coerceAtLeast(0f),
                (breakdown.videoBytes / totalF).coerceAtLeast(0f),
                (breakdown.imageBytes / totalF).coerceAtLeast(0f),
                (breakdown.audioBytes / totalF).coerceAtLeast(0f)
            )
            val colors = intArrayOf(
                ContextCompat.getColor(activity, R.color.glacier_seg_1),
                ContextCompat.getColor(activity, R.color.glacier_seg_2),
                ContextCompat.getColor(activity, R.color.glacier_seg_3),
                ContextCompat.getColor(activity, R.color.glacier_seg_4)
            )
            hero.bar.setSegments(fracs, colors)
        } else {
            val frac = (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            hero.bar.setSingleFraction(frac, ContextCompat.getColor(activity, R.color.glacier_seg_1))
        }
    }

    private fun buildCategoryRow(activity: Activity, d: Float): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(d, 10f)
                marginEnd = dp(d, 10f)
                topMargin = dp(d, 12f)
            }
        }
        val boxSize = dp(d, 44f)
        val iconSize = dp(d, 22f)
        val outVal = TypedValue()
        val hasBorderless = activity.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outVal, true)

        for (cat in categories) {
            val label = activity.getString(cat.labelRes)
            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
                setPadding(dp(d, 2f), dp(d, 2f), dp(d, 2f), dp(d, 2f))
                if (hasBorderless) {
                    foreground = ContextCompat.getDrawable(activity, outVal.resourceId)
                }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val squircle = FrameLayout(activity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 12f * d
                    setColor(ContextCompat.getColor(activity, cat.bgColorRes))
                }
                layoutParams = LinearLayout.LayoutParams(boxSize, boxSize)
                addView(ImageView(activity).apply {
                    setImageResource(cat.iconRes)
                    setColorFilter(ContextCompat.getColor(activity, cat.fgColorRes))
                    contentDescription = null
                    layoutParams = FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
                })
            }
            col.addView(squircle)
            col.addView(TextView(activity).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_primary))
                setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(d, 6f)
                }
            })
            col.setOnClickListener {
                val intent = Intent(activity, CategoryFilesActivity::class.java).apply {
                    putExtra(CategoryFilesActivity.EXTRA_CATEGORY_NAME, label)
                    putExtra(CategoryFilesActivity.EXTRA_FILTER_TYPE, cat.filterType.ordinal)
                }
                activity.startActivity(intent)
            }
            attachPressScale(col, 0.94f)
            row.addView(col)
        }
        return row
    }

    private fun buildQuickFolderRow(activity: Activity, d: Float, side: Int): View {
        val inner = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(side, 0, side, 0)
        }
        val gap = dp(d, 6f)
        val hPad = dp(d, 9f)
        val height = dp(d, 32f)
        val iconSize = dp(d, 14f)
        val iconGap = dp(d, 4f)
        val textColor = ContextCompat.getColor(activity, R.color.mobile_text_primary)
        val iconTint = ContextCompat.getColor(activity, R.color.mobile_icon_tint)

        quickFolders.forEachIndexed { idx, group ->
            val label = activity.getString(group.labelRes)
            val pill = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                background = ContextCompat.getDrawable(activity, R.drawable.bg_glacier_pill_chip)
                setPadding(hPad, 0, hPad, 0)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, height).apply {
                    marginEnd = if (idx < quickFolders.lastIndex) gap else 0
                }
                addView(ImageView(activity).apply {
                    setImageResource(group.iconRes)
                    setColorFilter(iconTint)
                    contentDescription = null
                    layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                        marginEnd = iconGap
                    }
                })
                addView(TextView(activity).apply {
                    text = label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setTextColor(textColor)
                    setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                    maxLines = 1
                })
                setOnClickListener { handleQuickFolderClick(activity, group, label) }
            }
            inner.addView(pill)
        }

        return HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(d, 10f)
            }
            addView(inner)
        }
    }

    private fun buildSubLabel(
        activity: Activity,
        textRes: Int,
        d: Float,
        side: Int,
        topDp: Float,
        bottomDp: Float
    ): TextView {
        return TextView(activity).apply {
            text = activity.getString(textRes)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
            setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = side
                topMargin = dp(d, topDp)
                bottomMargin = dp(d, bottomDp)
            }
        }
    }

    private fun buildToolCard(
        activity: Activity,
        d: Float,
        entry: FeaturedEntry,
        endMargin: Int,
        onTileIdClick: (String) -> Unit
    ): View {
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            background = ContextCompat.getDrawable(activity, R.drawable.bg_glacier_tool_card)
            setPadding(dp(d, 11f), dp(d, 8f), dp(d, 10f), dp(d, 8f))
            minimumHeight = dp(d, 50f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = endMargin
            }
            addView(ImageView(activity).apply {
                setImageResource(entry.iconRes)
                setColorFilter(ContextCompat.getColor(activity, R.color.mobile_icon_tint))
                contentDescription = null
                layoutParams = LinearLayout.LayoutParams(dp(d, 21f), dp(d, 21f)).apply {
                    marginEnd = dp(d, 10f)
                }
            })
            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(activity).apply {
                text = activity.getString(entry.titleRes)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_primary))
                setTypeface(Typeface.create("sans-serif-bold", Typeface.BOLD))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            col.addView(TextView(activity).apply {
                text = activity.getString(entry.subtitleRes)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(d, 2f)
                }
            })
            addView(col)
            setOnClickListener { onTileIdClick(entry.tileId) }
            attachPressScale(this, 0.97f)
        }
    }

    private fun buildGroupRow(
        activity: Activity,
        d: Float,
        entry: FeaturedEntry,
        onTileIdClick: (String) -> Unit
    ): View {
        val outVal = TypedValue()
        val hasRipple = activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, outVal, true)
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            if (hasRipple) {
                background = ContextCompat.getDrawable(activity, outVal.resourceId)
            }
            setPadding(dp(d, 14f), dp(d, 9f), dp(d, 12f), dp(d, 9f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(ImageView(activity).apply {
                setImageResource(entry.iconRes)
                setColorFilter(ContextCompat.getColor(activity, R.color.mobile_icon_tint))
                contentDescription = null
                layoutParams = LinearLayout.LayoutParams(dp(d, 21f), dp(d, 21f)).apply {
                    marginEnd = dp(d, 13f)
                }
            })
            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(d, 8f)
                }
            }
            col.addView(TextView(activity).apply {
                text = activity.getString(entry.titleRes)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_primary))
                setTypeface(Typeface.create("sans-serif-bold", Typeface.BOLD))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            col.addView(TextView(activity).apply {
                text = activity.getString(entry.subtitleRes)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(d, 2f)
                }
            })
            addView(col)
            addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_chevron_right)
                setColorFilter(ContextCompat.getColor(activity, R.color.mobile_text_hint))
                contentDescription = null
                layoutParams = LinearLayout.LayoutParams(dp(d, 18f), dp(d, 18f))
            })
            setOnClickListener { onTileIdClick(entry.tileId) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachPressScale(view: View, downScale: Float) {
        view.setOnTouchListener { v, event ->
            if (!ValueAnimator.areAnimatorsEnabled()) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(downScale).scaleY(downScale).setDuration(75L).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
            }
            false
        }
    }

    private fun dp(density: Float, value: Float): Int = (value * density + 0.5f).toInt()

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
            val showPath = !title.contains(candidate.relativePath, ignoreCase = true)
            when {
                candidate.isProtected -> "$title\n${candidate.relativePath} ($protectedHint)"
                showPath -> "$title\n${candidate.relativePath}"
                else -> title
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

    /**
     * Allocation-free segmented horizontal rounded bar for real storage breakdown.
     */
    private class SegmentedStorageBarView(context: Context) : View(context) {
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = ContextCompat.getColor(context, R.color.ufm_progress_bg)
        }
        private val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val gapPx = 2f * resources.displayMetrics.density
        private val trackRect = RectF()
        private val segRect = RectF()
        private val clipPath = Path()
        private var fractions: FloatArray = FloatArray(0)
        private var colors: IntArray = IntArray(0)

        fun setSingleFraction(fraction: Float, color: Int) {
            fractions = floatArrayOf(fraction.coerceIn(0f, 1f))
            colors = intArrayOf(color)
            invalidate()
        }

        fun setSegments(fracs: FloatArray, segColors: IntArray) {
            val n = minOf(fracs.size, segColors.size)
            fractions = fracs.copyOf(n)
            colors = segColors.copyOf(n)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val radius = h * 0.5f
            trackRect.set(0f, 0f, w, h)
            clipPath.reset()
            clipPath.addRoundRect(trackRect, radius, radius, Path.Direction.CW)

            val save = canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawRect(trackRect, trackPaint)

            var cursor = 0f
            var activeDrawn = 0
            for (i in fractions.indices) {
                val f = fractions[i]
                if (f <= 0.002f) continue
                val segW = (f * w).coerceAtMost(w - cursor)
                if (segW <= 0.5f) continue
                if (activeDrawn > 0) {
                    cursor += gapPx
                }
                val right = (cursor + segW).coerceAtMost(w)
                if (right > cursor) {
                    segPaint.color = colors[i]
                    segRect.set(cursor, 0f, right, h)
                    canvas.drawRect(segRect, segPaint)
                    cursor = right
                    activeDrawn++
                }
            }
            canvas.restoreToCount(save)
        }
    }
}

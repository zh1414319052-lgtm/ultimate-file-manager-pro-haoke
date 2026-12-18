package za.kilowatch.ultimatefilemanager.storage

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import za.kilowatch.ultimatefilemanager.R
import za.kilowatch.ultimatefilemanager.UfmApplication
import za.kilowatch.ultimatefilemanager.recycle.RecycleBinManager
import java.io.File
import kotlin.math.abs

/**
 * Top-level folder comparison dialog for [TwinWindowActivity].
 * Compares regular files in [dirA] and [dirB] by name, size, and lastModified
 * (2-second tolerance for FAT32/SAF timestamp rounding) and allows one-click
 * sync of checked missing/newer files to the opposite pane.
 */
object TwinFolderCompareDialog {

    private const val TIMESTAMP_TOLERANCE_MS = 2000L

    private enum class DiffStatus { ONLY_LEFT, ONLY_RIGHT, DIFFERENT, SAME }

    private data class DiffItem(
        val name: String,
        val fileA: File?,
        val fileB: File?,
        val status: DiffStatus,
        val copyAToB: Boolean,
        var selected: Boolean
    )

    fun show(
        activity: Activity,
        scope: LifecycleCoroutineScope,
        dirA: File,
        dirB: File,
        onSynced: () -> Unit,
        onFeedback: (String) -> Unit
    ) {
        val d = activity.resources.displayMetrics.density
        val pad = (18 * d).toInt()
        val gap = (10 * d).toInt()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = ContextCompat.getDrawable(activity, R.drawable.bg_dialog_glass)
        }

        val txtTitle = TextView(activity).apply {
            text = activity.getString(R.string.twin_compare_title)
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_primary))
        }
        val txtPaths = TextView(activity).apply {
            text = "A: ${dirA.name.ifEmpty { dirA.absolutePath }}   ⇄   B: ${dirB.name.ifEmpty { dirB.absolutePath }}"
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.MIDDLE
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * d).toInt() }
        }
        val txtSummary = TextView(activity).apply {
            text = activity.getString(R.string.twin_compare_scanning)
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_primary))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = gap }
        }

        val filterRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = gap }
        }
        val btnFilterDiff = buildFilterPill(activity, activity.getString(R.string.twin_compare_filter_diff), d, true)
        val btnFilterAll = buildFilterPill(activity, activity.getString(R.string.twin_compare_filter_all), d, false).apply {
            (layoutParams as LinearLayout.LayoutParams).marginStart = (8 * d).toInt()
        }
        filterRow.addView(btnFilterDiff)
        filterRow.addView(btnFilterAll)

        val progress = ProgressBar(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = (20 * d).toInt()
                bottomMargin = (20 * d).toInt()
            }
        }

        val txtEmpty = TextView(activity).apply {
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
            visibility = View.GONE
            setPadding(0, (24 * d).toInt(), 0, (24 * d).toInt())
        }

        val listHeight = (activity.resources.displayMetrics.heightPixels * 0.42f).toInt().coerceAtLeast((220 * d).toInt())
        val recycler = RecyclerView(activity).apply {
            layoutManager = LinearLayoutManager(activity)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                listHeight
            ).apply { topMargin = gap }
        }

        val txtHint = TextView(activity).apply {
            text = activity.getString(R.string.twin_compare_sync_hint)
            textSize = 11.5f
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_secondary))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }

        val actionRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        val btnCancel = MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = activity.getString(R.string.cancel)
            isAllCaps = false
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_primary))
        }
        val btnSync = MaterialButton(activity).apply {
            text = activity.getString(R.string.twin_compare_sync_btn, 0)
            isAllCaps = false
            isEnabled = false
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = (8 * d).toInt() }
        }
        actionRow.addView(btnCancel)
        actionRow.addView(btnSync)

        root.addView(txtTitle)
        root.addView(txtPaths)
        root.addView(txtSummary)
        root.addView(filterRow)
        root.addView(progress)
        root.addView(txtEmpty)
        root.addView(recycler)
        root.addView(txtHint)
        root.addView(actionRow)

        val dialog = MaterialAlertDialogBuilder(activity, R.style.UFM_Dialog)
            .setView(root)
            .setCancelable(true)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        btnCancel.setOnClickListener { dialog.dismiss() }
        dialog.show()

        var allItems: List<DiffItem> = emptyList()
        var onlyDiff = true
        var syncing = false

        fun updateSyncButton() {
            val count = allItems.count { it.status != DiffStatus.SAME && it.selected }
            btnSync.text = activity.getString(R.string.twin_compare_sync_btn, count)
            btnSync.isEnabled = !syncing && count > 0
        }

        val adapter = DiffAdapter(onToggle = { updateSyncButton() })
        recycler.adapter = adapter

        fun applyFilter() {
            styleFilterPill(activity, btnFilterDiff, onlyDiff)
            styleFilterPill(activity, btnFilterAll, !onlyDiff)
            val shown = if (onlyDiff) allItems.filter { it.status != DiffStatus.SAME } else allItems
            if (shown.isEmpty()) {
                recycler.visibility = View.GONE
                txtEmpty.visibility = View.VISIBLE
                txtEmpty.text = if (allItems.isEmpty()) {
                    activity.getString(R.string.twin_compare_empty)
                } else {
                    activity.getString(R.string.twin_compare_identical_all, allItems.size)
                }
            } else {
                txtEmpty.visibility = View.GONE
                recycler.visibility = View.VISIBLE
                adapter.submit(shown)
            }
        }

        btnFilterDiff.setOnClickListener {
            onlyDiff = true
            applyFilter()
        }
        btnFilterAll.setOnClickListener {
            onlyDiff = false
            applyFilter()
        }

        btnSync.setOnClickListener {
            if (syncing) return@setOnClickListener
            val toSync = allItems.filter { it.status != DiffStatus.SAME && it.selected }
            if (toSync.isEmpty()) {
                onFeedback(activity.getString(R.string.twin_compare_none_selected))
                return@setOnClickListener
            }
            syncing = true
            btnSync.isEnabled = false
            btnCancel.isEnabled = false
            progress.visibility = View.VISIBLE

            scope.launch {
                var ok = 0
                var fail = 0
                withContext(Dispatchers.IO) {
                    val repo = if (UfmApplication.isIndexingRepositoryInitialized()) {
                        UfmApplication.indexingRepository
                    } else null
                    for (item in toSync) {
                        val (src, destDir) = if (item.copyAToB) {
                            item.fileA to dirB
                        } else {
                            item.fileB to dirA
                        }
                        if (src == null || !src.exists() || !src.isFile) {
                            fail++
                            continue
                        }
                        val dest = File(destDir, item.name)
                        val success = copyFileSafely(src, dest)
                        if (success) {
                            ok++
                            runCatching { repo?.notifyFileCreatedOrModified(dest) }
                        } else {
                            fail++
                        }
                    }
                }
                if (activity.isFinishing || activity.isDestroyed) return@launch
                if (dialog.isShowing) dialog.dismiss()
                if (ok > 0) onSynced()
                val msg = if (fail == 0) {
                    activity.getString(R.string.twin_compare_sync_done, ok)
                } else {
                    activity.getString(R.string.twin_compare_sync_partial, ok, fail)
                }
                onFeedback(msg)
            }
        }

        scope.launch {
            val scanned = withContext(Dispatchers.IO) { compareTopLevel(dirA, dirB) }
            if (activity.isFinishing || activity.isDestroyed || !dialog.isShowing) return@launch
            progress.visibility = View.GONE
            allItems = scanned

            val onlyA = scanned.count { it.status == DiffStatus.ONLY_LEFT }
            val onlyB = scanned.count { it.status == DiffStatus.ONLY_RIGHT }
            val diff = scanned.count { it.status == DiffStatus.DIFFERENT }
            val same = scanned.count { it.status == DiffStatus.SAME }
            val hasAnyDiff = (onlyA + onlyB + diff) > 0

            txtSummary.text = if (scanned.isEmpty()) {
                activity.getString(R.string.twin_compare_empty)
            } else if (!hasAnyDiff) {
                activity.getString(R.string.twin_compare_identical_all, same)
            } else {
                activity.getString(R.string.twin_compare_summary, onlyA, onlyB, diff, same)
            }

            if (scanned.isNotEmpty()) {
                filterRow.visibility = View.VISIBLE
            }
            if (hasAnyDiff) {
                btnSync.visibility = View.VISIBLE
                txtHint.visibility = View.VISIBLE
                updateSyncButton()
            } else {
                onlyDiff = false
            }
            applyFilter()
        }
    }

    private fun compareTopLevel(dirA: File, dirB: File): List<DiffItem> {
        fun listRegularFiles(dir: File): Map<String, File> {
            val map = LinkedHashMap<String, File>()
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return map
            for (f in children) {
                if (!f.isFile) continue
                if (f.name.equals(RecycleBinManager.TRASH_FOLDER_NAME, ignoreCase = true)) continue
                map[f.name] = f
            }
            return map
        }

        val mapA = listRegularFiles(dirA)
        val mapB = listRegularFiles(dirB)
        val names = (mapA.keys + mapB.keys)
            .distinct()
            .sortedWith(compareBy<String> { it.lowercase() }.thenBy { it })
        val result = ArrayList<DiffItem>(names.size)
        for (name in names) {
            val a = mapA[name]
            val b = mapB[name]
            val item = when {
                a != null && b == null -> DiffItem(name, a, null, DiffStatus.ONLY_LEFT, copyAToB = true, selected = true)
                a == null && b != null -> DiffItem(name, null, b, DiffStatus.ONLY_RIGHT, copyAToB = false, selected = true)
                a != null && b != null -> {
                    val sizeDiff = a.length() != b.length()
                    val timeDiff = abs(a.lastModified() - b.lastModified()) > TIMESTAMP_TOLERANCE_MS
                    if (sizeDiff || timeDiff) {
                        val aIsNewerOrEqual = a.lastModified() >= b.lastModified()
                        DiffItem(name, a, b, DiffStatus.DIFFERENT, copyAToB = aIsNewerOrEqual, selected = true)
                    } else {
                        DiffItem(name, a, b, DiffStatus.SAME, copyAToB = true, selected = false)
                    }
                }
                else -> continue
            }
            result.add(item)
        }
        return result.sortedWith(compareBy<DiffItem> {
            when (it.status) {
                DiffStatus.DIFFERENT -> 0
                DiffStatus.ONLY_LEFT -> 1
                DiffStatus.ONLY_RIGHT -> 2
                DiffStatus.SAME -> 3
            }
        }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    private fun copyFileSafely(src: File, dest: File): Boolean {
        return try {
            dest.parentFile?.mkdirs()
            val tmp = File(dest.parentFile ?: File("."), ".ufm_sync_tmp_${System.nanoTime()}_${src.name}")
            try {
                src.inputStream().buffered().use { input ->
                    tmp.outputStream().buffered().use { output ->
                        input.copyTo(output)
                    }
                }
                runCatching { tmp.setLastModified(src.lastModified()) }
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    src.copyTo(dest, overwrite = true)
                    runCatching { dest.setLastModified(src.lastModified()) }
                    tmp.delete()
                }
                true
            } catch (_: Exception) {
                tmp.delete()
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun buildFilterPill(activity: Activity, label: String, d: Float, active: Boolean): TextView {
        return TextView(activity).apply {
            text = label
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            styleFilterPill(activity, this, active)
        }
    }

    private fun styleFilterPill(activity: Activity, view: TextView, active: Boolean) {
        val d = activity.resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = 16 * d
            if (active) {
                setColor(ContextCompat.getColor(activity, R.color.ufm_primary))
            } else {
                setColor(Color.TRANSPARENT)
                setStroke((1 * d).toInt().coerceAtLeast(1), ContextCompat.getColor(activity, R.color.mobile_glass_stroke))
            }
        }
        view.background = bg
        view.setTextColor(
            ContextCompat.getColor(activity, if (active) R.color.ufm_on_primary else R.color.mobile_text_secondary)
        )
    }

    private class DiffAdapter(
        private val onToggle: () -> Unit
    ) : RecyclerView.Adapter<DiffAdapter.VH>() {

        private var items: List<DiffItem> = emptyList()

        fun submit(newItems: List<DiffItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        class VH(
            root: LinearLayout,
            val check: CheckBox,
            val txtName: TextView,
            val txtDetail: TextView,
            val txtBadge: TextView
        ) : RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val d = ctx.resources.displayMetrics.density
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt())
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val check = CheckBox(ctx)
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (4 * d).toInt()
                    marginEnd = (8 * d).toInt()
                }
            }
            val txtName = TextView(ctx).apply {
                textSize = 13.5f
                setTextColor(ContextCompat.getColor(ctx, R.color.mobile_text_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.MIDDLE
            }
            val txtDetail = TextView(ctx).apply {
                textSize = 11.5f
                setTextColor(ContextCompat.getColor(ctx, R.color.mobile_text_secondary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            col.addView(txtName)
            col.addView(txtDetail)

            val txtBadge = TextView(ctx).apply {
                textSize = 10.5f
                setTypeface(typeface, Typeface.BOLD)
                setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
            }

            row.addView(check)
            row.addView(col)
            row.addView(txtBadge)
            return VH(row, check, txtName, txtDetail, txtBadge)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val ctx = holder.itemView.context
            val d = ctx.resources.displayMetrics.density

            holder.txtName.text = item.name
            holder.check.setOnCheckedChangeListener(null)
            holder.check.isEnabled = item.status != DiffStatus.SAME
            holder.check.isChecked = item.selected
            holder.check.visibility = if (item.status == DiffStatus.SAME) View.INVISIBLE else View.VISIBLE
            holder.check.setOnCheckedChangeListener { _, checked ->
                item.selected = checked
                onToggle()
            }
            holder.itemView.setOnClickListener {
                if (item.status != DiffStatus.SAME) {
                    holder.check.toggle()
                }
            }

            val sizeA = item.fileA?.let { Formatter.formatShortFileSize(ctx, it.length()) }
            val sizeB = item.fileB?.let { Formatter.formatShortFileSize(ctx, it.length()) }
            val dirLabel = ctx.getString(
                if (item.copyAToB) R.string.twin_compare_copy_a_to_b else R.string.twin_compare_copy_b_to_a
            )
            holder.txtDetail.text = when (item.status) {
                DiffStatus.ONLY_LEFT -> "$dirLabel · ${sizeA.orEmpty()}"
                DiffStatus.ONLY_RIGHT -> "$dirLabel · ${sizeB.orEmpty()}"
                DiffStatus.DIFFERENT -> "$dirLabel · A ${sizeA.orEmpty()} / B ${sizeB.orEmpty()}"
                DiffStatus.SAME -> sizeA.orEmpty()
            }

            val (badgeRes, badgeColor) = when (item.status) {
                DiffStatus.ONLY_LEFT -> R.string.twin_compare_badge_left to ContextCompat.getColor(ctx, R.color.ufm_primary)
                DiffStatus.ONLY_RIGHT -> R.string.twin_compare_badge_right to ContextCompat.getColor(ctx, R.color.ufm_primary)
                DiffStatus.DIFFERENT -> R.string.twin_compare_badge_diff to ContextCompat.getColor(ctx, R.color.ufm_pending)
                DiffStatus.SAME -> R.string.twin_compare_badge_same to ContextCompat.getColor(ctx, R.color.mobile_text_secondary)
            }
            holder.txtBadge.text = ctx.getString(badgeRes)
            holder.txtBadge.setTextColor(badgeColor)
            holder.txtBadge.background = GradientDrawable().apply {
                cornerRadius = 10 * d
                setColor(Color.argb(32, Color.red(badgeColor), Color.green(badgeColor), Color.blue(badgeColor)))
                setStroke((1 * d).toInt().coerceAtLeast(1), badgeColor)
            }
        }

        override fun getItemCount(): Int = items.size
    }
}

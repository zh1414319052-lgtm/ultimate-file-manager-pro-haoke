package za.kilowatch.ultimatefilemanager.storage

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.storage.StorageManager
import android.text.TextUtils
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import za.kilowatch.ultimatefilemanager.R
import za.kilowatch.ultimatefilemanager.UfmApplication
import za.kilowatch.ultimatefilemanager.indexing.IndexingRepository
import za.kilowatch.ultimatefilemanager.recycle.RecycleBinManager
import za.kilowatch.ultimatefilemanager.settings.ColorblindPalette
import za.kilowatch.ultimatefilemanager.settings.FileListMetadataPreferenceManager
import za.kilowatch.ultimatefilemanager.settings.LocaleHelper
import za.kilowatch.ultimatefilemanager.settings.ScrollingTextPreferenceManager
import za.kilowatch.ultimatefilemanager.settings.ThemeHelper
import za.kilowatch.ultimatefilemanager.util.DeviceUtils
import za.kilowatch.ultimatefilemanager.util.safeDirectoryPath
import java.io.File

/**
 * Displays all files matching a specific category (Images, Videos, etc.).
 * Uses the room [IndexingRepository] index when a volume is already indexed,
 * falling back to recursive traversal otherwise. On mobile, supports switching
 * between Timeline (newest first) and Folder-grouped browsing.
 */
class CategoryFilesActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_CATEGORY_NAME = "category_name"
        const val EXTRA_FILTER_TYPE = "filter_type"
        const val EXTRA_DRIVE_PATH = "drive_path"
        private const val INDEX_QUERY_LIMIT = 5000
    }

    private enum class GroupMode { TIMELINE, FOLDERS }

    private data class FolderGroup(
        val folderPath: String,
        val displayName: String,
        val relativeHint: String,
        val files: List<File>,
        val totalSize: Long,
        val latestModified: Long
    )

    private lateinit var progressBar: ProgressBar
    private lateinit var recyclerFiles: RecyclerView
    private lateinit var layoutEmpty: LinearLayout
    private lateinit var fileAdapter: FileAdapter
    private var folderAdapter: CategoryFolderAdapter? = null
    private var txtSubtitle: TextView? = null
    private var btnGroupMode: TextView? = null
    private var btnBackToFolders: View? = null
    private var txtBackToFolders: TextView? = null

    private var isTv = false
    private var groupMode = GroupMode.TIMELINE
    private var allFiles: List<File> = emptyList()
    private var folderGroups: List<FolderGroup> = emptyList()
    private var selectedFolder: FolderGroup? = null
    private var loadedFromIndex = false
    private var lastListMetadataSig: String? = null
    private var lastShowFileExtensions: Boolean? = null

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.applyTheme(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        isTv = DeviceUtils.isTvDevice(this)
        if (isTv) {
            setContentView(R.layout.activity_category_files_tv)
        } else {
            setContentView(R.layout.activity_category_files)
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val tvPad = if (isTv) (27 * resources.displayMetrics.density).toInt() else 0
            v.setPadding(
                systemBars.left + tvPad, systemBars.top + tvPad,
                systemBars.right + tvPad, systemBars.bottom + tvPad
            )
            insets
        }

        progressBar = findViewById(R.id.progressScanning)
        recyclerFiles = findViewById(R.id.recyclerFiles)
        layoutEmpty = findViewById(R.id.layoutEmpty)
        txtSubtitle = findViewById(R.id.txtSubtitle)
        btnGroupMode = findViewById(R.id.btnGroupMode)
        btnBackToFolders = findViewById(R.id.btnBackToFolders)
        txtBackToFolders = findViewById(R.id.txtBackToFolders)

        val categoryName = intent.getStringExtra(EXTRA_CATEGORY_NAME) ?: "Files"
        val filterOrdinal = intent.getIntExtra(EXTRA_FILTER_TYPE, 0)
        val filterType = SortFilterSheet.FilterType.entries.getOrElse(filterOrdinal) { SortFilterSheet.FilterType.ALL }
        val drivePath = intent.getStringExtra(EXTRA_DRIVE_PATH)

        val categoryTitle = getString(R.string.category_files_title, categoryName)
        if (isTv) {
            findViewById<TextView?>(R.id.tvHeaderTitle)?.text = categoryTitle
            val btnBack = findViewById<ImageView?>(R.id.btnBack)
            val whiteCsl = android.content.res.ColorStateList.valueOf(getColor(R.color.tv_text_primary))
            val blackCsl = android.content.res.ColorStateList.valueOf(ColorblindPalette.focusFillText(this))
            btnBack?.imageTintList = whiteCsl
            btnBack?.setOnClickListener { finish() }
            btnBack?.setOnFocusChangeListener { _, hasFocus ->
                btnBack.imageTintList = if (hasFocus) blackCsl else whiteCsl
            }
        } else {
            findViewById<TextView?>(R.id.txtTitle)?.text = categoryTitle
            findViewById<ImageView?>(R.id.btnBack)?.setOnClickListener { handleBackNavigation() }
            btnGroupMode?.setOnClickListener {
                if (allFiles.isEmpty()) return@setOnClickListener
                groupMode = if (groupMode == GroupMode.TIMELINE) GroupMode.FOLDERS else GroupMode.TIMELINE
                selectedFolder = null
                renderCurrentView()
            }
            btnBackToFolders?.setOnClickListener {
                if (selectedFolder != null) {
                    selectedFolder = null
                    renderCurrentView()
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackNavigation()
            }
        })

        fileAdapter = FileAdapter(
            isTv = isTv,
            onItemClick = { file, _ ->
                if (file.isDirectory) {
                    val intent = Intent(this, FileBrowserActivity::class.java).apply {
                        putExtra(FileBrowserActivity.EXTRA_MOUNT_PATH, file.absolutePath)
                        putExtra(FileBrowserActivity.EXTRA_STORAGE_LABEL, file.name)
                    }
                    startActivity(intent)
                } else {
                    openFile(file)
                }
            },
            onSelectionChanged = { /* no selection here */ }
        )

        folderAdapter = CategoryFolderAdapter { group ->
            selectedFolder = group
            renderCurrentView()
        }

        recyclerFiles.layoutManager = SafeLinearLayoutManager(this)
        recyclerFiles.adapter = fileAdapter

        loadFiles(filterType, drivePath)
    }

    private fun handleBackNavigation() {
        if (!isTv && groupMode == GroupMode.FOLDERS && selectedFolder != null) {
            selectedFolder = null
            renderCurrentView()
        } else {
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private data class LoadResult(
        val files: List<File>,
        val groups: List<FolderGroup>,
        val usedIndex: Boolean
    )

    private fun loadFiles(filterType: SortFilterSheet.FilterType, drivePath: String?) {
        progressBar.visibility = View.VISIBLE

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val roots = if (drivePath != null) listOf(File(drivePath)) else getStorageRoots()
                val seen = LinkedHashSet<String>()
                val found = mutableListOf<File>()
                val repo = if (UfmApplication.isIndexingRepositoryInitialized()) {
                    UfmApplication.indexingRepository
                } else {
                    runCatching { IndexingRepository.getInstance(applicationContext) }.getOrNull()
                }
                val canQueryIndex = repo != null && filterType.ordinal in 0..7
                var allRootsIndexed = roots.isNotEmpty() && canQueryIndex

                for (root in roots) {
                    var rootHandledByIndex = false
                    if (canQueryIndex && repo != null) {
                        val (storageId, _, storageRoot) = IndexingRepository.resolveStorageForPath(root.absolutePath)
                        if (storageId.isNotEmpty() &&
                            repo.isStorageFullyIndexed(storageId) &&
                            !repo.hasUserDeclinedIndexing(storageId)
                        ) {
                            val indexed = runCatching {
                                repo.getFilesByCategory(storageId, filterType.ordinal, INDEX_QUERY_LIMIT)
                            }.getOrNull()
                            if (indexed != null) {
                                val normRoot = root.absolutePath.trimEnd('/')
                                val normStorage = storageRoot.trimEnd('/')
                                val restrictPrefix = if (drivePath != null && normRoot != normStorage) "$normRoot/" else null
                                for (entry in indexed) {
                                    if (restrictPrefix != null && !entry.path.startsWith(restrictPrefix)) continue
                                    val f = File(entry.path)
                                    if (f.exists() && f.isFile && seen.add(f.absolutePath)) {
                                        found.add(f)
                                    }
                                }
                                rootHandledByIndex = true
                            }
                        }
                    }

                    if (!rootHandledByIndex) {
                        allRootsIndexed = false
                        try {
                            root.walkTopDown()
                                .onEnter { !it.name.equals(RecycleBinManager.TRASH_FOLDER_NAME, ignoreCase = true) }
                                .filter { it.isFile && SortFilterSheet.matchesFilter(it, filterType) }
                                .forEach { f ->
                                    if (seen.add(f.absolutePath)) found.add(f)
                                }
                        } catch (_: Exception) { }
                    }
                }

                val sorted = found.sortedByDescending { it.lastModified() }
                val grouped = sorted
                    .groupBy { it.parentFile?.absolutePath ?: "/" }
                    .map { (parentPath, list) ->
                        val parent = File(parentPath)
                        val name = parent.name.ifEmpty { parentPath }
                        val hint = parentPath
                            .removePrefix("/storage/emulated/0/")
                            .removePrefix("/storage/emulated/0")
                            .ifEmpty { "/" }
                        FolderGroup(
                            folderPath = parentPath,
                            displayName = name,
                            relativeHint = hint,
                            files = list,
                            totalSize = list.sumOf { it.length().coerceAtLeast(0L) },
                            latestModified = list.firstOrNull()?.lastModified() ?: 0L
                        )
                    }
                    .sortedByDescending { it.latestModified }

                LoadResult(sorted, grouped, allRootsIndexed)
            }

            progressBar.visibility = View.GONE
            allFiles = result.files
            folderGroups = result.groups
            loadedFromIndex = result.usedIndex
            selectedFolder = null
            renderCurrentView()
        }
    }

    private fun renderCurrentView() {
        btnGroupMode?.text = getString(
            if (groupMode == GroupMode.TIMELINE) R.string.cat_group_folder else R.string.cat_group_timeline
        )

        if (allFiles.isEmpty()) {
            layoutEmpty.visibility = View.VISIBLE
            recyclerFiles.visibility = View.GONE
            btnBackToFolders?.visibility = View.GONE
            updateSubtitle(getString(R.string.cat_files_count, 0))
            return
        }

        layoutEmpty.visibility = View.GONE
        recyclerFiles.visibility = View.VISIBLE

        if (!isTv && groupMode == GroupMode.FOLDERS) {
            val activeFolder = selectedFolder
            if (activeFolder == null) {
                btnBackToFolders?.visibility = View.GONE
                val adapter = folderAdapter
                if (adapter != null && recyclerFiles.adapter !== adapter) {
                    recyclerFiles.adapter = adapter
                }
                adapter?.submit(folderGroups)
                updateSubtitle(
                    "${getString(R.string.cat_folder_count, folderGroups.size)} · ${getString(R.string.cat_files_count, allFiles.size)}"
                )
            } else {
                btnBackToFolders?.visibility = View.VISIBLE
                txtBackToFolders?.text = "${getString(R.string.cat_back_to_folders)} · ${activeFolder.displayName}"
                if (recyclerFiles.adapter !== fileAdapter) {
                    recyclerFiles.adapter = fileAdapter
                }
                fileAdapter.submitList(activeFolder.files)
                updateSubtitle(getString(R.string.cat_files_count, activeFolder.files.size))
            }
        } else {
            btnBackToFolders?.visibility = View.GONE
            if (recyclerFiles.adapter !== fileAdapter) {
                recyclerFiles.adapter = fileAdapter
            }
            fileAdapter.submitList(allFiles)
            val subtitle = if (loadedFromIndex) {
                getString(R.string.cat_source_indexed, allFiles.size)
            } else {
                getString(R.string.cat_files_count, allFiles.size)
            }
            updateSubtitle(subtitle)
        }
    }

    private fun updateSubtitle(text: String) {
        if (isTv) {
            val subView = findViewById<TextView?>(R.id.tvHeaderSubtitle)
            subView?.text = text
            subView?.visibility = View.VISIBLE
        } else {
            txtSubtitle?.text = text
            txtSubtitle?.visibility = View.VISIBLE
        }
    }

    private class CategoryFolderAdapter(
        private val onClick: (FolderGroup) -> Unit
    ) : RecyclerView.Adapter<CategoryFolderAdapter.VH>() {

        private var items: List<FolderGroup> = emptyList()

        fun submit(newItems: List<FolderGroup>) {
            items = newItems
            notifyDataSetChanged()
        }

        class VH(
            root: LinearLayout,
            val txtName: TextView,
            val txtMeta: TextView,
            val txtSize: TextView
        ) : RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val d = ctx.resources.displayMetrics.density
            val hPad = (16 * d).toInt()
            val vPad = (12 * d).toInt()
            val iconSize = (36 * d).toInt()
            val gap = (12 * d).toInt()

            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(hPad, vPad, hPad, vPad)
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                val tv = android.util.TypedValue()
                if (ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
                    setBackgroundResource(tv.resourceId)
                }
                isClickable = true
                isFocusable = true
            }

            val icon = ImageView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply { marginEnd = gap }
                setImageResource(R.drawable.ic_folder)
                setColorFilter(ContextCompat.getColor(ctx, R.color.mobile_icon_tint))
                contentDescription = null
            }

            val textCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val txtName = TextView(ctx).apply {
                textSize = 15f
                setTextColor(ContextCompat.getColor(ctx, R.color.mobile_card_text_primary))
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val txtMeta = TextView(ctx).apply {
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.mobile_text_secondary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.MIDDLE
            }
            textCol.addView(txtName)
            textCol.addView(txtMeta)

            val txtSize = TextView(ctx).apply {
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.mobile_text_secondary))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (8 * d).toInt() }
            }

            root.addView(icon)
            root.addView(textCol)
            root.addView(txtSize)
            return VH(root, txtName, txtMeta, txtSize)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val group = items[position]
            val ctx = holder.itemView.context
            holder.txtName.text = group.displayName
            holder.txtMeta.text = "${ctx.getString(R.string.cat_files_count, group.files.size)} · ${group.relativeHint}"
            holder.txtSize.text = Formatter.formatFileSize(ctx, group.totalSize)
            holder.itemView.setOnClickListener { onClick(group) }
        }

        override fun getItemCount(): Int = items.size
    }

    private fun getStorageRoots(): List<File> {
        val roots = mutableListOf<File>()
        val sm = getSystemService(Context.STORAGE_SERVICE) as StorageManager
        for (vol in sm.storageVolumes) {
            try {
                val dirPath = vol.safeDirectoryPath
                val dir = dirPath?.let { File(it) }
                if (dir != null && dir.exists() && dir.canRead()) {
                    roots.add(dir)
                }
            } catch (_: Exception) { }
        }
        if (roots.isEmpty()) {
            roots.add(File("/storage/emulated/0"))
        }
        return roots
    }

    override fun onResume() {
        super.onResume()
        if (::fileAdapter.isInitialized) {
            val sig = FileListMetadataPreferenceManager.signature(this)
            val ext = ScrollingTextPreferenceManager.isShowFileExtensions(this)
            if ((lastListMetadataSig != null && lastListMetadataSig != sig) ||
                (lastShowFileExtensions != null && lastShowFileExtensions != ext)
            ) {
                fileAdapter.notifyDataSetChanged()
            }
            lastListMetadataSig = sig
            lastShowFileExtensions = ext
        }
        ProtectedFileStagingManager.syncAllPendingAsync(this) { syncedCount ->
            if (syncedCount > 0 && !isFinishing && !isDestroyed) {
                showSnackbar(getString(R.string.protected_file_synced_success))
            }
        }
    }

    private fun openFile(file: File) {
        za.kilowatch.ultimatefilemanager.viewer.ProtectedFileOpener.openFile(
            activity = this,
            scope = lifecycleScope,
            file = file,
            onFallbackExternal = { resolvedFile ->
                try {
                    val extension = resolvedFile.extension.lowercase()
                    val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
                    val uri: Uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", resolvedFile)
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, mimeType)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        za.kilowatch.ultimatefilemanager.viewer.MediaIntentHelper.attachMediaExtras(this, resolvedFile.name, resolvedFile.length(), mimeType)
                    }
                    if (intent.resolveActivity(packageManager) != null) {
                        startActivity(intent)
                    } else {
                        showSnackbar(getString(R.string.no_app_found_to_open_this_file_type))
                    }
                } catch (e: Exception) {
                    val msg = e.localizedMessage ?: e.javaClass.simpleName
                    showSnackbar(getString(R.string.unable_to_open_file_emessage, msg))
                }
            }
        )
    }

    private fun showSnackbar(message: String) {
        Snackbar.make(findViewById(R.id.main), message, Snackbar.LENGTH_SHORT)
            .setBackgroundTint(getColor(R.color.ufm_surface_variant))
            .setTextColor(getColor(R.color.ufm_text_primary))
            .show()
    }
}

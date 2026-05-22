package com.miktuga.sync

import android.os.AsyncTask
import android.os.Bundle
import android.view.View
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import com.miktuga.design.feedback.FeedbackLauncher
import java.io.File

class MainActivity : AppCompatActivity() {

    companion object {
        // Walk/copy ceiling — protects the UI thread (describeDir) and the AsyncTask
        // (collectFiles) from unbounded traversal on a misconfigured root. When this
        // cap is hit the user is told explicitly, instead of silently capping at 5000.
        const val WALK_LIMIT = 5000
    }

    private data class Profile(
        val label: String,
        val usbPath: String,
        val devicePath: String,
    )

    private val profileMusic = Profile(
        label = "Музыка",
        usbPath = "/storage/usbotg/usbotg-otg1/music",
        devicePath = "/sdcard/Music"
    )
    private val profileReports = Profile(
        label = "Отчёты",
        usbPath = "/storage/usbotg/usbotg-otg1/tugastore_reports",
        devicePath = "/sdcard/Documents/tugastore_reports"
    )

    private var currentProfile = profileMusic
    private var syncing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<TextView>(R.id.profileMusic).setOnClickListener { selectProfile(profileMusic) }
        findViewById<TextView>(R.id.profileReports).setOnClickListener { selectProfile(profileReports) }

        findViewById<AppCompatButton>(R.id.buttonToDevice).setOnClickListener {
            confirmSync(currentProfile.usbPath, currentProfile.devicePath, "USB → Устройство")
        }
        findViewById<AppCompatButton>(R.id.buttonToUsb).setOnClickListener {
            confirmSync(currentProfile.devicePath, currentProfile.usbPath, "Устройство → USB")
        }

        findViewById<View>(R.id.buttonOverflow).setOnClickListener(::showOverflowMenu)

        selectProfile(profileMusic)
    }

    private fun showOverflowMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add("Обратная связь")
        popup.setOnMenuItemClickListener {
            FeedbackLauncher.launch(this, packageName, appVersionName())
            true
        }
        popup.show()
    }

    private fun appVersionName(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "0.0.0"
    }.getOrDefault("0.0.0")

    private fun selectProfile(p: Profile) {
        currentProfile = p
        val music = findViewById<TextView>(R.id.profileMusic)
        val reports = findViewById<TextView>(R.id.profileReports)
        if (p == profileMusic) {
            music.setBackgroundResource(R.drawable.button_filled_teal)
            reports.setBackgroundResource(R.drawable.button_disabled)
        } else {
            music.setBackgroundResource(R.drawable.button_disabled)
            reports.setBackgroundResource(R.drawable.button_filled_teal)
        }
        refreshPaths()
    }

    override fun onResume() {
        super.onResume()
        refreshPaths()
    }

    private fun refreshPaths() {
        findViewById<TextView>(R.id.textUsbPath).text = currentProfile.usbPath
        findViewById<TextView>(R.id.textDevicePath).text = currentProfile.devicePath

        val usbStats = describeDir(File(currentProfile.usbPath))
        findViewById<TextView>(R.id.textUsbStats).text = usbStats.summary
        findViewById<View>(R.id.dotUsb).setBackgroundResource(
            if (usbStats.exists) R.drawable.status_dot_green else R.drawable.status_dot_gray
        )

        val devStats = describeDir(File(currentProfile.devicePath))
        findViewById<TextView>(R.id.textDeviceStats).text = devStats.summary
        findViewById<View>(R.id.dotDevice).setBackgroundResource(
            if (devStats.exists) R.drawable.status_dot_green else R.drawable.status_dot_orange
        )
    }

    private data class DirStats(val exists: Boolean, val fileCount: Int, val sizeMb: Long, val summary: String)

    private fun describeDir(dir: File): DirStats {
        if (!dir.exists()) return DirStats(false, 0, 0, "папка не существует")
        var count = 0
        var bytes = 0L
        val truncated = walk(dir) { f ->
            if (f.isFile) {
                count++
                bytes += f.length()
            }
        }
        val mb = bytes / (1024 * 1024)
        // Surface the WALK_LIMIT truncation to the user; otherwise an 8000-file
        // folder shows the same "5000 файлов" indefinitely with no hint that
        // sync would also miss the rest.
        val suffix = if (truncated) " (показаны первые $WALK_LIMIT)" else ""
        return DirStats(true, count, mb, "$count файлов · $mb МБ$suffix")
    }

    private fun walk(dir: File, action: (File) -> Unit): Boolean {
        val stack = ArrayDeque<File>().apply { add(dir) }
        var processed = 0
        while (stack.isNotEmpty() && processed < WALK_LIMIT) {
            val cur = stack.removeFirst()
            action(cur)
            if (cur.isDirectory) {
                cur.listFiles()?.forEach { stack.addLast(it) }
            }
            processed++
        }
        return stack.isNotEmpty()
    }

    private fun confirmSync(src: String, dst: String, label: String) {
        if (syncing) return
        val srcFile = File(src)
        if (!srcFile.exists()) {
            Toast.makeText(this, "Источник не существует: $src", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Синхронизация: $label")
            .setMessage("Скопировать файлы:\n\nИз: $src\nВ: $dst\n\nСуществующие с тем же размером будут пропущены.")
            .setPositiveButton("Начать") { _, _ -> startSync(srcFile, File(dst)) }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun startSync(src: File, dst: File) {
        syncing = true
        SyncTask(this).execute(src, dst)
    }

    private fun onSyncProgress(text: String) {
        findViewById<TextView>(R.id.textProgress).text = text
    }

    private fun onSyncFinished(copied: Int, skipped: Int, errors: Int, truncated: Boolean) {
        syncing = false
        val base = "Готово · скопировано: $copied · пропущено: $skipped · ошибок: $errors"
        val text = if (truncated) "$base · ограничено $WALK_LIMIT файлами" else base
        findViewById<TextView>(R.id.textProgress).text = text
        if (truncated) {
            Toast.makeText(
                this,
                "Скопированы первые $WALK_LIMIT файлов — остальные не вошли в этот запуск",
                Toast.LENGTH_LONG
            ).show()
        }
        refreshPaths()
    }

    private class SyncTask(activity: MainActivity) : AsyncTask<File, String, IntArray>() {
        private val ref = java.lang.ref.WeakReference(activity)

        override fun doInBackground(vararg dirs: File): IntArray {
            val src = dirs[0]
            val dst = dirs[1]
            if (!dst.exists()) dst.mkdirs()
            var copied = 0
            var skipped = 0
            var errors = 0

            val (files, truncated) = collectFiles(src)
            for ((i, f) in files.withIndex()) {
                val rel = f.absolutePath.removePrefix(src.absolutePath).removePrefix("/")
                val target = File(dst, rel)
                publishProgress("Копирую ${i + 1}/${files.size}: ${f.name}")
                try {
                    if (target.exists() && target.length() == f.length()) {
                        skipped++
                        continue
                    }
                    target.parentFile?.mkdirs()
                    f.copyTo(target, overwrite = true)
                    copied++
                } catch (e: Exception) {
                    errors++
                }
            }
            return intArrayOf(copied, skipped, errors, if (truncated) 1 else 0)
        }

        private fun collectFiles(dir: File): Pair<List<File>, Boolean> {
            val result = mutableListOf<File>()
            val stack = ArrayDeque<File>().apply { add(dir) }
            while (stack.isNotEmpty() && result.size < WALK_LIMIT) {
                val cur = stack.removeFirst()
                if (cur.isFile) result.add(cur)
                else cur.listFiles()?.forEach { stack.addLast(it) }
            }
            // truncated when we hit the cap AND there's still un-processed work in
            // the stack — otherwise we just happened to finish at the limit.
            return result to (result.size >= WALK_LIMIT && stack.isNotEmpty())
        }

        override fun onProgressUpdate(vararg values: String?) {
            ref.get()?.onSyncProgress(values[0] ?: "")
        }

        override fun onPostExecute(result: IntArray) {
            ref.get()?.onSyncFinished(result[0], result[1], result[2], result[3] == 1)
        }
    }
}

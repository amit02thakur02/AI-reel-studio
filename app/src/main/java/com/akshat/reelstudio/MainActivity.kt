package com.akshat.reelstudio

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.app.DownloadManager
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import android.app.Activity
import android.content.pm.PackageManager
import android.content.Intent
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import android.database.Cursor
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.ValueCallback
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var web: WebView
    private val permissionRequest = 4102
    private val audioPickerRequest = 4103
    private val videoPickerRequest = 4104
    private var pendingVideoCallback: ValueCallback<Array<Uri>>? = null
    private val updatePrefs by lazy { getSharedPreferences("app_update", MODE_PRIVATE) }
    private var updateReceiverRegistered = false
    private val updateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
            if (id == updatePrefs.getLong("download_id", -2L)) installDownloadedUpdate()
        }
    }
    private fun audioPermission(): String = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    private fun hasAudioPermission() = ContextCompat.checkSelfPermission(this, audioPermission()) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView?, filePathCallback: ValueCallback<Array<Uri>>?, fileChooserParams: FileChooserParams?): Boolean {
                pendingVideoCallback?.onReceiveValue(null)
                pendingVideoCallback = filePathCallback
                return try {
                    val intent = if (Build.VERSION.SDK_INT >= 33) {
                        Intent(MediaStore.ACTION_PICK_IMAGES).apply {
                            type = "video/*"
                            putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 20)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    } else {
                        Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "video/*"
                            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    }
                    startActivityForResult(intent, videoPickerRequest)
                    true
                } catch (_: Exception) {
                    pendingVideoCallback?.onReceiveValue(null)
                    pendingVideoCallback = null
                    false
                }
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                return url == null || !url.startsWith("https://ai-reel-studio-by-akshat.onrender.com/")
            }
        }
        web.addJavascriptInterface(AudioLibraryBridge(), "AndroidAudio")
        web.addJavascriptInterface(VideoExportBridge(), "AndroidExport")
        setContentView(web)
        web.loadUrl("https://ai-reel-studio-by-akshat.onrender.com")
        val updateFilter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(updateReceiver, updateFilter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(updateReceiver, updateFilter)
        updateReceiverRegistered = true
        checkForAppUpdate()
    }

    private fun checkForAppUpdate() {
        Thread {
            try {
                val connection = (URL("https://api.github.com/repos/amit02thakur02/AI-reel-studio/releases/latest").openConnection() as HttpURLConnection)
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "AI-Reel-Studio-Android")
                val json = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val release = JSONObject(json)
                val tag = release.optString("tag_name").removePrefix("v")
                val latestCode = tag.toLongOrNull() ?: return@Thread
                val currentCode = if (Build.VERSION.SDK_INT >= 28) packageManager.getPackageInfo(packageName, 0).longVersionCode else packageManager.getPackageInfo(packageName, 0).versionCode.toLong()
                if (latestCode <= currentCode) return@Thread
                val assets = release.optJSONArray("assets") ?: return@Thread
                var apkUrl: String? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    if (asset.optString("name").endsWith(".apk", true)) { apkUrl = asset.optString("browser_download_url"); break }
                }
                if (apkUrl.isNullOrBlank()) return@Thread
                runOnUiThread {
                    try {
                        val request = DownloadManager.Request(Uri.parse(apkUrl))
                            .setTitle("AI Reel Studio update")
                            .setDescription("Downloading version $tag")
                            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, "ai-reel-studio-update.apk")
                        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
                        val id = manager.enqueue(request)
                        updatePrefs.edit().putLong("download_id", id).putString("version", tag).apply()
                        Toast.makeText(this, "AI Reel Studio update downloading…", Toast.LENGTH_LONG).show()
                    } catch (_: Exception) { }
                }
            } catch (_: Exception) { }
        }.start()
    }

    private fun installDownloadedUpdate() {
        val id = updatePrefs.getLong("download_id", -1L)
        if (id < 0) return
        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val query = DownloadManager.Query().setFilterById(id)
        manager.query(query)?.use { cursor ->
            if (!cursor.moveToFirst()) return
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            if (status != DownloadManager.STATUS_SUCCESSFUL) return
        }
        val apk = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "ai-reel-studio-update.apk")
        if (!apk.exists() || apk.length() < 100000) return
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, "Allow app installs for AI Reel Studio to finish the update.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apk)
            val install = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(install)
            updatePrefs.edit().remove("download_id").apply()
        } catch (_: Exception) {
            Toast.makeText(this, "Could not open the update installer.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()) installDownloadedUpdate()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == videoPickerRequest) {
            val callback = pendingVideoCallback
            pendingVideoCallback = null
            if (callback == null) return
            if (resultCode != RESULT_OK || data == null) {
                callback.onReceiveValue(null)
                return
            }
            val selected = mutableListOf<Uri>()
            data.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) selected.add(clip.getItemAt(i).uri)
            } ?: data.data?.let { selected.add(it) }
            callback.onReceiveValue(if (selected.isEmpty()) null else selected.toTypedArray())
            return
        }
        if (requestCode != audioPickerRequest) return
        if (resultCode != RESULT_OK || data?.data == null) {
            web.evaluateJavascript("window.onNativeAudioPickerCancelled && window.onNativeAudioPickerCancelled()", null)
            return
        }
        try {
            val uri = data.data!!
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Android could not read the selected audio.")
            if (bytes.isEmpty()) throw IllegalStateException("The selected audio file is empty.")
            val mime = contentResolver.getType(uri) ?: "audio/mpeg"
            var name = "selected-music"
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) name = cursor.getString(0) ?: name
            }
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val payload = JSONObject().put("base64", encoded).put("mime", mime).put("name", name).toString()
            val js = "window.onNativeAudioSelected && window.onNativeAudioSelected(" + JSONObject.quote(payload) + ")"
            web.evaluateJavascript(js, null)
        } catch (error: Exception) {
            val message = JSONObject.quote(error.message ?: "Could not load the selected audio.")
            web.evaluateJavascript("window.onNativeAudioPickerError && window.onNativeAudioPickerError($message)", null)
        }
    }

    inner class AudioLibraryBridge {
        @JavascriptInterface fun pickAudio() {
            runOnUiThread {
                try {
                    val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "audio/*"
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivityForResult(pick, audioPickerRequest)
                } catch (_: Exception) {
                    try {
                        val open = Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "audio/*"
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivityForResult(open, audioPickerRequest)
                    } catch (error: Exception) {
                        val message = JSONObject.quote(error.message ?: "No audio picker is available.")
                        web.evaluateJavascript("window.onNativeAudioPickerError && window.onNativeAudioPickerError($message)", null)
                    }
                }
            }
        }
        @JavascriptInterface fun hasPermission(): Boolean = hasAudioPermission()
        @JavascriptInterface fun requestPermission() {
            runOnUiThread {
                if (!hasAudioPermission()) ActivityCompat.requestPermissions(this@MainActivity, arrayOf(audioPermission()), permissionRequest)
            }
        }
        @JavascriptInterface fun listAudioTracks(): String {
            if (!hasAudioPermission()) return "[]"
            val result = JSONArray()
            val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.MIME_TYPE)
            val sort = MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC"
            val cursor: Cursor? = contentResolver.query(collection, projection, MediaStore.Audio.Media.IS_MUSIC + "!=0", null, sort)
            cursor?.use {
                val idCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durationCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                while (it.moveToNext()) {
                    val id = it.getLong(idCol)
                    val item = JSONObject()
                    item.put("uri", MediaStore.Audio.Media.EXTERNAL_CONTENT_URI.buildUpon().appendPath(id.toString()).build().toString())
                    item.put("title", it.getString(titleCol) ?: "Unknown track")
                    item.put("artist", it.getString(artistCol) ?: "Unknown artist")
                    item.put("duration", it.getLong(durationCol))
                    item.put("size", it.getLong(sizeCol))
                    item.put("mime", it.getString(mimeCol) ?: "audio/mpeg")
                    result.put(item)
                }
            }
            return result.toString()
        }
        @JavascriptInterface fun readAudioBase64(uri: String): String {
            if (!hasAudioPermission()) return ""
            return try {
                val parsed = android.net.Uri.parse(uri)
                val bytes = contentResolver.openInputStream(parsed)?.use { it.readBytes() } ?: return ""
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            } catch (_: Exception) { "" }
        }
    }

    inner class VideoExportBridge {
        private var pendingVideoUri: Uri? = null
        private var pendingVideoOutput: java.io.OutputStream? = null
        private var pendingVideoName: String = ""

        @JavascriptInterface
        fun beginSaveVideo(requestedName: String, mimeType: String): String = synchronized(this) {
            try {
                cancelPendingSave()
                val safeName = requestedName.substringAfterLast('/').substringAfterLast('\\')
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                    .ifBlank { "akshat-reel.webm" }
                val mime = if (mimeType.startsWith("video/")) mimeType else "video/webm"
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Video.Media.MIME_TYPE, mime)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/AI Reel Studio")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }
                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
                val uri = contentResolver.insert(collection, values)
                    ?: throw IllegalStateException("Android could not create the video file.")
                try {
                    val output = contentResolver.openOutputStream(uri, "w")
                        ?: throw IllegalStateException("Android could not open the video file.")
                    pendingVideoUri = uri
                    pendingVideoOutput = output
                    pendingVideoName = safeName
                } catch (error: Exception) {
                    contentResolver.delete(uri, null, null)
                    throw error
                }
                JSONObject().put("ok", true).toString()
            } catch (error: Exception) {
                JSONObject().put("ok", false)
                    .put("error", error.message ?: "Could not start saving the video.")
                    .toString()
            }
        }

        @JavascriptInterface
        fun appendVideoChunk(encoded: String): Boolean = synchronized(this) {
            try {
                val output = pendingVideoOutput ?: return@synchronized false
                if (encoded.isBlank()) return@synchronized true
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                if (bytes.isEmpty()) return@synchronized false
                output.write(bytes)
                true
            } catch (_: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun finishSaveVideo(): String = synchronized(this) {
            val uri = pendingVideoUri
                ?: return@synchronized JSONObject().put("ok", false).put("error", "No video save is in progress.").toString()
            val name = pendingVideoName
            try {
                pendingVideoOutput?.flush()
                pendingVideoOutput?.close()
                pendingVideoOutput = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val completed = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                    contentResolver.update(uri, completed, null, null)
                }
                pendingVideoUri = null
                pendingVideoName = ""
                JSONObject().put("ok", true).put("name", name).put("uri", uri.toString()).toString()
            } catch (error: Exception) {
                try { pendingVideoOutput?.close() } catch (_: Exception) { }
                pendingVideoOutput = null
                contentResolver.delete(uri, null, null)
                pendingVideoUri = null
                pendingVideoName = ""
                JSONObject().put("ok", false)
                    .put("error", error.message ?: "Could not finish saving the video.")
                    .toString()
            }
        }

        @JavascriptInterface
        fun cancelSaveVideo() = synchronized(this) {
            cancelPendingSave()
        }

        private fun cancelPendingSave() {
            try { pendingVideoOutput?.close() } catch (_: Exception) { }
            pendingVideoOutput = null
            pendingVideoUri?.let { try { contentResolver.delete(it, null, null) } catch (_: Exception) { } }
            pendingVideoUri = null
            pendingVideoName = ""
        }
    }

    override fun onDestroy() {
        pendingVideoCallback?.onReceiveValue(null)
        pendingVideoCallback = null
        if (updateReceiverRegistered) { try { unregisterReceiver(updateReceiver) } catch (_: Exception) { } }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}

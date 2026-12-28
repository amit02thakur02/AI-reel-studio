package com.akshat.reelstudio

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.database.Cursor
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var web: WebView
    private val permissionRequest = 4102
    private fun audioPermission(): String = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    private fun hasAudioPermission() = ContextCompat.checkSelfPermission(this, audioPermission()) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                return url == null || !url.startsWith("https://ai-reel-studio-by-akshat.onrender.com/")
            }
        }
        web.addJavascriptInterface(AudioLibraryBridge(), "AndroidAudio")
        setContentView(web)
        web.loadUrl("https://ai-reel-studio-by-akshat.onrender.com")
    }

    inner class AudioLibraryBridge {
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

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}

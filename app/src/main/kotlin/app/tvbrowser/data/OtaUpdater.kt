package app.tvbrowser.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.tvbrowser.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class OtaRelease(
    val version: String,
    val apkUrl: String,
    val changelog: String = ""
)

@Singleton
class OtaUpdater @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdate(): OtaRelease? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/varunkumar898/Nil-/releases/latest")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val json = JSONObject(resp.body?.string() ?: return@withContext null)
                val tag = json.optString("tag_name").removePrefix("v")
                if (tag.isBlank() || tag == BuildConfig.VERSION_NAME) return@withContext null
                val bodyNotes = json.optString("body").trim()
                val assets = json.optJSONArray("assets") ?: JSONArray()
                var apkUrl = ""
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val url = asset.optString("browser_download_url")
                    if (url.endsWith(".apk") && url.startsWith("https://")) {
                        apkUrl = url
                        break
                    }
                }
                if (apkUrl.isEmpty()) null else OtaRelease(
                    version = tag,
                    apkUrl = apkUrl,
                    changelog = bodyNotes.ifBlank { "Performance, Nil Search, and TV remote improvements." }
                )
            }
        }.getOrNull()
    }

    suspend fun downloadAndInstall(release: OtaRelease): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val otaDir = File(context.cacheDir, "ota").apply { mkdirs() }
            val apkFile = File(otaDir, "nil-browser-${release.version}.apk")
            val req = Request.Builder().url(release.apkUrl).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false
                val body = resp.body ?: return@withContext false
                apkFile.outputStream().use { out ->
                    body.byteStream().copyTo(out)
                }
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

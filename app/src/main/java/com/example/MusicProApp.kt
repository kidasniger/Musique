package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.Options
import coil.size.pxOrElse
import com.example.data.local.MusicDatabase
import com.example.data.media.MediaStoreScanner
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.groq.AudioPreparer
import com.example.groq.GroqApi
import com.example.groq.GroqRepository
import com.example.lyrics.LrcLibApi
import com.example.lyrics.LyricsRepository
import com.example.lyrics.MusicBrainzApi
import com.example.lyrics.TrackIdentifier
import com.example.playback.EqualizerManager
import com.example.playback.PlaybackController
import com.example.updater.GitHubReleaseApi
import com.example.updater.UpdaterRepository
import com.example.util.NetworkMonitor
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: MusicDatabase by lazy { MusicDatabase.create(appContext) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(appContext) }
    val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(appContext) }
    val mediaStoreScanner: MediaStoreScanner by lazy { MediaStoreScanner(appContext) }

    val musicRepository: MusicRepository by lazy {
        MusicRepository(
            trackDao = database.trackDao(),
            playlistDao = database.playlistDao(),
            favoriteDao = database.favoriteDao(),
            playHistoryDao = database.playHistoryDao(),
            lyricsDao = database.lyricsDao(),
            searchHistoryDao = database.searchHistoryDao(),
            scanner = mediaStoreScanner
        )
    }

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val lrcLibOkHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "MusicPro/${BuildConfig.VERSION_NAME} (https://github.com/${BuildConfig.UPDATE_REPO})")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    private val whisperOkHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    private val groqApi: GroqApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.groq.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GroqApi::class.java)
    }

    private val whisperGroqApi: GroqApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.groq.com/")
            .client(whisperOkHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GroqApi::class.java)
    }

    private val lrcLibApi: LrcLibApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://lrclib.net/")
            .client(lrcLibOkHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(LrcLibApi::class.java)
    }

    private val musicBrainzApi: MusicBrainzApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://musicbrainz.org/")
            .client(lrcLibOkHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(MusicBrainzApi::class.java)
    }

    private val gitHubReleaseApi: GitHubReleaseApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubReleaseApi::class.java)
    }

    val groqRepository: GroqRepository by lazy {
        GroqRepository(
            groqApi = groqApi,
            whisperGroqApi = whisperGroqApi,
            prefsRepo = preferencesRepository,
            networkMonitor = networkMonitor,
            moshi = moshi
        )
    }

    val trackIdentifier: TrackIdentifier by lazy {
        TrackIdentifier(musicBrainzApi, groqRepository)
    }

    val audioPreparer: AudioPreparer by lazy {
        AudioPreparer(appContext)
    }

    val lyricsRepository: LyricsRepository by lazy {
        LyricsRepository(
            context = appContext,
            musicRepository = musicRepository,
            prefsRepo = preferencesRepository,
            lrcLibApi = lrcLibApi,
            trackIdentifier = trackIdentifier,
            networkMonitor = networkMonitor,
            moshi = moshi
        )
    }

    val updaterRepository: UpdaterRepository by lazy {
        UpdaterRepository(gitHubReleaseApi, networkMonitor)
    }

    val equalizerManager: EqualizerManager by lazy { EqualizerManager() }

    val playbackController: PlaybackController by lazy {
        PlaybackController(
            context = appContext,
            musicRepository = musicRepository,
            prefsRepository = preferencesRepository,
            equalizerManager = equalizerManager
        )
    }
}

class MusicProApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.musicRepository.startMediaStoreObserver(this, appScope)

        appScope.launch {
            val prefs = container.preferencesRepository.preferencesFlow.first()
            applyAppLanguage(prefs.appLanguage)

            val flagPrefs = getSharedPreferences("musicpro_runtime_flags", Context.MODE_PRIVATE)
            if (!flagPrefs.getBoolean("low_ram_lite_checked", false)) {
                flagPrefs.edit().putBoolean("low_ram_lite_checked", true).apply()
                val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val isLowRam = am != null && (am.isLowRamDevice || am.memoryClass <= 128)
                if (isLowRam && !prefs.glassLiteMode) {
                    container.preferencesRepository.setGlassLiteMode(true)
                }
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(100L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(AlbumArtThumbnailFetcher.Factory(this@MusicProApp))
            }
            .respectCacheHeaders(false)
            .build()
    }

    companion object {
        fun applyAppLanguage(language: AppLanguage) {
            val locales = if (language == AppLanguage.AUTO || language.tag.isBlank()) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(language.tag)
            }
            if (AppCompatDelegate.getApplicationLocales() != locales) {
                AppCompatDelegate.setApplicationLocales(locales)
            }
        }
    }
}

private class AlbumArtThumbnailFetcher(
    private val context: Context,
    private val uri: Uri,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val targetW = options.size.width.pxOrElse { 512 }.coerceIn(64, 1024)
        val targetH = options.size.height.pxOrElse { 512 }.coerceIn(64, 1024)

        val bitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                context.contentResolver.loadThumbnail(uri, Size(targetW, targetH), null)
            }.getOrNull()
        } else {
            null
        } ?: decodeSampledFromStream(targetW, targetH)

        return bitmap?.let { bmp ->
            DrawableResult(
                drawable = BitmapDrawable(context.resources, bmp),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        }
    }

    private fun decodeSampledFromStream(reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var inSample = 1
            val h = bounds.outHeight
            val w = bounds.outWidth
            if (h > reqH || w > reqW) {
                val halfH = h / 2
                val halfW = w / 2
                while ((halfH / inSample) >= reqH && (halfW / inSample) >= reqW) {
                    inSample *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = inSample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        }.getOrNull()
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != "content") return null
            val path = data.path.orEmpty()
            return if (data.authority == "media" && path.contains("albumart", ignoreCase = true)) {
                AlbumArtThumbnailFetcher(context, data, options)
            } else {
                null
            }
        }
    }
}

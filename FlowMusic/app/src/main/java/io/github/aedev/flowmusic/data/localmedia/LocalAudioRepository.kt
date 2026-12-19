package io.github.aedev.flowmusic.data.localmedia

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.flowmusic.data.model.MusicArtist
import io.github.aedev.flowmusic.data.model.MusicTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

object LocalMediaIds {
    const val PREFIX = "local_"

    fun isLocal(id: String): Boolean = id.startsWith(PREFIX)

    fun mediaStoreId(videoId: String): Long? =
        videoId.removePrefix(PREFIX).toLongOrNull()

    fun audioUri(videoId: String): Uri? =
        mediaStoreId(videoId)?.let {
            ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it)
        }
}

@Singleton
class LocalAudioRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val albumArtBase: Uri = Uri.parse("content://media/external/audio/albumart")
        private val filePaths = ConcurrentHashMap<String, String>()

        private val _tracks = MutableStateFlow<List<MusicTrack>>(emptyList())
        val tracks: StateFlow<List<MusicTrack>> = _tracks.asStateFlow()

        private val _hasPermission = MutableStateFlow(checkPermission())
        val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

        private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                refresh()
            }
        }

        init {
            if (_hasPermission.value) {
                registerObserver()
                refresh()
            }
        }

        fun checkPermission(): Boolean {
            val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
            return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }

        fun onPermissionResult(granted: Boolean) {
            _hasPermission.value = granted || checkPermission()
            if (_hasPermission.value) {
                registerObserver()
                refresh()
            }
        }

        fun filePathFor(videoId: String): String? = filePaths[videoId]

        fun refresh() {
            val granted = checkPermission()
            _hasPermission.value = granted
            if (!granted) {
                _tracks.value = emptyList()
                return
            }
            scope.launch {
                _tracks.value = queryLocalAudio()
            }
        }

        private fun registerObserver() {
            runCatching {
                context.contentResolver.registerContentObserver(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer,
                )
            }
        }

        private suspend fun queryLocalAudio(): List<MusicTrack> =
            withContext(Dispatchers.IO) {
                val results = mutableListOf<MusicTrack>()
                val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.ALBUM_ID,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.DATA,
                )
                val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 15000"
                val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

                runCatching {
                    context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                        val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                        val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                        val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                        val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                        val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                        val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idCol)
                            val videoId = "${LocalMediaIds.PREFIX}$id"
                            val rawTitle = cursor.getString(titleCol).orEmpty()
                            val displayName = cursor.getString(nameCol).orEmpty()
                            val title = rawTitle.ifBlank { displayName.substringBeforeLast('.') }.ifBlank { "Unknown Track" }
                            val rawArtist = cursor.getString(artistCol).orEmpty()
                            val artist = if (rawArtist.equals("<unknown>", ignoreCase = true) || rawArtist.isBlank()) {
                                "Unknown Artist"
                            } else {
                                rawArtist
                            }
                            val album = cursor.getString(albumCol).orEmpty()
                            val albumId = cursor.getLong(albumIdCol)
                            val durationSec = (cursor.getLong(durationCol) / 1000L).toInt().coerceAtLeast(0)
                            val contentUri = ContentUris.withAppendedId(collection, id).toString()
                            val artUri = ContentUris.withAppendedId(albumArtBase, albumId).toString()

                            if (dataCol >= 0) {
                                cursor.getString(dataCol)?.takeIf { it.isNotBlank() }?.let { path ->
                                    filePaths[videoId] = path
                                }
                            }

                            results.add(
                                MusicTrack(
                                    videoId = videoId,
                                    title = title,
                                    artist = artist,
                                    thumbnailUrl = artUri,
                                    duration = durationSec,
                                    album = album,
                                    artists = listOf(MusicArtist(artist, null)),
                                    isLocal = true,
                                    localUri = contentUri,
                                ),
                            )
                        }
                    }
                }
                results
            }
    }

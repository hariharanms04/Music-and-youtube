package io.github.aedev.raivotube.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational

object PictureInPictureHelper {
    const val ACTION_PIP_CONTROL = "io.github.aedev.raivotube.PIP_CONTROL"
    const val EXTRA_CONTROL_TYPE = "control_type"
    const val CONTROL_TYPE_PLAY_PAUSE = 1
    const val CONTROL_TYPE_REWIND = 2
    const val CONTROL_TYPE_FORWARD = 3

    fun isSupported(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    fun buildParams(
        context: Context,
        isPlaying: Boolean,
        autoEnter: Boolean,
        sourceRectHint: Rect? = null,
    ): PictureInPictureParams {
        val actions = listOf(
            createAction(
                context = context,
                requestCode = CONTROL_TYPE_REWIND,
                iconRes = android.R.drawable.ic_media_rew,
                title = "Rewind 10s",
                controlType = CONTROL_TYPE_REWIND,
            ),
            createAction(
                context = context,
                requestCode = CONTROL_TYPE_PLAY_PAUSE,
                iconRes = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                title = if (isPlaying) "Pause" else "Play",
                controlType = CONTROL_TYPE_PLAY_PAUSE,
            ),
            createAction(
                context = context,
                requestCode = CONTROL_TYPE_FORWARD,
                iconRes = android.R.drawable.ic_media_ff,
                title = "Forward 10s",
                controlType = CONTROL_TYPE_FORWARD,
            ),
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(actions)

        if (sourceRectHint != null && !sourceRectHint.isEmpty) {
            builder.setSourceRectHint(sourceRectHint)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter && isPlaying)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    fun updateParams(
        activity: Activity,
        isPlaying: Boolean,
        autoEnter: Boolean,
        sourceRectHint: Rect? = null,
    ) {
        if (!isSupported(activity)) return
        runCatching {
            activity.setPictureInPictureParams(
                buildParams(activity, isPlaying, autoEnter, sourceRectHint)
            )
        }
    }

    fun enterPip(
        activity: Activity,
        isPlaying: Boolean,
        sourceRectHint: Rect? = null,
    ): Boolean {
        if (!isSupported(activity)) return false
        return runCatching {
            activity.enterPictureInPictureMode(
                buildParams(activity, isPlaying, autoEnter = false, sourceRectHint = sourceRectHint)
            )
        }.getOrDefault(false)
    }

    private fun createAction(
        context: Context,
        requestCode: Int,
        iconRes: Int,
        title: String,
        controlType: Int,
    ): RemoteAction {
        val intent = Intent(ACTION_PIP_CONTROL).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_CONTROL_TYPE, controlType)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return RemoteAction(
            Icon.createWithResource(context, iconRes),
            title,
            title,
            pendingIntent,
        )
    }
}

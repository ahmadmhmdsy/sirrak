package app.sirrak

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * 1.9 T6: the quick-settings tile. It does one thing — open Sirrak in a new, empty chat — so it holds
 * no inference, no foreground service and no permission; the tile binds only while the shade shows it.
 *
 * The tile never starts a conversation itself. It starts the Activity with [MainActivity.ACTION_NEW_CHAT],
 * and the Activity's one intake turns that into a request the chat screen drains once, which keeps a
 * tile tap and a share-sheet launch on the same path (and working on a cold start).
 */
class QuickChatTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = getString(R.string.qs_new_chat_label)
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    // The deprecated overload is unreachable on API 34+ (the guarded branch above uses the
    // PendingIntent form); lint's check cannot see through the version guard, so it is suppressed
    // here rather than leaving a release-gate failure.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_NEW_CHAT
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

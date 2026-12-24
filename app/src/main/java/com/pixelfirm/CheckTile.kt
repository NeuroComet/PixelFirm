package com.pixelfirm

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.text.format.DateUtils

/** Quick Settings tile: tap to check every channel now; the result arrives as a notification. */
class CheckTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val report = Store(this).loadReport()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= 29) {
                subtitle = report?.let {
                    "Checked " + DateUtils.getRelativeTimeSpanString(it.finishedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
                } ?: "Tap to check"
            }
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        CheckJob.runNow(this)
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            if (Build.VERSION.SDK_INT >= 29) subtitle = "Checking…"
            updateTile()
        }
    }
}

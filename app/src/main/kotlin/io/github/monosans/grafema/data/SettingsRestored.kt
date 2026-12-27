package io.github.monosans.grafema.data

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.runBlocking

/**
 * Android copies the settings to a new phone as they are. What is true only of the old one is left
 * behind here.
 */
class SettingsRestored : BackupAgent() {
    override fun onRestoreFinished() {
        runBlocking { preferences.updateData { it.withGesturesOf(Preferences()) } }
    }

    // The system copies whole files instead.
    override fun onBackup(
        oldState: ParcelFileDescriptor?,
        data: BackupDataOutput?,
        newState: ParcelFileDescriptor?
    ) = Unit

    override fun onRestore(
        data: BackupDataInput?,
        appVersionCode: Int,
        newState: ParcelFileDescriptor?
    ) = Unit
}

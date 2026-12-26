package com.example.tsuki.ui.player

import android.Manifest
import android.app.Activity
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.example.tsuki.R
import com.example.tsuki.playback.audio.AudioOutputPreference
import com.example.tsuki.playback.audio.BluetoothCodecMonitor
import kotlinx.coroutines.launch

@Composable
internal fun rememberBluetoothCodecRequest(preferred: AudioOutputPreference?): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun showUnavailable() {
        Toast.makeText(context, context.getString(R.string.bt_codec_unavailable), Toast.LENGTH_LONG).show()
    }

    fun readOrWarn() {
        scope.launch {
            if (BluetoothCodecMonitor.refreshNow(context, preferred) == null) showUnavailable()
        }
    }

    val associationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) readOrWarn()
    }

    fun readOrAssociate() {
        scope.launch {
            if (BluetoothCodecMonitor.refreshNow(context, preferred) != null) return@launch
            val address = BluetoothCodecMonitor.activeA2dpAddress(context, preferred)
            if (address == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                showUnavailable()
                return@launch
            }
            val started = associateHeadphones(
                context = context,
                address = address,
                onPending = { associationLauncher.launch(IntentSenderRequest.Builder(it).build()) },
                onFailure = ::showUnavailable
            )
            if (!started) showUnavailable()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) readOrAssociate() else showUnavailable()
    }

    return {
        if (BluetoothCodecMonitor.hasPermission(context)) {
            readOrAssociate()
        } else {
            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun associateHeadphones(
    context: Context,
    address: String,
    onPending: (IntentSender) -> Unit,
    onFailure: () -> Unit
): Boolean = runCatching {
    val manager = context.getSystemService(CompanionDeviceManager::class.java) ?: return false
    if (manager.myAssociations.any { it.deviceMacAddress?.toString().equals(address, ignoreCase = true) }) return false
    val request = AssociationRequest.Builder()
        .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(address).build())
        .setSingleDevice(true)
        .build()
    manager.associate(
        request,
        context.mainExecutor,
        object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) = onPending(intentSender)

            override fun onAssociationCreated(associationInfo: AssociationInfo) = Unit

            override fun onFailure(error: CharSequence?) = onFailure()
        }
    )
    true
}.getOrDefault(false)

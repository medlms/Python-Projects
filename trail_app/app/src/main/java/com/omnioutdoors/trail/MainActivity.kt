package com.omnioutdoors.trail

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import com.omnioutdoors.trail.ui.TrailNavHost
import com.omnioutdoors.trail.ui.theme.TrailTheme

class MainActivity : ComponentActivity() {

    private val hasLocation = mutableStateOf(false)

    /**
     * Foreground location first, and only that.
     *
     * Android will reject a request that asks for background location in the
     * same breath as foreground, and asking for everything up front is what
     * makes people deny the lot. Background is requested later, from the
     * lifeline screen, where the reason for it is on the screen next to the
     * prompt.
     */
    private val permissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        hasLocation.value = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestForegroundPermissions()

        setContent {
            TrailTheme {
                TrailNavHost(
                    graph = (application as TrailApplication).graph,
                    hasLocationPermission = hasLocation.value,
                    onRequestLocation = ::requestForegroundPermissions,
                )
            }
        }
    }

    private fun requestForegroundPermissions() {
        val wanted = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionRequest.launch(wanted.toTypedArray())
    }
}

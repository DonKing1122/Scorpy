package com.scorpy.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.scorpy.app.data.call.CallActions
import com.scorpy.app.data.call.CallSessionManager
import com.scorpy.app.ui.ScorpyRoot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var callSessionManager: CallSessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleCallIntent(intent)
        setContent {
            ScorpyRoot()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleCallIntent(intent)
    }

    /**
     * The Accept notification action opens this activity. Answering needs the microphone and a
     * foreground service that starts only from the foreground, so the call is accepted here when
     * the permission is already granted. Otherwise the call screen asks for it.
     */
    private fun handleCallIntent(intent: Intent?) {
        if (intent?.action != CallActions.ACTION_ACCEPT_CALL) return
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) callSessionManager.accept()
    }
}

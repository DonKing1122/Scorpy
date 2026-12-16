package com.scorpy.app

import android.app.Application
import com.scorpy.app.data.call.CallSessionManager
import com.scorpy.app.data.chat.ChatSessionManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ScorpyApp : Application() {

    @Inject
    lateinit var chatSessionManager: ChatSessionManager

    @Inject
    lateinit var callSessionManager: CallSessionManager

    override fun onCreate() {
        super.onCreate()
        chatSessionManager.start()
        callSessionManager.start()
    }
}


package com.example.ai_foodcoach

import android.app.Application
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

class FoodCoachApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) {

            // 開發測試版本使用 Debug Provider
            Firebase.appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )

            Log.d(
                "FOODCOACH_APPCHECK",
                "Firebase App Check：Debug 模式"
            )

        } else {

            // 正式版本使用 Play Integrity
            Firebase.appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )

            Log.d(
                "FOODCOACH_APPCHECK",
                "Firebase App Check：正式模式"
            )
        }
    }
}

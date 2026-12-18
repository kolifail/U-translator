package com.example

import android.app.Application
import com.example.core.UTranslateContainer

class UTranslateApplication : Application() {
    val container: UTranslateContainer by lazy { UTranslateContainer(this) }
}

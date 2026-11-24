package com.example.vibetuner

import android.app.Application
import com.example.vibetuner.di.TunerAppContainer

class VibeTunerApplication : Application() {
    val container: TunerAppContainer by lazy { TunerAppContainer(this) }
}

package de.fff.ccgt

import android.app.Application
import de.fff.ccgt.di.TunerAppContainer

class VibeTunerApplication : Application() {
    val container: TunerAppContainer by lazy { TunerAppContainer(this) }
}

package de.fff.ccgt

import android.app.Application
import de.fff.ccgt.di.TunerAppContainer

class TunerApplication : Application() {
    val container: TunerAppContainer by lazy { TunerAppContainer(this) }
}

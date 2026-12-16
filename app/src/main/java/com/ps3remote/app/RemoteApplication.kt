package com.ps3remote.app

import android.app.Application
import com.ps3remote.app.bluetooth.Ps3Link

/** La conexión vive con el proceso y no con la pantalla, para que sobreviva a cerrar la actividad. */
class RemoteApplication : Application() {
    val link by lazy { Ps3Link(this) }
}

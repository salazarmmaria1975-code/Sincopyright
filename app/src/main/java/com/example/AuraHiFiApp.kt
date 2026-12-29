package com.example

import android.app.Application
import com.example.data.AuraDatabase

class AuraHiFiApp : Application() {
    val database: AuraDatabase by lazy { AuraDatabase.getInstance(this) }
}

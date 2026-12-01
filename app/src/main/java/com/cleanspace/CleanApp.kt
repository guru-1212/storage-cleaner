package com.cleanspace

import android.app.Application
import com.cleanspace.data.CleanDb
import com.cleanspace.data.Settings

class CleanApp : Application() {
    val db: CleanDb by lazy { CleanDb.get(this) }
    val settings: Settings by lazy { Settings(this) }
}

package com.example

import android.app.Application
import com.example.data.LabRepository
import com.example.data.local.LabDatabase

class EdgeFpsLabApp : Application() {
    val database: LabDatabase by lazy { LabDatabase.getInstance(this) }
    val repository: LabRepository by lazy { LabRepository(database.testRecordDao()) }
}

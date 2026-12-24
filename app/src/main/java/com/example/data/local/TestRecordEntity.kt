package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "test_records")
data class TestRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long = System.currentTimeMillis(),
    /** One of: "FPS_MONITOR", "GLES_RAYMARCH", "GLES_OVERDRAW", "CPU_MEMORY", "VULKAN_PROBE", "INTERPOLATION_GPU", "PROJECTION_CAPTURE" */
    val category: String,
    val title: String,
    val preset: String,
    val durationSec: Double,
    val avgFps: Double,
    val minFps: Double,
    val onePercentLowFps: Double,
    val avgFrameTimeMs: Double,
    val p99FrameTimeMs: Double,
    val frameDrops: Int,
    val thermalStatusLabel: String,
    val ramDeltaMb: Double,
    val sourceKind: String,
    val notes: String
)

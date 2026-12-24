package com.example.benchmark

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real CPU floating-point + memory buffer copy bandwidth benchmark.
 * Executes deterministically without fabricating metrics.
 */
object CpuMemoryBench {
    suspend fun run(
        iterations: Int = 40,
        readRamMb: () -> Long,
        readThermalLabel: () -> String,
        onProgress: (Float) -> Unit
    ): CpuMemoryBenchResult = withContext(Dispatchers.Default) {
        val ramBefore = readRamMb()
        val copySizeBytes = 4 * 1024 * 1024 // 4 MB buffer
        val src = ByteArray(copySizeBytes) { (it and 0xFF).toByte() }
        val dst = ByteArray(copySizeBytes)
        val iterTimesMs = ArrayList<Double>(iterations)
        var acc = 0.0
        val benchStartNs = System.nanoTime()

        for (iter in 0 until iterations) {
            val t0 = System.nanoTime()

            // Memory copy pass (2 x 4MB = 8MB per iteration)
            System.arraycopy(src, 0, dst, 0, copySizeBytes)
            System.arraycopy(dst, 0, src, 0, copySizeBytes)

            // Floating point math load (~300k ops)
            var local = 1.0001 + iter * 0.0003
            for (k in 0 until 60_000) {
                val f = k * 0.001 + local
                local = sqrt(sin(f) * sin(f) + cos(f) * cos(f) + 0.01)
            }
            acc += local

            val dtMs = (System.nanoTime() - t0) / 1_000_000.0
            iterTimesMs.add(dtMs)
            onProgress((iter + 1).toFloat() / iterations.toFloat())
        }

        val totalSec = (System.nanoTime() - benchStartNs) / 1_000_000_000.0
        val sorted = iterTimesMs.sorted()
        val avgMs = iterTimesMs.average()
        val p99Ms = sorted[((sorted.size - 1) * 0.99).toInt().coerceAtLeast(0)]
        val totalCopiedMb = (iterations * 8.0) // 8 MB copied per iteration
        val bandwidthMbps = if (totalSec > 0.0) totalCopiedMb / totalSec else 0.0
        val totalOpsM = (iterations * 0.30) / totalSec.coerceAtLeast(0.001)
        val ramAfter = readRamMb()
        val ramDelta = (ramBefore - ramAfter).toDouble() // positive means more RAM used

        // Prevent dead-code elimination
        if (acc.isNaN()) throw IllegalStateException("NaN compute result")

        CpuMemoryBenchResult(
            durationSec = totalSec,
            avgComputeIterMs = avgMs,
            p99ComputeIterMs = p99Ms,
            memoryCopyMbps = bandwidthMbps,
            estimatedOpsPerSecM = totalOpsM,
            ramDeltaMb = ramDelta,
            thermalStatusAfter = readThermalLabel()
        )
    }
}

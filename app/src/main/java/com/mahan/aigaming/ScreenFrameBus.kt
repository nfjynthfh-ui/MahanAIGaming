package com.mahan.aigaming

/**
 * In-process bridge from the consented MediaProjection capture service to the
 * active Realtime voice client. Frames are never saved to disk.
 */
object ScreenFrameBus {
    @Volatile private var consumer: ((ByteArray) -> Unit)? = null
    @Volatile var captureActive: Boolean = false
        private set

    fun setConsumer(value: ((ByteArray) -> Unit)?) {
        consumer = value
    }

    fun hasConsumer(): Boolean = consumer != null

    fun setCaptureActive(value: Boolean) {
        captureActive = value
    }

    fun publish(jpeg: ByteArray) {
        if (!captureActive) return
        consumer?.invoke(jpeg)
    }
}

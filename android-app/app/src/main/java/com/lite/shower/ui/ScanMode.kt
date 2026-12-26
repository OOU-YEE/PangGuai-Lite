package com.lite.shower.ui

enum class ScanMode(val wire: String) {
    START("start"),
    ADD("add"),
    STOP("stop");

    companion object {
        fun fromWire(value: String?): ScanMode = when (value?.trim()?.lowercase()) {
            ADD.wire -> ADD
            STOP.wire -> STOP
            else -> START
        }
    }
}

package com.lite.shower.data

import com.lite.shower.BuildConfig

object Secrets {
    val secret: String get() = BuildConfig.API_SECRET
    val locSecret: String get() = BuildConfig.LOCATION_SECRET
}
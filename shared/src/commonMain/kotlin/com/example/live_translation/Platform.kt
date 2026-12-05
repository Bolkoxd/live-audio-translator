package com.example.live_translation

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform

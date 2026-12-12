package com.mohamed.mediaforge.domain.usecase

import com.mohamed.mediaforge.domain.model.MediaPlatform
import com.mohamed.mediaforge.domain.router.SmartUrlRouter
import com.mohamed.mediaforge.util.TextAndUrlUtils
import javax.inject.Inject

class DetectPlatformUseCase @Inject constructor(
    private val router: SmartUrlRouter
) {
    fun extractFirstUrl(rawInput: String): String? = TextAndUrlUtils.extractFirstUrl(rawInput)

    fun detectPlatform(rawInput: String): MediaPlatform =
        router.route(rawInput)?.platform ?: MediaPlatform.OTHER
}

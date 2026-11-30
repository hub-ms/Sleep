package com.soundsleeper.app.data.remote.dto.response

import kotlinx.serialization.Serializable

/** 최신 버전 응답. */
@Serializable
data class VersionResponse(
    val version: String
)


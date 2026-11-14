package com.soundsleeper.app.data.remote.dto.response

import kotlinx.serialization.Serializable

@Serializable
data class VersionResponse(
    val version: String
)


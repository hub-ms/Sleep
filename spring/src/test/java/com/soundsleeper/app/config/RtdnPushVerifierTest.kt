package com.soundsleeper.app.config

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class RtdnPushVerifierTest {

    @Test
    fun `rtdnAudience가 없으면 verify는 false를 반환한다`() {
        val props = GooglePlayProperties(
            packageName = "com.soundsleeper.app",
            rtdnAudience = null,
            rtdnAllowedServiceAccountEmail = null,
        )
        val verifier = RtdnPushVerifier(props)

        val result = verifier.verify("Bearer some-token")

        assertFalse(result)
    }

    @Test
    fun `null 또는 빈 헤더가 들어오면 verify는 false를 반환한다`() {
        val props = GooglePlayProperties(
            packageName = "com.soundsleeper.app",
            rtdnAudience = "https://api.somniwave-official.com/api/billing/rtdn",
            rtdnAllowedServiceAccountEmail = "google-play-rtdn-sa@somniwave.iam.gserviceaccount.com",
        )
        val verifier = RtdnPushVerifier(props)

        assertFalse(verifier.verify(null))
        assertFalse(verifier.verify(""))
        assertFalse(verifier.verify("   "))
    }
}

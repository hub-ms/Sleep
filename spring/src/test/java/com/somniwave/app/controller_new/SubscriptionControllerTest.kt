package com.somniwave.app.controller_new

import com.somniwave.app.config.JwtTokenProvider
import com.somniwave.app.config.KotlinxJsonConfig
import com.somniwave.app.data.remote.dto.response.EarlyBirdResponse
import com.somniwave.app.data.remote.dto.request.PurchaseVerifyRequest
import com.somniwave.app.data.remote.dto.response.SubscriptionResponse
import com.somniwave.app.exception.BillingException
import com.somniwave.app.service_new.SubscriptionService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.mockito.kotlin.eq
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.User
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 구독/결제 컨트롤러 스모크 테스트. [SubscriptionService]는 목으로 대체해 인증 가드와
 * [BillingException] → 상태코드 매핑만 검증한다. 실제 Google Play 검증·구독 판정 로직은
 * [com.somniwave.app.service_new.SubscriptionServiceTest]에서 다룬다.
 *
 * 인증 주입/[JwtTokenProvider] 목 처리 방식은 [AuthControllerTest]와 동일하다.
 */
@WebMvcTest(SubscriptionController::class)
@AutoConfigureMockMvc(addFilters = false)
@EnableWebSecurity
@Import(KotlinxJsonConfig::class)
class SubscriptionControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockitoBean
    private lateinit var earlyBirdService: com.somniwave.app.service_new.EarlyBirdService

    @MockitoBean
    private lateinit var subscriptionService: SubscriptionService

    @MockitoBean
    private lateinit var jwtTokenProvider: JwtTokenProvider

    private fun authenticateAs(userId: String) {
        val principal = User.withUsername(userId).password("").authorities(emptyList()).build()
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(principal, null, principal.authorities)
    }

    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `구독 상태 조회는 인증되지 않으면 403을 받는다`() {
        mockMvc.perform(get("/api/billing/status"))
            .andExpect(status().isForbidden)
    }

    @Test
    fun `구독 상태 조회는 인증된 사용자면 서비스 응답을 그대로 돌려준다`() {
        authenticateAs("1")
        `when`(subscriptionService.currentStatus(1L))
            .thenReturn(SubscriptionResponse(isPremium = true, productId = "somniwave_premium"))

        mockMvc.perform(get("/api/billing/status"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.isPremium").value(true))
            .andExpect(jsonPath("$.productId").value("somniwave_premium"))
    }

    @Test
    fun `이미 다른 계정에 묶인 구매 토큰은 409를 받는다`() {
        authenticateAs("1")
        val request = PurchaseVerifyRequest(productId = "somniwave_premium", purchaseToken = "tok-1")
        `when`(subscriptionService.verifyAndGrant(eq(1L), eq(request)))
            .thenThrow(BillingException.TokenAlreadyBound())

        mockMvc.perform(
            post("/api/billing/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"productId":"somniwave_premium","purchaseToken":"tok-1"}""")
        )
            .andExpect(status().isConflict)
    }

    @Test
    fun `만료된 구독 검증 시도는 410을 받는다`() {
        authenticateAs("1")
        val request = PurchaseVerifyRequest(productId = "somniwave_premium", purchaseToken = "tok-1")
        `when`(subscriptionService.verifyAndGrant(eq(1L), eq(request)))
            .thenThrow(BillingException.Expired())

        mockMvc.perform(
            post("/api/billing/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"productId":"somniwave_premium","purchaseToken":"tok-1"}""")
        )
            .andExpect(status().isGone)
    }
    @Test
    fun `기본값과 같은 필드도 응답에 빠지지 않는다 - 게스트 trialEligible`() {
        `when`(earlyBirdService.statusForGuest(eq("a".repeat(64)), org.mockito.kotlin.any()))
            .thenReturn(EarlyBirdResponse(eligible = true, endsAt = "2027-12-15T00:00:00Z", serverNow = "2026-12-15T00:00:00Z"))

        mockMvc.perform(
            post("/api/billing/early-bird/guest")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"deviceHash":"${"a".repeat(64)}"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.trialEligible").value(true))
    }

    @Test
    fun `기본값과 같은 필드도 응답에 빠지지 않는다 - 미구독 상태`() {
        authenticateAs("1")
        `when`(subscriptionService.currentStatus(1L)).thenReturn(SubscriptionResponse())

        mockMvc.perform(get("/api/billing/status"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.isPremium").value(false))
            .andExpect(jsonPath("$.status").value("NONE"))
            .andExpect(jsonPath("$.willRenew").value(false))
    }
}

package com.somniwave.app.config

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import javax.crypto.SecretKey
import java.util.Date

/** 앱 로그인 세션용 JWT를 발급·검증한다. subject와 `userId` 클레임에 사용자 ID를, `tokenType`에 access/refresh를 담는다. */
@Service
class JwtTokenProvider(
    private val jwtProperties: JwtProperties,
) {
    private val secretKey: SecretKey = Keys.hmacShaKeyFor(jwtProperties.secretKey.encodeToByteArray())
    private val logger = LoggerFactory.getLogger(JwtTokenProvider::class.java)

    /**
     * 보호된 API 호출에 쓰는 짧은 수명의 access 토큰을 발급한다.
     * @param reviewer 스토어 심사관 계정이면 true. `reviewer` 클레임이 붙고, 필터가 읽기 전용 권한으로 다룬다.
     */
    fun getAccessToken(userId: Long, reviewer: Boolean = false): String =
        buildToken(userId, "access", jwtProperties.accessTokenExpiry, reviewer)

    /** access 토큰 재발급(`POST /auth/refresh`)에 쓰는 긴 수명의 refresh 토큰을 발급한다. */
    fun getRefreshToken(userId: Long, reviewer: Boolean = false): String =
        buildToken(userId, "refresh", jwtProperties.refreshTokenExpiry, reviewer)

    private fun buildToken(userId: Long, tokenType: String, expiryMillis: Long, reviewer: Boolean): String {
        val now = System.currentTimeMillis()
        return Jwts.builder()
            .subject(userId.toString())
            .claim("userId", userId)
            .claim("tokenType", tokenType)
            .claim("app", "sleep-app-v1")
            .apply { if (reviewer) claim(REVIEWER_CLAIM, true) }
            .issuedAt(Date(now))
            .expiration(Date(now + expiryMillis))
            .signWith(secretKey)
            .compact()
    }

    /** 심사관 토큰인지. 서명이 틀리거나 만료된 토큰은 false. */
    fun isReviewer(token: String): Boolean =
        try {
            parseClaims(token)[REVIEWER_CLAIM] == true
        } catch (_: Exception) {
            false
        }

    /** 서명과 만료를 검사한다. 어떤 이유로든 파싱에 실패하면 false. */
    fun validateToken(token: String): Boolean {
        return try {
            parseClaims(token)
            true
        } catch (e: Exception) {
            logger.error("JWT 검증 실패: ${e.message}")
            false
        }
    }
    /** 토큰의 사용자 ID. `userId` 클레임을 우선하고 없으면 subject를 쓴다. 둘 다 없으면 예외. */
    fun extractUserId(token: String): Long {
        val claims = parseClaims(token)
        return (claims["userId"] as? Number)?.toLong()
            ?: claims.subject?.toLongOrNull()
            ?: throw IllegalArgumentException("토큰에 userId가 없습니다")
    }
    /** 만료까지 남은 시간(ms). 이미 만료됐거나 읽을 수 없으면 0. 로그아웃 시 블랙리스트 TTL로 쓴다. */
    fun getRemainingTime(token: String): Long {
        return try {
            val exp = parseClaims(token).expiration.time
            (exp - System.currentTimeMillis()).coerceAtLeast(0)
        } catch (_: Exception) {
            0L
        }
    }
    /** 서명을 검증하며 클레임을 꺼낸다. 만료·위조면 JJWT 예외를 던진다. */
    private fun parseClaims(token: String) =
        Jwts.parser()
            .verifyWith(secretKey)
            .build()
            .parseSignedClaims(token)
            .payload

    private companion object {
        const val REVIEWER_CLAIM = "reviewer"
    }
}

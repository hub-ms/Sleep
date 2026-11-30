package com.soundsleeper.app.controller_new

import com.soundsleeper.app.dto_new.request.NicknameUpdateRequest
import com.soundsleeper.app.service_new.UserService
import com.soundsleeper.app.data.remote.dto.response.UserResponse
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User
import org.springframework.web.bind.annotation.*

/** 로그인한 사용자 본인의 계정 정보 조회·수정 API. */
@RestController
@RequestMapping("/user")
class UserController(
    private val userService: UserService,
) {
    /**
     * 닉네임 길이·중복·변경 쿨다운처럼 사용자가 고칠 수 있는 거절은 그 이유가 화면까지
     * 가야 한다. 핸들러가 없으면 Spring 이 /error 로 포워드하면서 메시지가 사라지고,
     * 앱에는 본문 없는 5xx 만 남는다.
     */
    @ExceptionHandler(IllegalArgumentException::class)
    fun handleBadRequest(e: IllegalArgumentException): ResponseEntity<String> =
        ResponseEntity.badRequest().body(e.message)

    /** 닉네임 중복·변경 쿨다운처럼 현재 상태 때문에 거절한 요청은 409와 사용자용 문구로 돌려준다. */
    @ExceptionHandler(IllegalStateException::class)
    fun handleConflict(e: IllegalStateException): ResponseEntity<String> =
        ResponseEntity.status(HttpStatus.CONFLICT).body(e.message)

    /** AuthApi.getUserInfo */
    @GetMapping("/info")
    fun getUserInfo(@AuthenticationPrincipal principal: User?): ResponseEntity<UserResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        return ResponseEntity.ok(userService.getUserInfo(principal.username.toLong()))
    }

    /**
     * 닉네임 변경(계정 설정 화면). 길이 위반은 400, 중복·쿨다운은 409로 응답하며
     * 본문에 사용자에게 그대로 보여줄 문구를 담는다.
     */
    @PatchMapping("/nickname")
    fun updateNickname(
        @AuthenticationPrincipal principal: User?,
        @RequestBody request: NicknameUpdateRequest,
    ): ResponseEntity<UserResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        return ResponseEntity.ok(userService.updateNickname(principal.username.toLong(), request.nickname))
    }
}

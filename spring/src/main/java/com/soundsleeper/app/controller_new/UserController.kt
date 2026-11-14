package com.soundsleeper.app.controller_new

import com.soundsleeper.app.service_new.UserService
import com.soundsleeper.app.data.remote.dto.response.UserResponse
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User
import org.springframework.web.bind.annotation.*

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

    @ExceptionHandler(IllegalStateException::class)
    fun handleConflict(e: IllegalStateException): ResponseEntity<String> =
        ResponseEntity.status(HttpStatus.CONFLICT).body(e.message)

    /** AuthApi.getUserInfo */
    @GetMapping("/info")
    fun getUserInfo(@AuthenticationPrincipal principal: User?): ResponseEntity<UserResponse> {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        return ResponseEntity.ok(userService.getUserInfo(principal.username.toLong()))
    }

}
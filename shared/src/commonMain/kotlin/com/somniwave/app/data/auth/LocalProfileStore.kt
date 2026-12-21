package com.somniwave.app.data.auth

import com.russhwolf.settings.Settings
import com.somniwave.app.util.PreferencesKeys
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.somniwave.app.util.MemberNumberGenerator

/**
 * 기기에 두는 프로필 값: 회원번호.
 *
 * 회원번호는 서버가 발급한 CS 문의(카카오톡 채널)용 8자리 코드다. 로컬 DB(UserEntity)에 컬럼을 늘리면
 * 기존 설치본의 스키마가 깨지므로 settings 에 둔다.
 */
class LocalProfileStore(
    private val settings: Settings,
) {
    private val _memberNumber = MutableStateFlow(settings.getStringOrNull(PreferencesKeys.Profile.MEMBER_NUMBER))
    val memberNumber: StateFlow<String?> = _memberNumber.asStateFlow()

    /** 서버가 내려준 회원번호를 저장한다. null(구버전 서버 응답)이면 기존 값을 그대로 둔다. */
    fun saveMemberNumber(memberNumber: String?) {
        if (memberNumber.isNullOrBlank()) return
        settings.putString(PreferencesKeys.Profile.MEMBER_NUMBER, memberNumber)
        _memberNumber.value = memberNumber
    }

    /**
     * 게스트용 회원번호. 게스트는 서버 계정이 없어 서버 번호를 받을 수 없으므로 기기에서 한 번 만들어 둔다.
     * 서버 번호와 같은 32자(I·L·O·U 제외) 8자리라 카카오톡 채널 문의에서 똑같이 읽어 줄 수 있다.
     * 로그아웃·탈퇴해도 지우지 않는다(같은 기기의 게스트는 같은 번호).
     */
    fun guestMemberNumber(): String {
        settings.getStringOrNull(PreferencesKeys.Profile.GUEST_MEMBER_NUMBER)?.let { return it }
        val generated = MemberNumberGenerator.generate()
        settings.putString(PreferencesKeys.Profile.GUEST_MEMBER_NUMBER, generated)
        return generated
    }

    /** 로그아웃·탈퇴 때 회원번호를 지운다. */
    fun clearMemberNumber() {
        settings.remove(PreferencesKeys.Profile.MEMBER_NUMBER)
        _memberNumber.value = null
    }
}

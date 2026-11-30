package com.soundsleeper.app.platform

/** 문자열 암호화 저장 도우미(Android는 Keystore 키로 AES-GCM). 토큰 저장에 쓴다. */
interface SecureStorage {
    /** 평문을 암호화한 문자열로 바꾼다. */
    fun encrypt(plainText: String): String
    /** 암호문을 평문으로 되돌린다. 키가 바뀌었거나 깨졌으면 null. */
    fun decrypt(encryptedText: String): String?
}
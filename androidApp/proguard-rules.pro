# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# ─────────────────────────────────────────────────────────────────────
# 1. 크래시 리포트 및 디버깅 가독성
# ─────────────────────────────────────────────────────────────────────
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 제네릭 타입 정보 및 어노테이션 유지 (Ktor, kotlinx-serialization 필수)
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions
-keepattributes *Annotation*,RuntimeVisibleAnnotations,AnnotationDefault

# ─────────────────────────────────────────────────────────────────────
# 2. Kotlinx Serialization 최적화 및 안정성 (R8 Full Mode 대응)
# ─────────────────────────────────────────────────────────────────────
-keepattributes *Serializers*
-keep @kotlinx.serialization.Serializable class * {
    *;
}
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}

# ─────────────────────────────────────────────────────────────────────
# 3. 서드파티 SDK 및 플랫폼 연동
# ─────────────────────────────────────────────────────────────────────
# 카카오 SDK — Retrofit + Gson 반사(Reflection) 유지
-keep class com.kakao.sdk.**.model.* { <fields>; }
-keep class * extends com.google.gson.TypeAdapter

-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response

# OkHttp 경고 무시
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.*
-dontwarn org.openjsse.**

# Voyager (네비게이션): Screen 및 ScreenModel 유지
-keep class * implements cafe.adriel.voyager.core.screen.Screen { *; }
-keep class * extends cafe.adriel.voyager.core.model.ScreenModel { *; }

# TFLite (수면 단계 분류 모델): JNI 및 네이티브 메서드 유지
-keep class org.tensorflow.lite.** { *; }
-keep class org.tensorflow.** { native <methods>; }
-dontwarn org.tensorflow.lite.**

# Ktor 및 SLF4J 경고 방지
-dontwarn io.ktor.**
-dontwarn org.slf4j.**

# Credential Manager (구글 로그인/계정 연결): 리플렉션 팩토리 대응
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# SQLDelight 로컬 데이터베이스 엔티티 유지
-keep class com.soundsleeper.app.data.local.** { *; }

# WorkManager & Room Database (R8 최소화 대응)
-keep class androidx.work.impl.WorkDatabase { *; }
-keep class * extends androidx.work.impl.WorkDatabase { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.ListenableWorker { *; }
-keep class * extends androidx.work.InputMerger { *; }
-keep class androidx.work.impl.background.systemjob.SystemJobService { *; }
-keep class androidx.work.impl.background.systemalarm.ConstraintProxy* { *; }
-keep class androidx.work.impl.background.systemalarm.ConstraintProxyUpdateReceiver { *; }
-keep class androidx.work.impl.background.systemalarm.RescheduleReceiver { *; }
-keep class androidx.work.impl.utils.ForceStopRunnable$BroadcastReceiver { *; }

# ─────────────────────────────────────────────────────────────────────
# 4. R8 성능 최적화 플래그
# ─────────────────────────────────────────────────────────────────────
# 불필요한 로그 및 디버그 코드 제거 (선택적 최적화)
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}

# ─────────────────────────────────────────────────────────────────────
# 5. QA 시나리오 로그(SomniQA) 가독성
# ─────────────────────────────────────────────────────────────────────
# SCREEN 이벤트는 Voyager Screen 의 클래스명을, 실패 이벤트는 예외 클래스명을 남긴다.
# 이름만 보존하고(-keepnames) 축소·최적화는 그대로 허용한다.
-keepnames class * implements cafe.adriel.voyager.core.screen.Screen
-keepnames class * extends java.lang.Throwable

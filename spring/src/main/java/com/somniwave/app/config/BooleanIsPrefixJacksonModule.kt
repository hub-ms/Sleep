package com.somniwave.app.config

import org.springframework.stereotype.Component
import tools.jackson.databind.PropertyName
import tools.jackson.databind.cfg.MapperConfig
import tools.jackson.databind.introspect.Annotated
import tools.jackson.databind.introspect.AnnotatedMethod
import tools.jackson.databind.introspect.NopAnnotationIntrospector
import tools.jackson.databind.module.SimpleModule

/**
 * Kotlin boolean `isXxx` 프로퍼티를 JSON 에서도 `isXxx` 키로 내보낸다.
 *
 * Jackson 은 getter `isRestorable()` 을 자바 빈 규칙대로 `restorable` 로 이름 붙인다. 앱 DTO 는
 * `isRestorable`·`isPremium` 키만 읽으므로 키가 바뀌면 조용히 기본값으로 떨어진다(12-01 탈퇴 복구 반복 버그).
 * 서버 Jackson DTO 전체에 같은 규칙을 걸어 필드마다 @JsonProperty 를 붙이지 않아도 되게 한다.
 * 명시한 @JsonProperty 가 있으면 그것이 먼저다(보조 introspector 로 붙인다).
 *
 * 앱과 공유하는 @Serializable DTO 는 kotlinx.serialization 으로 나가 이미 `isXxx` 키를 쓴다.
 */
@Component
class BooleanIsPrefixJacksonModule : SimpleModule("BooleanIsPrefixNaming") {
    override fun setupModule(context: SetupContext) {
        super.setupModule(context)
        context.appendAnnotationIntrospector(BooleanIsPrefixIntrospector)
    }
}

internal object BooleanIsPrefixIntrospector : NopAnnotationIntrospector() {
    private fun readResolve(): Any = BooleanIsPrefixIntrospector

    override fun findNameForSerialization(config: MapperConfig<*>?, a: Annotated?): PropertyName? {
        val method = a as? AnnotatedMethod ?: return null
        val name = method.name
        val isBooleanGetter = method.parameterCount == 0 &&
            (method.rawReturnType == Boolean::class.javaPrimitiveType || method.rawReturnType == Boolean::class.javaObjectType)
        return if (isBooleanGetter && IS_PREFIX.matches(name)) PropertyName.construct(name) else null
    }

    private val IS_PREFIX = Regex("^is[A-Z].*")
}

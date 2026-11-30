package com.soundsleeper.app.util


/** 고정 크기 원형 버퍼. 가득 차면 가장 오래된 값을 덮어쓴다(소음·자이로 최근 표본 보관용). */
class CircularFloatBuffer(private val capacity: Int) {
    private val arr = FloatArray(capacity)
    private var head = 0
    private var size = 0

    /** 값을 넣는다. 가득 찼으면 가장 오래된 값을 밀어낸다. */
    fun add(value: Float) {
        val idx = (head + size) % capacity
        if(size < capacity) {
            arr[idx] = value
            size++
        } else {
            arr[head] = value
            head = (head + 1) % capacity
        }
    }
    /** 오래된 것부터 최근 순서의 복사본. */
    fun toList(): List<Float> {
        val list = ArrayList<Float>(size)
        for(i in 0 until size) {
            list.add(arr[(head + i) % capacity])
        }
        return list
    }
    /** 모두 비운다. */
    fun clear() {
        head = 0
        size = 0
    }
}

package com.somniwave.app.platform

/**
 * 클립보드에 복사하면 OS가 스스로 "복사됨" 안내를 띄우는지.
 * Android 13(API 33)부터는 시스템(삼성 One UI 포함)이 안내를 띄우고 앱이 끌 수 없다.
 * 이때 앱이 스낵바를 또 띄우면 안내가 두 번 나오므로, 앱 안내는 이 값이 false 일 때만 띄운다.
 */
expect val systemShowsClipboardConfirmation: Boolean

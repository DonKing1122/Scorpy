package com.scorpy.app.domain.locale

import com.scorpy.app.domain.model.AppLanguage

/** Applies the in-app language through AndroidX per-app locales. */
interface AppLocaleManager {
    suspend fun setLanguage(language: AppLanguage)
}

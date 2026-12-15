package com.scorpy.app.data.locale

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.scorpy.app.domain.locale.AppLocaleManager
import com.scorpy.app.domain.model.AppLanguage
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppCompatLocaleManager @Inject constructor() : AppLocaleManager {
    override suspend fun setLanguage(language: AppLanguage) {
        withContext(Dispatchers.Main.immediate) {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(language.tag),
            )
        }
    }
}

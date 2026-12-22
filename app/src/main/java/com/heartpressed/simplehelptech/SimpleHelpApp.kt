package com.heartpressed.simplehelptech

import android.app.Application
import com.heartpressed.simplehelptech.auth.AuthClient
import com.heartpressed.simplehelptech.auth.CookiePersistence
import com.heartpressed.simplehelptech.auth.PersistentCookieJar
import com.heartpressed.simplehelptech.auth.SecureStore
import com.heartpressed.simplehelptech.auth.SettingsRepository
import com.heartpressed.simplehelptech.console.ConsoleClient
import com.heartpressed.simplehelptech.toolbox.ToolboxClient

class SimpleHelpApp : Application() {
    lateinit var store: SecureStore
        private set
    lateinit var settings: SettingsRepository
        private set
    lateinit var persistence: CookiePersistence
        private set
    lateinit var cookieJar: PersistentCookieJar
        private set
    lateinit var auth: AuthClient
        private set
    lateinit var console: ConsoleClient
        private set
    lateinit var toolbox: ToolboxClient
        private set

    override fun onCreate() {
        super.onCreate()
        store = SecureStore(this)
        settings = SettingsRepository(store)
        persistence = CookiePersistence(store)
        cookieJar = PersistentCookieJar(persistence) {
            CookiePersistence.hostOf(settings.loadCredentials().serverURL)
        }
        auth = AuthClient(
            serverURLProvider = { settings.loadCredentials().serverURL },
            cookieJar = cookieJar,
            persistence = persistence,
        )
        console = ConsoleClient(auth)
        toolbox = ToolboxClient(auth)
        cookieJar.restore()
    }
}

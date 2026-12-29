package io.github.stephenjoy98.medicrx.cloud

import android.content.Context
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import io.github.stephenjoy98.common.names.Usernames
import io.github.stephenjoy98.medicrx.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.IOException

/**
 * The username, one for all the apps (app-common's [Usernames] and its server/). It lives apart from the shared list on purpose: a
 * product there never says who checked it, and here only what somebody chose to put their name on is known.
 */
object Names {
    lateinit var api: Usernames
        private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Before [Account.init], which says who's signed in. */
    fun init(context: Context) {
        api = Usernames(context, "medicrx", ::token)
        // The emulator test has a made-up service, and must never write to the real one.
        FirebaseGate.testNames?.let { api.address = it }
    }

    private suspend fun token(): String? = try {
        Account.user.value?.getIdToken(false)?.await()?.token
    } catch (e: FirebaseNetworkException) {
        throw IOException(e)
    } catch (e: FirebaseAuthException) {
        // Signed out from elsewhere, or the account is gone.
        null
    }

    /** Someone is signed in: their name may have been made, changed or deleted in another app. */
    fun signedIn() { scope.launch { api.refresh(); if (Account.user.value == null) forget() } }

    /** Nothing of this person's is left for the next one, who hasn't chosen to be named. */
    fun forget() {
        api.forget()
        Prefs.setShareNamed(false)
    }
}

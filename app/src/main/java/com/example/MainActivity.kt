package com.example

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppLang
import com.example.data.UserPreferences
import com.example.data.WangiRepository
import com.example.ui.AuthScreen
import com.example.ui.BiometricLockScreen
import com.example.ui.MainShell
import com.example.ui.WangiViewModel
import com.example.ui.signOutUser
import com.example.ui.theme.DompetWangiTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.WangiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private const val RELOCK_AFTER_BG_MS = 30_000L

private fun formatIdleDuration(minutes: Int, lang: AppLang): String {
    return when {
        minutes % 60 == 0 -> {
            val hours = minutes / 60
            if (lang == AppLang.EN) if (hours == 1) "1 hour" else "$hours hours"
            else "$hours jam"
        }
        else -> {
            if (lang == AppLang.EN) "$minutes minutes" else "$minutes menit"
        }
    }
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val userPrefs = UserPreferences(applicationContext)
        val repository = WangiRepository(applicationContext)

        setContent {
            val prefsState by userPrefs.prefsFlow.collectAsState(initial = null)
            val scope = rememberCoroutineScope()
            val context = LocalContext.current
            val credentialManager = remember(context) { CredentialManager.create(context) }
            val lifecycleOwner = LocalLifecycleOwner.current

            var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
            var sessionInitDone by remember { mutableStateOf(false) }
            var isSessionUnlocked by remember { mutableStateOf(false) }
            var lastStopElapsedMs by remember { mutableLongStateOf(0L) }
            var autoLogoutNotice by remember { mutableStateOf<String?>(null) }

            val latestPrefs by rememberUpdatedState(prefsState)
            val latestUser by rememberUpdatedState(currentUser)
            val latestUnlocked by rememberUpdatedState(isSessionUnlocked)

            fun checkAndHandleAutoLogout(
                user: FirebaseUser?,
                autoLogoutMinutes: Int,
                lastActiveAtMs: Long,
                lang: AppLang,
            ): Boolean {
                if (user == null || autoLogoutMinutes <= 0 || lastActiveAtMs <= 0L) return false
                val elapsed = System.currentTimeMillis() - lastActiveAtMs
                val limit = autoLogoutMinutes * 60_000L
                return if (elapsed >= limit) {
                    val label = formatIdleDuration(autoLogoutMinutes, lang)
                    autoLogoutNotice = if (lang == AppLang.EN) {
                        "Signed out automatically after $label of inactivity."
                    } else {
                        "Otomatis logout karena WangI tidak dibuka selama $label."
                    }
                    scope.launch { userPrefs.setLastActiveAtMs(0L) }
                    signOutUser(credentialManager, scope)
                    true
                } else {
                    false
                }
            }

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            // Initialize session state once DataStore has emitted: enforce idle auto-logout before unlocking.
            LaunchedEffect(prefsState) {
                val loaded = prefsState ?: return@LaunchedEffect
                if (!sessionInitDone) {
                    sessionInitDone = true
                    val expired = checkAndHandleAutoLogout(
                        user = currentUser,
                        autoLogoutMinutes = loaded.autoLogoutMinutes,
                        lastActiveAtMs = loaded.lastActiveAtMs,
                        lang = loaded.lang,
                    )
                    if (!expired) {
                        isSessionUnlocked = !loaded.biometricEnabled
                        if (currentUser != null && loaded.lastActiveAtMs == 0L) {
                            scope.launch { userPrefs.setLastActiveAtMs(System.currentTimeMillis()) }
                        }
                    }
                }
            }

            // Register lifecycle observer ONCE using rememberUpdatedState so updating lastActiveAtMs
            // never re-registers the observer (which previously replayed ON_START and caused a biometric loop).
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            lastStopElapsedMs = SystemClock.elapsedRealtime()
                            if (latestUser != null && latestUnlocked) {
                                val now = System.currentTimeMillis()
                                scope.launch { userPrefs.setLastActiveAtMs(now) }
                            }
                        }
                        Lifecycle.Event.ON_START -> {
                            val loaded = latestPrefs ?: return@LifecycleEventObserver
                            val stoppedAt = lastStopElapsedMs
                            lastStopElapsedMs = 0L
                            if (stoppedAt == 0L) return@LifecycleEventObserver

                            val user = latestUser ?: return@LifecycleEventObserver
                            val expired = checkAndHandleAutoLogout(
                                user = user,
                                autoLogoutMinutes = loaded.autoLogoutMinutes,
                                lastActiveAtMs = loaded.lastActiveAtMs,
                                lang = loaded.lang,
                            )
                            if (!expired) {
                                val awayMs = SystemClock.elapsedRealtime() - stoppedAt
                                if (loaded.biometricEnabled && latestUnlocked && awayMs >= RELOCK_AFTER_BG_MS) {
                                    isSessionUnlocked = false
                                }
                                if (latestUnlocked) {
                                    scope.launch { userPrefs.setLastActiveAtMs(System.currentTimeMillis()) }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val prefs = prefsState
            DompetWangiTheme(themeMode = prefs?.themeMode ?: ThemeMode.AUTO) {
                if (prefs == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(WangiTheme.colors.bg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.wangi_app_logo),
                            contentDescription = "WangI",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(24.dp)),
                        )
                    }
                } else {
                    val user = currentUser
                    when {
                        user == null -> {
                            AuthScreen(
                                lang = prefs.lang,
                                infoMsg = autoLogoutNotice,
                                onToggleLang = {
                                    val next = if (prefs.lang == AppLang.ID) AppLang.EN else AppLang.ID
                                    scope.launch { userPrefs.setLang(next) }
                                },
                                onAuthSuccess = {
                                    currentUser = Firebase.auth.currentUser
                                    autoLogoutNotice = null
                                    lastStopElapsedMs = 0L
                                    isSessionUnlocked = true
                                    sessionInitDone = true
                                    scope.launch { userPrefs.setLastActiveAtMs(System.currentTimeMillis()) }
                                },
                            )
                        }

                        prefs.biometricEnabled && !isSessionUnlocked -> {
                            BiometricLockScreen(
                                userEmail = user.email.orEmpty(),
                                lang = prefs.lang,
                                onUnlocked = {
                                    lastStopElapsedMs = 0L
                                    isSessionUnlocked = true
                                    scope.launch { userPrefs.setLastActiveAtMs(System.currentTimeMillis()) }
                                },
                                onSwitchAccount = {
                                    autoLogoutNotice = null
                                    lastStopElapsedMs = 0L
                                    scope.launch {
                                        userPrefs.setBiometricEnabled(false)
                                        userPrefs.setLastActiveAtMs(0L)
                                    }
                                    signOutUser(credentialManager, scope)
                                },
                            )
                        }

                        else -> {
                            key(user.uid) {
                                val vm: WangiViewModel = viewModel(
                                    key = user.uid,
                                    factory = remember(repository, user.uid) {
                                        object : ViewModelProvider.Factory {
                                            @Suppress("UNCHECKED_CAST")
                                            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                                return WangiViewModel(repository, user.uid) as T
                                            }
                                        }
                                    },
                                )
                                MainShell(
                                    vm = vm,
                                    userEmail = user.email.orEmpty(),
                                    prefs = prefs,
                                    onToggleLang = {
                                        val next = if (prefs.lang == AppLang.ID) AppLang.EN else AppLang.ID
                                        scope.launch { userPrefs.setLang(next) }
                                    },
                                    onToggleHideBalance = {
                                        scope.launch { userPrefs.setHideBalance(!prefs.hideBalance) }
                                    },
                                    onCycleTheme = {
                                        scope.launch { userPrefs.cycleTheme(prefs.themeMode) }
                                    },
                                    onSetBiometricEnabled = { enabled ->
                                        lastStopElapsedMs = 0L
                                        isSessionUnlocked = true
                                        scope.launch { userPrefs.setBiometricEnabled(enabled) }
                                    },
                                    onSetAutoLogoutMinutes = { minutes ->
                                        scope.launch {
                                            userPrefs.setAutoLogoutMinutes(minutes)
                                            userPrefs.setLastActiveAtMs(System.currentTimeMillis())
                                        }
                                    },
                                    onSignOut = {
                                        autoLogoutNotice = null
                                        lastStopElapsedMs = 0L
                                        scope.launch {
                                            userPrefs.setBiometricEnabled(false)
                                            userPrefs.setLastActiveAtMs(0L)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

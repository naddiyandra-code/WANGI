package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppLang
import com.example.data.UiPrefs
import com.example.data.UserPreferences
import com.example.data.WangiRepository
import com.example.ui.AuthScreen
import com.example.ui.MainShell
import com.example.ui.WangiViewModel
import com.example.ui.theme.DompetWangiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val userPrefs = UserPreferences(applicationContext)
        val repository = WangiRepository(applicationContext)

        setContent {
            val prefs by userPrefs.prefsFlow.collectAsState(initial = UiPrefs())
            val scope = rememberCoroutineScope()
            var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            DompetWangiTheme(themeMode = prefs.themeMode) {
                val user = currentUser
                if (user == null) {
                    AuthScreen(
                        lang = prefs.lang,
                        onToggleLang = {
                            val next = if (prefs.lang == AppLang.ID) AppLang.EN else AppLang.ID
                            scope.launch { userPrefs.setLang(next) }
                        },
                        onAuthSuccess = {
                            currentUser = Firebase.auth.currentUser
                        },
                    )
                } else {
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
                        )
                    }
                }
            }
        }
    }
}

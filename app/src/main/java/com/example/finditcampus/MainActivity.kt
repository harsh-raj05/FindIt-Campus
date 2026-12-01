package com.example.finditcampus

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.finditcampus.data.remote.FindItMessagingService
import com.example.finditcampus.ui.FindItCampusApp
import com.example.finditcampus.ui.screens.auth.AuthScreen
import com.example.finditcampus.ui.screens.auth.AuthViewModel
import com.example.finditcampus.ui.screens.splash.BrandedSplashScreen
import com.example.finditcampus.ui.theme.FindItCampusTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val notificationItemIdState = mutableStateOf<String?>(null)
    private val notificationClaimIdState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)

        setContent {
            FindItCampusTheme {
                val authViewModel: AuthViewModel = viewModel()
                val authUiState by authViewModel.uiState.collectAsStateWithLifecycle()
                val launchedFromNotification =
                    notificationItemIdState.value != null || notificationClaimIdState.value != null
                var showBrandedSplash by rememberSaveable {
                    mutableStateOf(!launchedFromNotification)
                }

                LaunchedEffect(Unit) {
                    if (showBrandedSplash) {
                        delay(1100L)
                        showBrandedSplash = false
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (authUiState.currentUser == null) {
                        AuthScreen(viewModel = authViewModel)
                    } else {
                        FindItCampusApp(
                            initialNotificationItemId = notificationItemIdState.value,
                            initialNotificationClaimId = notificationClaimIdState.value,
                            onNotificationHandled = {
                                notificationItemIdState.value = null
                                notificationClaimIdState.value = null
                            }
                        )
                    }

                    AnimatedVisibility(
                        visible = showBrandedSplash,
                        exit = fadeOut(animationSpec = tween(durationMillis = 350))
                    ) {
                        BrandedSplashScreen()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val itemId = intent?.getStringExtra(FindItMessagingService.EXTRA_ITEM_ID)
            ?: intent?.getStringExtra("itemId")
        val claimId = intent?.getStringExtra(FindItMessagingService.EXTRA_CLAIM_ID)
            ?: intent?.getStringExtra("claimId")

        if (!itemId.isNullOrBlank()) {
            notificationItemIdState.value = itemId
            intent?.removeExtra(FindItMessagingService.EXTRA_ITEM_ID)
            intent?.removeExtra("itemId")
        }
        if (!claimId.isNullOrBlank()) {
            notificationClaimIdState.value = claimId
            intent?.removeExtra(FindItMessagingService.EXTRA_CLAIM_ID)
            intent?.removeExtra("claimId")
        }
    }
}
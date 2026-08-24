package com.beworkall.medialocker.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.beworkall.medialocker.security.Session
import com.beworkall.medialocker.security.VaultState
import com.beworkall.medialocker.ui.screens.DecoyCover
import com.beworkall.medialocker.ui.screens.OnboardingScreen
import com.beworkall.medialocker.ui.screens.SettingsScreen
import com.beworkall.medialocker.ui.screens.UnlockScreen
import com.beworkall.medialocker.ui.screens.VaultScreen
import com.beworkall.medialocker.ui.screens.ViewerScreen
import com.beworkall.medialocker.vm.VaultViewModel

object Routes {
    const val UNLOCK = "unlock"
    const val VAULT = "vault"
    const val VIEWER = "viewer/{id}"
    const val SETTINGS = "settings"

    fun viewer(id: String) = "viewer/$id"
}

@Composable
fun LockerRoot() {
    val store = remember { Session.store() }
    val navController = rememberNavController()

    val setupComplete by store.setupComplete.collectAsState(initial = null)
    val decoyEnabled by store.decoyEnabled.collectAsState(initial = false)
    val tutorialSeen by store.tutorialSeen.collectAsState(initial = true)
    val disguise by store.disguiseIndex.collectAsState(initial = 0)
    val vaultState by Session.state.collectAsState()

    // The cover owns the first frame when it is armed. Nothing about the vault is
    // rendered — not even a lock screen — until the user gets past it.
    var coverPassed by remember { mutableStateOf(false) }

    // True once the NavHost has actually composed and set its graph.
    //
    // This is the whole reason 1.0.1 crashed on Samsung: finishing setup called
    // navigate() from a coroutine, and on that device the callback landed before the
    // NavHost had composed. NavController throws if it has no graph yet. Nothing in
    // this file navigates on a state change any more — the `when` below decides what
    // is on screen, and navigate() is only ever called from a user tap inside a screen
    // that is already part of the graph.
    var graphReady by remember { mutableStateOf(false) }

    LaunchedEffect(vaultState) {
        if (vaultState == VaultState.LOCKED && setupComplete == true) {
            coverPassed = false
            if (graphReady) {
                runCatching { navController.navigate(Routes.UNLOCK) { popUpTo(0) } }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (setupComplete) {
            null -> Box(Modifier.fillMaxSize())   // one frame while config loads

            // No navigation callback. When setup writes its completion flag this
            // branch simply stops being chosen, and the vault below composes with the
            // right start destination for whatever state the session is in.
            false -> OnboardingScreen(onFinished = {})

            true -> {
                // The cover only goes up once the owner has been shown the gesture and
                // practised it. Anything else risks locking someone out of their own
                // files behind a screen that looks like it is working correctly.
                if (decoyEnabled && tutorialSeen && !coverPassed &&
                    vaultState != VaultState.UNLOCKED
                ) {
                    DecoyCover(
                        disguiseIndex = disguise,
                        onReveal = { coverPassed = true }
                    )
                } else {
                    NavHost(
                        navController = navController,
                        startDestination = if (vaultState == VaultState.UNLOCKED)
                            Routes.VAULT else Routes.UNLOCK
                    ) {
                        composable(Routes.UNLOCK) {
                            LaunchedEffect(Unit) { graphReady = true }
                            UnlockScreen(
                                onUnlocked = {
                                    runCatching {
                                        navController.navigate(Routes.VAULT) { popUpTo(0) }
                                    }
                                }
                            )
                        }
                        composable(Routes.VAULT) {
                            LaunchedEffect(Unit) { graphReady = true }
                            val vm: VaultViewModel = viewModel()
                            VaultScreen(
                                viewModel = vm,
                                onOpenItem = { navController.navigate(Routes.viewer(it)) },
                                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                            )
                        }
                        composable(Routes.VIEWER) { backStack ->
                            val id = backStack.arguments?.getString("id").orEmpty()
                            ViewerScreen(
                                itemId = id,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Routes.SETTINGS) {
                            SettingsScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}

package com.mjolnir.tijori.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.mjolnir.tijori.ui.add.AddDocumentScreen
import com.mjolnir.tijori.ui.auth.AuthScreen
import com.mjolnir.tijori.ui.detail.DocumentDetailScreen
import com.mjolnir.tijori.ui.home.HomeScreen
import com.mjolnir.tijori.ui.settings.ChangePinScreen
import com.mjolnir.tijori.ui.settings.SettingsScreen

@Composable
fun TijoriNavHost(showAuthIntro: Boolean = false) {
    // Survives configuration changes and process death (keys are @Serializable).
    val backStack = rememberNavBackStack(HomeRoute)

    // First run only: offer Google sign-in once on top of Home. "Skip" just pops back.
    LaunchedEffect(Unit) { if (showAuthIntro) backStack.add(AuthRoute) }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        // Decorators give each entry its own saved state + its own ViewModel scope.
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<HomeRoute> { HomeScreen(
                    onAddClick = { backStack.add(AddRoute) },
                    onSettingsClick = { backStack.add(SettingsRoute) },
                    onDocumentClick = { backStack.add(DetailRoute(it)) },
                ) }
            entry<DetailRoute> { key ->
                DocumentDetailScreen(docId = key.docId, onBack = { backStack.removeLastOrNull() })
            }
            entry<SettingsRoute> {
                SettingsScreen(
                    onBack = { backStack.removeLastOrNull() },
                    onAccountClick = { backStack.add(AuthRoute) },
                    onChangePinClick = { backStack.add(ChangePinRoute) },
                )
            }
            entry<ChangePinRoute> { ChangePinScreen(onDone = { backStack.removeLastOrNull() }) }
            entry<AuthRoute> { AuthScreen(onClose = { backStack.removeLastOrNull() }) }
            entry<AddRoute> { AddDocumentScreen(onDone = { backStack.removeLastOrNull() }) }
        },
    )
}

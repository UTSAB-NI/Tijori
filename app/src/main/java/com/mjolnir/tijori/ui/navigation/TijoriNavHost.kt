package com.mjolnir.tijori.ui.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.mjolnir.tijori.ui.auth.AuthScreen
import com.mjolnir.tijori.ui.entries.category.CategoryScreen
import com.mjolnir.tijori.ui.entries.compare.CompareScreen
import com.mjolnir.tijori.ui.entries.detail.EntryDetailScreen
import com.mjolnir.tijori.ui.entries.editor.EditorPreset
import com.mjolnir.tijori.ui.entries.editor.EntryEditorScreen
import com.mjolnir.tijori.ui.entries.home.EntriesHomeScreen
import com.mjolnir.tijori.ui.entries.owner.NO_FOLDER_KEY
import com.mjolnir.tijori.ui.entries.owner.OwnerScreen
import com.mjolnir.tijori.ui.entries.person.PersonScreen
import com.mjolnir.tijori.ui.motion.LocalSharedTransitionScope
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.organize.CategoriesScreen
import com.mjolnir.tijori.ui.organize.CategoryFieldsScreen
import com.mjolnir.tijori.ui.organize.FoldersScreen
import com.mjolnir.tijori.ui.organize.PeopleScreen
import com.mjolnir.tijori.ui.settings.ChangePinScreen
import com.mjolnir.tijori.ui.settings.SettingsScreen

/**
 * Entry metadata for the two destinations whose main motion is a shared element (Add: the FAB
 * expands into the screen; Detail: cross-fade only, as no list row carries a matching shared key
 * now that the lists have no thumbnails). The rest of the screen cross-fades instead of sliding,
 * so the slide does not fight the shared bounds. Applies on push,
 * pop and predictive back; every other route keeps the global slides.
 */
private val sharedElementTransitions: Map<String, Any> =
    NavDisplay.transitionSpec { TijoriMotion.fadeThrough() } +
        NavDisplay.popTransitionSpec { TijoriMotion.fadeThrough() } +
        NavDisplay.predictivePopTransitionSpec { _ -> TijoriMotion.fadeThrough() }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun TijoriNavHost(showAuthIntro: Boolean = false) {
    // Survives configuration changes and process death (keys are @Serializable).
    val backStack = rememberNavBackStack(HomeRoute)

    // First run only: offer Google sign-in once on top of Home. "Skip" just pops back.
    LaunchedEffect(Unit) { if (showAuthIntro) backStack.add(AuthRoute) }

    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            NavDisplay(
                backStack = backStack,
                sharedTransitionScope = this,
                transitionSpec = { TijoriMotion.forward() },
                popTransitionSpec = { TijoriMotion.backward() },
                predictivePopTransitionSpec = { swipeEdge -> predictiveBackTransition(swipeEdge) },
                onBack = { backStack.removeLastOrNull() },
                // Decorators give each entry its own saved state + its own ViewModel scope.
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = entryProvider {
                    entry<HomeRoute> {
                        EntriesHomeScreen(
                            onAddClick = { backStack.add(AddRoute()) },
                            onSettingsClick = { backStack.add(SettingsRoute) },
                            onEntryClick = { backStack.add(EntryDetailRoute(it)) },
                            onCategoryClick = { backStack.add(CategoryRoute(it)) },
                            onPersonClick = { backStack.add(PersonRoute(it)) },
                        )
                    }
                    entry<PersonRoute> { key ->
                        PersonScreen(
                            personId = key.personId,
                            onBack = { backStack.removeLastOrNull() },
                            onCategoryClick = { backStack.add(OwnerRoute(it, key.personId)) },
                            onAddClick = { backStack.add(AddRoute(ownerId = key.personId)) },
                        )
                    }
                    entry<CategoryRoute> { key ->
                        CategoryScreen(
                            categoryId = key.categoryId,
                            onBack = { backStack.removeLastOrNull() },
                            onOwnerClick = { backStack.add(OwnerRoute(key.categoryId, it)) },
                            onAddClick = { ownerId -> backStack.add(AddRoute(key.categoryId, ownerId)) },
                        )
                    }
                    entry<OwnerRoute> { key ->
                        OwnerScreen(
                            categoryId = key.categoryId,
                            ownerId = key.ownerId,
                            folderKey = key.folderKey,
                            onBack = { backStack.removeLastOrNull() },
                            onEntryClick = { backStack.add(EntryDetailRoute(it)) },
                            onOpenSingle = { entryId ->
                                backStack.removeLastOrNull()
                                backStack.add(EntryDetailRoute(entryId))
                            },
                            onFolderClick = { backStack.add(OwnerRoute(key.categoryId, key.ownerId, it)) },
                            onCompare = { a, b -> backStack.add(CompareRoute(a, b)) },
                            onAddClick = {
                                val folderId = key.folderKey?.takeIf { it != NO_FOLDER_KEY }
                                backStack.add(AddRoute(key.categoryId, key.ownerId, folderId))
                            },
                        )
                    }
                    entry<CompareRoute> { key ->
                        CompareScreen(
                            entryIdA = key.entryIdA,
                            entryIdB = key.entryIdB,
                            onBack = { backStack.removeLastOrNull() },
                        )
                    }
                    entry<EntryDetailRoute>(metadata = sharedElementTransitions) { key ->
                        EntryDetailScreen(
                            entryId = key.entryId,
                            onBack = { backStack.removeLastOrNull() },
                            onEdit = { backStack.add(EditEntryRoute(it)) },
                            onAddAnother = { categoryId, ownerId, folderId ->
                                backStack.add(AddRoute(categoryId, ownerId, folderId))
                            },
                        )
                    }
                    entry<EditEntryRoute> { key ->
                        EntryEditorScreen(entryId = key.entryId, onDone = { backStack.removeLastOrNull() })
                    }
                    entry<SettingsRoute> {
                        SettingsScreen(
                            onBack = { backStack.removeLastOrNull() },
                            onAccountClick = { backStack.add(AuthRoute) },
                            onChangePinClick = { backStack.add(ChangePinRoute) },
                            onCategoriesClick = { backStack.add(CategoriesRoute) },
                            onPeopleClick = { backStack.add(PeopleRoute) },
                            onFoldersClick = { backStack.add(FoldersRoute) },
                        )
                    }
                    entry<CategoriesRoute> {
                        CategoriesScreen(
                            onBack = { backStack.removeLastOrNull() },
                            onFieldsClick = { backStack.add(CategoryFieldsRoute(it)) },
                        )
                    }
                    entry<CategoryFieldsRoute> { key ->
                        CategoryFieldsScreen(categoryId = key.categoryId, onBack = { backStack.removeLastOrNull() })
                    }
                    entry<PeopleRoute> { PeopleScreen(onBack = { backStack.removeLastOrNull() }) }
                    entry<FoldersRoute> { FoldersScreen(onBack = { backStack.removeLastOrNull() }) }
                    entry<ChangePinRoute> { ChangePinScreen(onDone = { backStack.removeLastOrNull() }) }
                    entry<AuthRoute> { AuthScreen(onClose = { backStack.removeLastOrNull() }) }
                    entry<AddRoute>(metadata = sharedElementTransitions) { key ->
                        EntryEditorScreen(
                            entryId = null,
                            onDone = { backStack.removeLastOrNull() },
                            preset = EditorPreset(key.categoryId, key.ownerId, key.folderId),
                        )
                    }
                },
            )
        }
    }
}

package antoni.kalorie.features.account

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import antoni.kalorie.KalorieApplication
import antoni.kalorie.core.auth.AppleSignInProvider
import antoni.kalorie.core.auth.AuthCommandProvider
import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.auth.GoogleSessionProvider
import antoni.kalorie.core.auth.GoogleSignInProvider
import antoni.kalorie.core.auth.MergeStatusReporting
import antoni.kalorie.core.auth.PendingMergeSnapshotStore
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import antoni.kalorie.core.networking.StorageDataProvider
import antoni.kalorie.core.usecases.DeleteAccountUseCase
import antoni.kalorie.core.usecases.FillEmptyProfileUseCase
import antoni.kalorie.core.usecases.LinkAppleUseCase
import antoni.kalorie.core.usecases.LinkCredentialUseCase
import antoni.kalorie.core.usecases.LinkGoogleUseCase
import antoni.kalorie.core.usecases.LinkOrMergeCredentialUseCase
import antoni.kalorie.core.usecases.MigrateAnonymousDataUseCase
import antoni.kalorie.core.usecases.ReauthenticateUseCase
import antoni.kalorie.core.usecases.SignInWithAppleUseCase
import antoni.kalorie.core.usecases.SignInWithGoogleUseCase
import antoni.kalorie.core.usecases.SignOutUseCase
import antoni.kalorie.core.utils.rememberDialogViewModelStoreOwner
import antoni.kalorie.features.onboarding.OnboardingSuppressionStore

class AccountConfigurator(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
    private val mergeStatusReporting: MergeStatusReporting,
) {

    // MARK: - Functions

    @Composable
    fun createView(onDismiss: () -> Unit) {
        val context = LocalContext.current.applicationContext
        val viewModel = viewModel(viewModelStoreOwner = rememberDialogViewModelStoreOwner()) {
            val authCommandProvider = AuthCommandProvider()
            val snapshotStore = PendingMergeSnapshotStore(context.filesDir)
            val onboardingSuppressionStore = OnboardingSuppressionStore(context)
            val currentActivityProvider = (context as KalorieApplication).currentActivityProvider
            val googleSignInProvider = GoogleSignInProvider(context, currentActivityProvider)
            val appleSignInProvider = AppleSignInProvider(currentActivityProvider)
            val migrateAnonymousData = MigrateAnonymousDataUseCase(
                dataProvider = dataProvider,
                authProvider = authProvider,
                authCommandProvider = authCommandProvider,
                snapshotStore = snapshotStore,
            )
            val linkOrMergeCredential = LinkOrMergeCredentialUseCase(
                authProvider = authProvider,
                authCommandProvider = authCommandProvider,
                migrateAnonymousData = migrateAnonymousData,
            )
            val linkCredential = LinkCredentialUseCase(
                authProvider = authProvider,
                authCommandProvider = authCommandProvider,
                snapshotStore = snapshotStore,
            )
            val fillEmptyProfile = FillEmptyProfileUseCase(
                authProvider = authProvider,
                authCommandProvider = authCommandProvider,
                dataProvider = dataProvider,
            )
            AccountViewModel(
                authProvider = authProvider,
                signOut = SignOutUseCase(
                    authCommandProvider = authCommandProvider,
                    snapshotStore = snapshotStore,
                    googleSessionProvider = GoogleSessionProvider(context),
                    onboardingSuppressionStore = onboardingSuppressionStore,
                ),
                signInWithApple = SignInWithAppleUseCase(
                    appleSignInProvider = appleSignInProvider,
                    linkOrMergeCredential = linkOrMergeCredential,
                    fillEmptyProfile = fillEmptyProfile,
                ),
                signInWithGoogle = SignInWithGoogleUseCase(
                    googleSignInProvider = googleSignInProvider,
                    linkOrMergeCredential = linkOrMergeCredential,
                    fillEmptyProfile = fillEmptyProfile,
                ),
                linkApple = LinkAppleUseCase(
                    appleSignInProvider = appleSignInProvider,
                    linkCredential = linkCredential,
                    fillEmptyProfile = fillEmptyProfile,
                ),
                linkGoogle = LinkGoogleUseCase(
                    googleSignInProvider = googleSignInProvider,
                    linkCredential = linkCredential,
                    fillEmptyProfile = fillEmptyProfile,
                ),
                deleteAccount = DeleteAccountUseCase(
                    dataProvider = dataProvider,
                    authProvider = authProvider,
                    authCommandProvider = authCommandProvider,
                    snapshotStore = snapshotStore,
                    storageProvider = StorageDataProvider(),
                    appleSignInProvider = appleSignInProvider,
                    onboardingSuppressionStore = onboardingSuppressionStore,
                ),
                reauthenticate = ReauthenticateUseCase(
                    appleSignInProvider = appleSignInProvider,
                    googleSignInProvider = googleSignInProvider,
                    authCommandProvider = authCommandProvider,
                    authProvider = authProvider,
                ),
                mergeStatusReporting = mergeStatusReporting,
            )
        }
        AccountView(viewModel = viewModel, onDismiss = onDismiss)
    }
}

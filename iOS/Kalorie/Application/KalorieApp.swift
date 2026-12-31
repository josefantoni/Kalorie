//
//  KalorieApp.swift
//  Kalorie
//
//  Created by Josef Antoni on 05.06.2024.
//

import SwiftUI
import FirebaseAppCheck
import FirebaseCore
import FirebaseCrashlytics
import GoogleSignIn

class AppDelegate: NSObject, UIApplicationDelegate {

    // MARK: - Properties

    private let tipTransactionObserver = TipTransactionObserver()

    // MARK: - Functions

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        #if DEBUG
        AppCheck.setAppCheckProviderFactory(AppCheckDebugProviderFactory())
        #else
        AppCheck.setAppCheckProviderFactory(AppAttestProviderFactory())
        #endif
        FirebaseApp.configure()
        tipTransactionObserver.start()
        URLCache.shared = URLCache(
            memoryCapacity: Constants.Storage.imageCacheMemoryBytes,
            diskCapacity: Constants.Storage.imageCacheDiskBytes
        )
        UISegmentedControl.appearance().selectedSegmentTintColor = UIColor(resource: .accent)
        UIRefreshControl.appearance().tintColor = UIColor(resource: .accent)
        UISegmentedControl.appearance().setTitleTextAttributes([.foregroundColor: UIColor.white], for: .selected)
        #if DEBUG
        Crashlytics.crashlytics().setCrashlyticsCollectionEnabled(false)
        #else
        Crashlytics.crashlytics().setCrashlyticsCollectionEnabled(true)
        #endif
        return true
    }
}

@main
enum AppLauncher {

    // MARK: - Functions

    static func main() {
        #if DEBUG
        // Unit tests are hosted by the app; launching it for real would create an anonymous account in production.
        if ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil {
            TestHostApp.main()
            return
        }
        #endif
        KalorieApp.main()
    }
}

#if DEBUG
struct TestHostApp: App {

    // MARK: - Body

    var body: some Scene {
        WindowGroup {
            Color.clear
        }
    }
}
#endif

struct KalorieApp: App {

    // MARK: - Properties

    @UIApplicationDelegateAdaptor(AppDelegate.self) var delegate
    @Environment(\.scenePhase) private var scenePhase
    @State private var maintainerClaimCache = MaintainerClaimCache()
    @StateObject private var versionGate = AppVersionGate(
        fetchMinimumVersion: FetchMinimumVersionUseCase(dataProvider: FirestoreDataProvider())
    )
    @StateObject private var authState = AuthStateObserver(
        resumePendingMerge: MigrateAnonymousDataUseCase(
            dataProvider: FirestoreDataProvider(),
            authProvider: AuthProvider(),
            authCommandProvider: AuthCommandProvider(),
            snapshotStore: PendingMergeSnapshotStore()
        )
    )

    // MARK: - Body

    var body: some Scene {
        WindowGroup {
            Group {
                if versionGate.isUpdateRequired {
                    UpdateRequiredView()
                } else {
                    authContent
                }
            }
            .dynamicTypeLimit()
            .task { await versionGate.check() }
            .onChange(of: scenePhase) { _, newPhase in
                if newPhase == .active {
                    Task { await versionGate.check() }
                }
            }
            .onAppear { UIKitDynamicTypeLimit.apply() }
            .onReceive(NotificationCenter.default.publisher(for: UIContentSizeCategory.didChangeNotification)) { _ in
                UIKitDynamicTypeLimit.apply()
            }
        }
    }

    // MARK: - Functions

    @ViewBuilder private var authContent: some View {
        switch authState.state {
        case .idle, .loading:
            LoaderIndicator()
        case .loaded:
            DashboardConfigurator(maintainerClaimCache: maintainerClaimCache)
                .createView(mergeStatusReporting: authState, versionGateStatus: versionGate)
                // Forces a full rebuild on every auth transition so no view model is reused
                // across users. Side effect: it also resets the Dashboard's transient state,
                // including the selected day, back to today on sign-in/sign-out.
                .id(authState.userId)
                .overlay {
                    if authState.isMerging {
                        mergingOverlay
                    }
                }
                .allowsHitTesting(!authState.isMerging)
                .onOpenURL { GIDSignIn.sharedInstance.handle($0) }
        case .error(let error):
            VStack(spacing: 16) {
                Text(L10n.Auth.errorSignInFailed)
                    .font(.headline)
                Text(error?.localizedDescription ?? L10n.Common.errorUnknown)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal)
                Button(L10n.Auth.buttonRetry) { authState.retry() }
            }
        }
    }

    private var mergingOverlay: some View {
        ZStack {
            Color.black.opacity(0.15).ignoresSafeArea()
            VStack(spacing: 16) {
                LoaderIndicator()
                Text(L10n.Auth.mergingMessage)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal)
            }
            .padding(24)
            .background(.regularMaterial, in: .rect(cornerRadius: 16))
            .padding(.horizontal, 40)
        }
    }
}

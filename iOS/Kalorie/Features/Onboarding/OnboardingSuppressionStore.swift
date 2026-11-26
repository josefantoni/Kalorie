//
//  OnboardingSuppressionStore.swift
//  Kalorie
//
//  Created by Josef Antoni on 27.11.2026.
//

import Foundation

protocol OnboardingSuppressionStoreProtocol: AnyObject {
    var isSuppressedForAnonymousUser: Bool { get set }
}

final class OnboardingSuppressionStore: OnboardingSuppressionStoreProtocol {

    // MARK: - Properties

    private let userDefaults: UserDefaults
    private let isSuppressedForAnonymousUserKey = "onboardingIsSuppressedForAnonymousUser"

    var isSuppressedForAnonymousUser: Bool {
        get { userDefaults.bool(forKey: isSuppressedForAnonymousUserKey) }
        set { userDefaults.set(newValue, forKey: isSuppressedForAnonymousUserKey) }
    }

    // MARK: - Init

    init(userDefaults: UserDefaults = .standard) {
        self.userDefaults = userDefaults
    }
}

#if DEBUG
final class OnboardingSuppressionStoreFake: OnboardingSuppressionStoreProtocol {

    // MARK: - Properties

    var isSuppressedForAnonymousUser: Bool

    // MARK: - Init

    init(isSuppressedForAnonymousUser: Bool = false) {
        self.isSuppressedForAnonymousUser = isSuppressedForAnonymousUser
    }
}
#endif

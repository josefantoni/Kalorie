//
//  OnboardingSkipToolbarItem.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import SwiftUI

struct OnboardingSkipToolbarItem: ToolbarContent {

    // MARK: - Properties

    var isDisabled = false
    let action: () -> Void

    // MARK: - Body

    var body: some ToolbarContent {
        ToolbarItem(placement: .topBarTrailing) {
            Button(L10n.Onboarding.buttonSkip, action: action)
                .disabled(isDisabled)
        }
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    NavigationStack {
        Color.clear
            .toolbar {
                OnboardingSkipToolbarItem {}
            }
    }
}
#endif

//
//  OnboardingWelcomeView.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import SwiftUI

struct OnboardingWelcomeView: View {

    // MARK: - Properties

    let onContinue: () -> Void

    // MARK: - Body

    var body: some View {
        OnboardingIntroView(
            greeting: L10n.Onboarding.welcomeGreeting,
            message: L10n.Onboarding.welcomeIntroGoal,
            footnote: L10n.Onboarding.welcomeFootnote,
            buttonTitle: L10n.Onboarding.welcomeButton,
            onContinue: onContinue
        )
        .background(Color(.systemGroupedBackground))
        .navigationBarTitleDisplayMode(.inline)
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    OnboardingWelcomeView {}
}
#endif

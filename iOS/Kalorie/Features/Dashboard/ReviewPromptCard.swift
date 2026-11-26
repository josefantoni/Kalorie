//
//  ReviewPromptCard.swift
//  Kalorie
//
//  Created by Josef Antoni on 22.11.2026.
//

import SwiftUI

struct ReviewPromptCard: View {

    // MARK: - Properties

    let onRate: () -> Void
    let onDismiss: () -> Void

    // MARK: - Body

    var body: some View {
        PromptCard(
            iconName: .heartFill,
            title: L10n.Dashboard.reviewPromptTitle,
            message: L10n.Dashboard.reviewPromptBody,
            actionTitle: L10n.Dashboard.reviewPromptActionRate,
            close: PromptCard.Close(accessibilityLabel: L10n.Dashboard.reviewPromptActionNotNow, handler: onDismiss),
            onAction: onRate
        )
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    ReviewPromptCard(onRate: {}) {}
        .padding()
}
#endif

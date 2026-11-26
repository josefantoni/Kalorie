//
//  DelayedActionPrompt.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import SwiftUI

struct DelayedActionPrompt {

    struct Action {
        let title: String
        let handler: () -> Void
    }

    // MARK: - Properties

    let iconName: BaseImageName
    let title: String
    let message: String
    let action: Action
    let onDismiss: () -> Void
}

extension View {

    // MARK: - Functions

    func delayedActionPrompt(_ prompt: DelayedActionPrompt?) -> some View {
        modifier(DelayedActionPromptModifier(prompt: prompt))
    }
}

private struct DelayedActionPromptModifier: ViewModifier {

    // MARK: - Properties

    let prompt: DelayedActionPrompt?

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    // MARK: - Functions

    func body(content: Content) -> some View {
        content
            .accessibilityHidden(prompt != nil)
            .overlay {
                if let prompt {
                    DelayedActionPromptView(prompt: prompt)
                        .transition(.opacity)
                }
            }
            .animation(reduceMotion ? nil : .easeInOut(duration: 0.25), value: prompt != nil)
    }
}

private struct DelayedActionPromptView: View {

    // MARK: - Properties

    let prompt: DelayedActionPrompt

    @State private var isActionEnabled = false
    @AccessibilityFocusState private var isTextFocused: Bool

    private let maxWidth: CGFloat = 400

    // MARK: - Body

    var body: some View {
        ZStack {
            Color.black.opacity(0.4)
                .ignoresSafeArea()
                .accessibilityHidden(true)
            PromptCard(
                iconName: prompt.iconName,
                title: prompt.title,
                message: prompt.message,
                actionTitle: prompt.action.title,
                actionDelay: isActionEnabled ? nil : DelayedActionPromptViewModel.buttonDelay,
                close: PromptCard.Close(accessibilityLabel: L10n.Common.buttonCancel, handler: prompt.onDismiss),
                textFocus: $isTextFocused,
                onAction: prompt.action.handler
            )
            .frame(maxWidth: maxWidth)
            .padding()
        }
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape, prompt.onDismiss)
        .task {
            isTextFocused = true
            let viewModel = DelayedActionPromptViewModel()
            await viewModel.onAppear()
            // No focus move or announcement here: either would cut VoiceOver off in the middle of the message.
            isActionEnabled = viewModel.areButtonsEnabled
        }
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    Color.clear.delayedActionPrompt(
        DelayedActionPrompt(
            iconName: .dailyGoal,
            title: "Skip the daily goal?",
            message: "Without a daily goal you will not see the daily circle or your macro progress.",
            action: DelayedActionPrompt.Action(title: "OK") {}
        ) {}
    )
}
#endif

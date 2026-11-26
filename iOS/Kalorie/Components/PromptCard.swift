//
//  PromptCard.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import SwiftUI

struct PromptCard: View {

    // MARK: - Properties

    let iconName: BaseImageName
    let title: String
    let message: String
    let actionTitle: String
    var actionDelay: Duration?
    var close: Close?
    var textFocus: AccessibilityFocusState<Bool>.Binding?
    let onAction: () -> Void

    private let cornerRadius: CGFloat = 24
    private let badgeSize: CGFloat = 36
    private let closeSize: CGFloat = 44
    private let actionHeight: CGFloat = 44

    // MARK: - Types

    struct Close {
        let accessibilityLabel: String
        let handler: () -> Void
    }

    // MARK: - Body

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            // The close button is laid over the text, so that combining the text for VoiceOver cannot swallow it.
            text
                .overlay(alignment: .topTrailing) {
                    if let close {
                        closeButton(close)
                    }
                }
            action
                .frame(maxWidth: .infinity, alignment: .trailing)
        }
        .padding(16)
        .background(Color.accentSecondary, in: .rect(cornerRadius: cornerRadius))
        // accentSecondary is translucent; this keeps the card looking the same over a dimmed screen.
        .background(Color(.systemGroupedBackground), in: .rect(cornerRadius: cornerRadius))
    }

    // MARK: - Functions

    @ViewBuilder private var action: some View {
        if let actionDelay {
            CountdownRing(duration: actionDelay)
                .frame(height: actionHeight)
                .padding(.horizontal, 12)
                .accessibilityElement()
                .accessibilityLabel(actionTitle)
                .accessibilityAddTraits(.isButton)
                .disabled(true)
        } else {
            Button(action: onAction) {
                Text(actionTitle)
                    .fontWeight(.bold)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 12)
                    .frame(minHeight: actionHeight)
            }
            .buttonStyle(.glass(.regular.tint(.accentColor)))
        }
    }

    @ViewBuilder private var text: some View {
        let content = VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                Image(systemName: iconName.rawValue)
                    .font(.body.weight(.semibold))
                    .foregroundStyle(.white)
                    .frame(width: badgeSize, height: badgeSize)
                    .background(Color.accentColor, in: .circle)
                    .accessibilityHidden(true)
                Text(title)
                    .font(.headline)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if close != nil {
                    Color.clear
                        .frame(width: closeSize, height: closeSize)
                }
            }
            Text(message)
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .fixedSize(horizontal: false, vertical: true)
        }
        if let textFocus {
            content
                .accessibilityElement(children: .combine)
                .accessibilityFocused(textFocus)
        } else {
            content
        }
    }

    private func closeButton(_ close: Close) -> some View {
        Button(action: close.handler) {
            Image(systemName: BaseImageName.close.rawValue)
                .font(.body.weight(.semibold))
                .foregroundStyle(.primary)
                .frame(width: closeSize, height: closeSize)
                .contentShape(Rectangle())
        }
        .buttonStyle(.borderless)
        .accessibilityLabel(close.accessibilityLabel)
    }
}

// MARK: - CountdownRing

private struct CountdownRing: View {

    // MARK: - Properties

    let duration: Duration

    @State private var progress: CGFloat = 0

    private let size: CGFloat = 28
    private let lineWidth: CGFloat = 4

    // MARK: - Body

    var body: some View {
        ZStack {
            Circle()
                .stroke(Color.accentColor.opacity(0.25), lineWidth: lineWidth)
            Circle()
                .trim(from: 0, to: progress)
                .stroke(Color.accentColor, style: StrokeStyle(lineWidth: lineWidth, lineCap: .round))
                .rotationEffect(.degrees(-90))
        }
        .frame(width: size, height: size)
        .onAppear {
            withAnimation(.linear(duration: duration / .seconds(1))) {
                progress = 1
            }
        }
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    PromptCard(
        iconName: .dailyGoal,
        title: "Skip the daily goal?",
        message: "Without a daily goal you will not see the daily circle or your macro progress.",
        actionTitle: "OK",
        close: PromptCard.Close(accessibilityLabel: "Cancel") {}
    ) {}
    .padding()
}
#endif

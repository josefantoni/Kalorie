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
    var message: String?
    var input: Input?
    let actionTitle: String
    var isActionDestructive = false
    var isActionDestructiveSecondary = false
    var actionDelay: Duration?
    var secondaryAction: SecondaryAction?
    var close: Close?
    var textFocus: AccessibilityFocusState<Bool>.Binding?
    let onAction: () -> Void

    private let cornerRadius: CGFloat = 24
    private let spacing: CGFloat = 12
    private let badgeSize: CGFloat = 36
    private let closeSize: CGFloat = 44
    private let actionHeight: CGFloat = 44
    private let counterSpacing: CGFloat = 8

    private var isDelayed: Bool { actionDelay != nil }
    private var actionsAlignment: Alignment { secondaryAction == nil && input == nil ? .trailing : .center }

    // MARK: - Types

    struct Input {
        let placeholder: String
        let text: Binding<String>
        var maxLength: Int?

        // Counted as the use cases and the rules count it: trimmed, in UTF-16 code units.
        var length: Int { trimmedText.utf16.count }
        var isOverLimit: Bool { maxLength.map { length > $0 } ?? false }
        var isSubmittable: Bool { !trimmedText.isEmpty && !isOverLimit }

        private var trimmedText: String { text.wrappedValue.trimmingCharacters(in: .whitespacesAndNewlines) }
    }

    struct SecondaryAction {
        let title: String
        var isDestructive = false
        let handler: () -> Void
    }

    struct Close {
        let accessibilityLabel: String
        let handler: () -> Void
    }

    // MARK: - Body

    var body: some View {
        VStack(alignment: .leading, spacing: spacing) {
            // The close button is laid over the text, so that combining the text for VoiceOver cannot swallow it.
            text
                .overlay(alignment: .topTrailing) {
                    if let close {
                        closeButton(close)
                            .hidden(whileDelayed: isDelayed)
                    }
                }
            if let input {
                PromptInputField(input: input)
            }
            actions
                .hidden(whileDelayed: isDelayed)
                .frame(maxWidth: .infinity, alignment: actionsAlignment)
                .overlay(alignment: actionsAlignment) {
                    if let actionDelay {
                        countdown(actionDelay)
                    }
                }
                // Laid over the button row, so the counter adds no height between the field and the button.
                .overlay(alignment: .topLeading) {
                    if let input, let maxLength = input.maxLength {
                        counter(input, maxLength: maxLength)
                            .offset(y: counterSpacing - spacing)
                    }
                }
        }
        .padding(16)
        .background(Color.accentSecondary, in: .rect(cornerRadius: cornerRadius))
    }

    // MARK: - Functions

    @ViewBuilder private var actions: some View {
        if secondaryAction != nil {
            // Both buttons share one width: side by side when the longer label fits in half the row, else stacked.
            EqualWidthActionsLayout(spacing: 8) {
                secondaryButton
                action
            }
        } else {
            action
        }
    }

    private func counter(_ input: Input, maxLength: Int) -> some View {
        Text(verbatim: "\(input.length) / \(maxLength)")
            .font(.caption)
            .monospacedDigit()
            .foregroundStyle(input.isOverLimit ? Color.error : Color.secondary)
    }

    @ViewBuilder private var secondaryButton: some View {
        if let secondaryAction {
            Button(action: secondaryAction.handler) {
                Text(secondaryAction.title)
                    .fontWeight(.bold)
                    .foregroundStyle(secondaryAction.isDestructive ? Color.error : Color.primary)
                    .padding(.horizontal, 12)
                    .frame(maxWidth: .infinity, minHeight: actionHeight)
            }
            .buttonStyle(.glass)
        }
    }

    @ViewBuilder private var action: some View {
        if isActionDestructiveSecondary {
            Button(action: onAction) {
                Text(actionTitle)
                    .fontWeight(.bold)
                    .foregroundStyle(Color.error)
                    .padding(.horizontal, 12)
                    .frame(maxWidth: secondaryAction == nil ? nil : .infinity, minHeight: actionHeight)
            }
            .buttonStyle(.glass)
            .disabled(!(input?.isSubmittable ?? true))
        } else {
            filledAction
        }
    }

    private var filledAction: some View {
        Button(action: onAction) {
            Text(actionTitle)
                .fontWeight(.bold)
                .foregroundStyle(.white)
                .padding(.horizontal, 12)
                .frame(maxWidth: secondaryAction == nil ? nil : .infinity, minHeight: actionHeight)
        }
        .buttonStyle(.glass(.regular.tint(isActionDestructive ? Color.error : Color.accentColor)))
        .disabled(!(input?.isSubmittable ?? true))
    }

    private func countdown(_ duration: Duration) -> some View {
        CountdownRing(duration: duration)
            .frame(height: actionHeight)
            .padding(.horizontal, 12)
            .accessibilityElement()
            .accessibilityLabel(actionTitle)
            .accessibilityAddTraits(.isButton)
            .disabled(true)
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
            if let message {
                Text(message)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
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

private extension View {

    // MARK: - Functions

    // Keeps the element's place in the layout, so the card does not reflow when it appears.
    func hidden(whileDelayed isDelayed: Bool) -> some View {
        opacity(isDelayed ? 0 : 1)
            .disabled(isDelayed)
            .accessibilityHidden(isDelayed)
    }
}

// MARK: - EqualWidthActionsLayout

private struct EqualWidthActionsLayout: Layout {

    // MARK: - Properties

    let spacing: CGFloat

    // MARK: - Functions

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? idealWidth(subviews)
        let heights = subviews.map { $0.sizeThatFits(ProposedViewSize(width: itemWidth(in: width, subviews), height: nil)).height }
        if isSideBySide(in: width, subviews) {
            return CGSize(width: width, height: heights.max() ?? 0)
        }
        return CGSize(width: width, height: heights.reduce(0, +) + spacing * CGFloat(max(heights.count - 1, 0)))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let width = itemWidth(in: bounds.width, subviews)
        let isSideBySide = isSideBySide(in: bounds.width, subviews)
        var originX = bounds.minX
        var originY = bounds.minY
        for subview in subviews {
            let size = subview.sizeThatFits(ProposedViewSize(width: width, height: nil))
            subview.place(at: CGPoint(x: originX, y: originY), proposal: ProposedViewSize(width: width, height: size.height))
            if isSideBySide {
                originX += width + spacing
            } else {
                originY += size.height + spacing
            }
        }
    }

    private func longestIdealWidth(_ subviews: Subviews) -> CGFloat {
        subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
    }

    private func idealWidth(_ subviews: Subviews) -> CGFloat {
        longestIdealWidth(subviews) * CGFloat(subviews.count) + spacing * CGFloat(max(subviews.count - 1, 0))
    }

    private func isSideBySide(in width: CGFloat, _ subviews: Subviews) -> Bool {
        idealWidth(subviews) <= width
    }

    private func itemWidth(in width: CGFloat, _ subviews: Subviews) -> CGFloat {
        guard isSideBySide(in: width, subviews) else { return width }
        let count = CGFloat(max(subviews.count, 1))
        return (width - spacing * (count - 1)) / count
    }
}

// MARK: - PromptInputField

private struct PromptInputField: View {

    // MARK: - Properties

    let input: PromptCard.Input

    @FocusState private var isFocused: Bool

    private let cornerRadius: CGFloat = 16
    private let minLines = 5
    private let maxLines = 8

    // MARK: - Body

    var body: some View {
        TextField(input.placeholder, text: input.text, axis: .vertical)
            .lineLimit(minLines...maxLines)
            .focused($isFocused)
            .padding(12)
            .background(Color(.secondarySystemGroupedBackground), in: .rect(cornerRadius: cornerRadius))
            // The empty lines below the text belong to the field too.
            .contentShape(Rectangle())
            .onTapGesture { isFocused = true }
            .task { isFocused = true }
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

#Preview("Two buttons") {
    PromptCard(
        iconName: .trash,
        title: "Delete this food?",
        actionTitle: "Yes",
        isActionDestructive: true,
        secondaryAction: PromptCard.SecondaryAction(title: "No") {}
    ) {}
    .padding()
}

#Preview("Text input") {
    @Previewable @State var text = ""
    PromptCard(
        iconName: .report,
        title: "What's wrong?",
        input: PromptCard.Input(placeholder: "Describe what's incorrect about this item", text: $text, maxLength: 500),
        actionTitle: "Send",
        secondaryAction: PromptCard.SecondaryAction(title: "Cancel") {}
    ) {}
    .padding()
}

#Preview("Review card") {
    ReviewPromptCard(onRate: {}) {}
        .padding()
}
#endif

//
//  OnboardingIntroView.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import SwiftUI

struct OnboardingIntroView: View {

    // MARK: - Properties

    private static let pulseDuration: Double = 0.35
    private static let pulseScale: CGFloat = 1.08
    private static let referenceScribbleWidth: CGFloat = 377
    private static let referenceGreetingSize: CGFloat = 52
    private static let referenceGreetingPadding: CGFloat = 32

    let greeting: String
    let message: String
    let footnote: String
    let buttonTitle: String
    let onContinue: () -> Void

    @State private var progress: CGFloat = 0
    @State private var writingProgress: Double = 0
    @State private var isPulsed = false
    @State private var isContentVisible = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    // MARK: - Body

    var body: some View {
        GeometryReader { proxy in
            ScrollView {
                VStack(spacing: 24) {
                    header
                    Text(message)
                        .font(.title3.weight(.semibold))
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 32)
                        .opacity(isContentVisible ? 1 : 0)
                        .accessibilityHidden(!isContentVisible)
                    Text(footnote)
                        .font(.footnote)
                        .foregroundStyle(Color.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 32)
                        .opacity(isContentVisible ? 1 : 0)
                        .accessibilityHidden(!isContentVisible)
                }
                .padding(.vertical)
                .frame(maxWidth: .infinity, minHeight: proxy.size.height)
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .bottomPinnedButtons {
            ZStack {
                PrimaryButton(buttonTitle, style: .primary, action: onContinue)
                    .hidden()
                // Inserted rather than faded from zero opacity: the glass effect sometimes never renders after that.
                if isContentVisible {
                    PrimaryButton(buttonTitle, style: .primary, action: onContinue)
                }
            }
        }
        .task { await draw() }
    }

    // MARK: - Functions

    private var header: some View {
        ScribbleGrainView(progress: progress)
            .aspectRatio(ScribbleShape.sourceFrame.size, contentMode: .fit)
            .accessibilityHidden(true)
            .overlay {
                GeometryReader { proxy in
                    greetingText(scale: proxy.size.width / Self.referenceScribbleWidth)
                        .frame(width: proxy.size.width, height: proxy.size.height)
                }
            }
            .scaleEffect(isPulsed ? 1 : 1 / Self.pulseScale)
            .padding(.horizontal, 8)
    }

    private func greetingText(scale: CGFloat) -> some View {
        Text(greeting)
            .font(.custom("AmaticSC-Bold", fixedSize: Self.referenceGreetingSize * scale))
            .foregroundStyle(.white)
            .multilineTextAlignment(.center)
            .lineLimit(2)
            .minimumScaleFactor(0.5)
            .padding(.horizontal, Self.referenceGreetingPadding * scale)
            .textRenderer(HandwritingTextRenderer(progress: writingProgress))
            .accessibilityAddTraits(.isHeader)
    }

    private func draw() async {
        guard progress == 0 else { return }
        guard !reduceMotion else {
            progress = 1
            writingProgress = 1
            isContentVisible = true
            return
        }
        withAnimation(.linear(duration: 2.5)) {
            progress = 1
        } completion: {
            withAnimation(.linear(duration: 1.5)) {
                writingProgress = 1
            } completion: {
                pulse()
            }
        }
    }

    private func pulse() {
        withAnimation(.easeInOut(duration: Self.pulseDuration)) {
            isPulsed = true
        } completion: {
            withAnimation(.easeInOut(duration: Self.pulseDuration)) {
                isPulsed = false
            } completion: {
                Task { await revealContent() }
            }
        }
    }

    // The state flips only after the wait: a delayed animation would flip it at once and leave the hidden
    // button tappable and the hidden texts readable.
    private func revealContent() async {
        try? await Task.sleep(for: .seconds(1))
        withAnimation(.easeIn(duration: 1)) { isContentVisible = true }
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    OnboardingIntroView(
        greeting: L10n.Onboarding.welcomeGreeting,
        message: L10n.Onboarding.welcomeIntroGoal,
        footnote: L10n.Onboarding.welcomeFootnote,
        buttonTitle: L10n.Onboarding.welcomeButton
    ) {}
}
#endif

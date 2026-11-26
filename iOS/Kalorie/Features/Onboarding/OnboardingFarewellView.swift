//
//  OnboardingFarewellView.swift
//  Kalorie
//
//  Created by Josef Antoni on 27.11.2026.
//

import SwiftUI

struct OnboardingFarewellView: View {

    // MARK: - Properties

    private static let drawingDuration: Double = 2
    private static let writingDuration: Double = 1
    private static let holdDuration: Double = 1.5
    private static let greetingSizeRatio: CGFloat = 0.25

    let onFinished: () -> Void

    @State private var progress: CGFloat = 0
    @State private var writingProgress: Double = 0
    @State private var isWritten = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    // MARK: - Body

    var body: some View {
        ZStack {
            Color.black.opacity(0.4)
                .ignoresSafeArea()
                .accessibilityHidden(true)
            scribble
                .padding(.horizontal, 16)
        }
        .accessibilityAddTraits(.isModal)
        .onAppear {
            AccessibilityNotification.Announcement(L10n.Onboarding.finishedGreeting).post()
            draw()
        }
        .task(id: isWritten) { await finishAfterHold() }
    }

    // MARK: - Functions

    private var scribble: some View {
        GrainTextureView()
            .mask {
                ZStack {
                    FrottageShape(layer: .stroke, progress: progress)
                    FrottageShape(layer: .teeth, progress: progress)
                }
            }
            .aspectRatio(FrottageShape.sourceFrame.size, contentMode: .fit)
            .accessibilityHidden(true)
            .overlay {
                GeometryReader { proxy in
                    Text(L10n.Onboarding.finishedGreeting)
                        .font(.custom("AmaticSC-Bold", fixedSize: proxy.size.width * Self.greetingSizeRatio))
                        .foregroundStyle(.white)
                        .textRenderer(HandwritingTextRenderer(progress: writingProgress))
                        .frame(width: proxy.size.width, height: proxy.size.height)
                        .accessibilityAddTraits(.isHeader)
                }
            }
    }

    private func draw() {
        guard progress == 0 else { return }
        guard !reduceMotion else {
            progress = 1
            writingProgress = 1
            isWritten = true
            return
        }
        withAnimation(.easeInOut(duration: Self.drawingDuration)) {
            progress = 1
        } completion: {
            withAnimation(.linear(duration: Self.writingDuration)) {
                writingProgress = 1
            } completion: {
                isWritten = true
            }
        }
    }

    private func finishAfterHold() async {
        guard isWritten else { return }
        do {
            try await Task.sleep(for: .seconds(Self.holdDuration))
        } catch {
            return
        }
        onFinished()
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    OnboardingFarewellView {}
}
#endif

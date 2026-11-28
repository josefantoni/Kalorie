//
//  View+BottomPinnedButtons.swift
//  Kalorie
//
//  Created by Josef Antoni on 15.11.2026.
//

import SwiftUI

extension View {
    func bottomPinnedButtons<Buttons: View>(
        isVisible: Bool = true,
        staysBehindKeyboard: Bool = false,
        @ViewBuilder buttons: () -> Buttons
    ) -> some View {
        modifier(BottomPinnedButtons(isVisible: isVisible, staysBehindKeyboard: staysBehindKeyboard, buttons: buttons()))
    }
}

struct BottomPinnedButtonsLayout {

    // MARK: - Properties

    static let restingInset: CGFloat = 28

    let screenHeight: CGFloat
    let buttonsHeight: CGFloat

    // MARK: - Functions

    func isCovered(by keyboardFrame: CGRect) -> Bool {
        keyboardFrame.maxY >= screenHeight && keyboardFrame.minY <= screenHeight - Self.restingInset - buttonsHeight
    }
}

private struct BottomPinnedButtons<Buttons: View>: ViewModifier {

    // MARK: - Properties

    private static var keyboardPadding: CGFloat { 12 }

    let isVisible: Bool
    let staysBehindKeyboard: Bool
    let buttons: Buttons

    @State private var isKeyboardVisible = false
    @State private var isCoveredByKeyboard = false
    @State private var buttonsHeight: CGFloat = 0

    private var bottomPadding: CGFloat {
        isKeyboardVisible ? Self.keyboardPadding : BottomPinnedButtonsLayout.restingInset - Self.homeIndicatorInset
    }

    private static var homeIndicatorInset: CGFloat {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap(\.windows)
            .first(where: \.isKeyWindow)?
            .safeAreaInsets.bottom ?? 0
    }

    // MARK: - Body

    func body(content: Content) -> some View {
        content
            .safeAreaInset(edge: .bottom, spacing: 0) {
                // A safe area inset always rides on the keyboard, so staying behind it means leaving the inset.
                if isVisible && !(staysBehindKeyboard && isCoveredByKeyboard) {
                    buttons
                        .onGeometryChange(for: CGFloat.self, of: \.size.height) { buttonsHeight = $0 }
                        .padding(.horizontal, 16)
                        .padding(.bottom, bottomPadding)
                        .frame(maxWidth: .infinity)
                        .background(Color(uiColor: .systemGroupedBackground).ignoresSafeArea(.container, edges: .bottom))
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { notification in
                isKeyboardVisible = true
                isCoveredByKeyboard = isCovering(notification)
            }
            .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in
                isKeyboardVisible = false
                isCoveredByKeyboard = false
            }
    }

    // MARK: - Functions

    private func isCovering(_ notification: Notification) -> Bool {
        guard
            let screen = notification.object as? UIScreen,
            let keyboardFrame = notification.userInfo?[UIResponder.keyboardFrameEndUserInfoKey] as? CGRect
        else { return false }
        return BottomPinnedButtonsLayout(screenHeight: screen.bounds.height, buttonsHeight: buttonsHeight)
            .isCovered(by: keyboardFrame)
    }
}

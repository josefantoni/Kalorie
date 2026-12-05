//
//  PromptAlert.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import SwiftUI

struct PromptAlert {

    struct Action {
        let title: String
        var isDestructive = false
        var isDestructiveSecondary = false
        var handler: () -> Void = {}
    }

    struct Cancel {
        var handler: () -> Void = {}
    }

    // MARK: - Properties

    let iconName: BaseImageName
    let title: String
    var message: String?
    var input: PromptCard.Input?
    let primary: Action
    var secondary: Action?
    var cancel: Cancel?
    var isPrimaryDelayed = false

    // MARK: - Functions

    static func reportReason(text: Binding<String>, onSend: @escaping () -> Void) -> PromptAlert {
        PromptAlert(
            iconName: .report,
            title: L10n.FoodItemReport.alertTitle,
            input: PromptCard.Input(
                placeholder: L10n.FoodItemReport.alertPlaceholder,
                text: text,
                maxLength: Constants.Firestore.reportReasonMaxLength
            ),
            primary: Action(title: L10n.FoodItemReport.buttonSend, handler: onSend),
            cancel: PromptAlert.Cancel()
        )
    }

    static func error(_ item: AlertItem, onDismiss: @escaping () -> Void) -> PromptAlert {
        PromptAlert(
            iconName: .warning,
            title: item.title,
            message: item.message,
            primary: Action(title: L10n.Common.ok, handler: onDismiss)
        )
    }

    func performing(_ completion: @escaping () -> Void) -> PromptAlert {
        func wrapped(_ action: Action) -> Action {
            Action(
                title: action.title,
                isDestructive: action.isDestructive,
                isDestructiveSecondary: action.isDestructiveSecondary
            ) {
                completion()
                action.handler()
            }
        }
        var alert = PromptAlert(iconName: iconName, title: title, message: message, primary: wrapped(primary))
        alert.input = input
        alert.secondary = secondary.map(wrapped)
        alert.cancel = cancel.map { cancel in
            Cancel {
                completion()
                cancel.handler()
            }
        }
        alert.isPrimaryDelayed = isPrimaryDelayed
        return alert
    }
}

extension View {

    // MARK: - Functions

    func promptAlert(_ alert: PromptAlert?) -> some View {
        accessibilityHidden(alert != nil)
            .background(PromptAlertPresenter(alert: alert))
    }

    func promptAlert(isPresented: Binding<Bool>, _ alert: () -> PromptAlert) -> some View {
        promptAlert(isPresented.wrappedValue ? alert().performing { isPresented.wrappedValue = false } : nil)
    }

    func promptAlert(item: Binding<AlertItem?>) -> some View {
        promptAlert(item.wrappedValue.map { .error($0) { item.wrappedValue = nil } })
    }
}

// MARK: - PromptAlertPresenter

// A window of its own, so the alert also covers the navigation bar, toolbars and sheets, as a system alert does.
private struct PromptAlertPresenter: UIViewRepresentable {

    // MARK: - Properties

    let alert: PromptAlert?

    // MARK: - Functions

    func makeUIView(context: Context) -> PromptAlertAnchorView {
        PromptAlertAnchorView()
    }

    func updateUIView(_ uiView: PromptAlertAnchorView, context: Context) {
        uiView.alert = alert
    }

    static func dismantleUIView(_ uiView: PromptAlertAnchorView, coordinator: Void) {
        uiView.alert = nil
    }
}

private final class PromptAlertAnchorView: UIView {

    // MARK: - Properties

    var alert: PromptAlert? {
        didSet { update() }
    }

    private var alertWindow: UIWindow?
    private weak var previousKeyWindow: UIWindow?

    private let fadeDuration: TimeInterval = 0.25

    // MARK: - Functions

    override func didMoveToWindow() {
        super.didMoveToWindow()
        // Deferred: a window must not be created or torn down while the view hierarchy is being changed.
        Task { @MainActor [weak self] in
            self?.update()
        }
    }

    private func update() {
        guard let alert, let windowScene = window?.windowScene else {
            hide()
            return
        }
        let content = PromptAlertView(alert: alert)
        if let hostingController = alertWindow?.rootViewController as? UIHostingController<PromptAlertView> {
            hostingController.rootView = content
        } else {
            show(content, in: windowScene)
        }
    }

    private func show(_ content: PromptAlertView, in windowScene: UIWindowScene) {
        previousKeyWindow = windowScene.keyWindow
        previousKeyWindow?.endEditing(true)
        let hostingController = UIHostingController(rootView: content)
        hostingController.view.backgroundColor = .clear
        let alertWindow = UIWindow(windowScene: windowScene)
        alertWindow.windowLevel = .alert
        alertWindow.rootViewController = hostingController
        alertWindow.accessibilityViewIsModal = true
        alertWindow.alpha = 0
        alertWindow.makeKeyAndVisible()
        self.alertWindow = alertWindow
        UIView.animate(withDuration: UIAccessibility.isReduceMotionEnabled ? 0 : fadeDuration) {
            alertWindow.alpha = 1
        }
    }

    private func hide() {
        guard let closingWindow = alertWindow else { return }
        alertWindow = nil
        closingWindow.isUserInteractionEnabled = false
        if closingWindow.isKeyWindow {
            previousKeyWindow?.makeKey()
        }
        UIView.animate(
            withDuration: UIAccessibility.isReduceMotionEnabled ? 0 : fadeDuration,
            animations: { closingWindow.alpha = 0 },
            completion: { _ in closingWindow.isHidden = true }
        )
    }
}

// MARK: - PromptAlertView

private struct PromptAlertView: View {

    // MARK: - Properties

    let alert: PromptAlert

    @State private var fullHeight: CGFloat = 0

    private let maxWidth: CGFloat = 400
    private let margin: CGFloat = 16
    // Makes 8 pt with the Done bar's own top padding.
    private let marginAboveDone: CGFloat = 2

    // MARK: - Body

    var body: some View {
        ZStack {
            Color.black.opacity(0.4)
                .ignoresSafeArea()
                .accessibilityHidden(true)
            // The height the card is centred in, which the keyboard must not shrink.
            Color.clear
                // Measured inside ignoresSafeArea: outside it the height is still the one above the keyboard.
                .onGeometryChange(for: CGFloat.self, of: \.size.height) { fullHeight = $0 }
                .ignoresSafeArea(.keyboard)
            // Scrolls only when the card does not fit, which a text field above the keyboard can cause.
            GeometryReader { proxy in
                ScrollView {
                    PromptAlertCardLayout(
                        fullHeight: fullHeight,
                        availableHeight: proxy.size.height,
                        topMargin: margin,
                        bottomMargin: alert.input == nil ? margin : marginAboveDone
                    ) {
                        PromptAlertCard(alert: alert)
                            .id(alert.title)
                            .frame(maxWidth: maxWidth)
                            .padding(.horizontal)
                    }
                }
                .scrollBounceBehavior(.basedOnSize)
            }
            .keyboardDoneToolbar(isVisible: alert.input != nil)
            .environment(\.isInPromptAlert, true)
        }
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape, alert.cancel?.handler ?? (alert.secondary ?? alert.primary).handler)
        .dynamicTypeLimit()
    }
}

// MARK: - PromptAlertCardLayout

// Centres the card in the full height until the keyboard and the Done bar reach it, then keeps it right above them.
// One continuous rule with no keyboard flag, so the card cannot jump while the keyboard moves.
struct PromptAlertCardLayout: Layout {

    // MARK: - Properties

    let fullHeight: CGFloat
    let availableHeight: CGFloat
    let topMargin: CGFloat
    let bottomMargin: CGFloat

    // MARK: - Functions

    static func cardTop(
        fullHeight: CGFloat,
        availableHeight: CGFloat,
        cardHeight: CGFloat,
        topMargin: CGFloat,
        bottomMargin: CGFloat
    ) -> CGFloat {
        // The full height is not measured yet on the first pass.
        let centred = (max(fullHeight, availableHeight) - cardHeight) / 2
        let onBottom = availableHeight - cardHeight - bottomMargin
        return max(topMargin, min(centred, onBottom))
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let card = cardSize(width: proposal.width, subviews: subviews)
        return CGSize(
            width: proposal.width ?? card.width,
            height: max(availableHeight, top(cardHeight: card.height) + card.height + bottomMargin)
        )
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let card = cardSize(width: bounds.width, subviews: subviews)
        subviews.first?.place(
            at: CGPoint(x: bounds.midX, y: bounds.minY + top(cardHeight: card.height)),
            anchor: .top,
            proposal: ProposedViewSize(width: bounds.width, height: nil)
        )
    }

    private func cardSize(width: CGFloat?, subviews: Subviews) -> CGSize {
        subviews.first?.sizeThatFits(ProposedViewSize(width: width, height: nil)) ?? .zero
    }

    private func top(cardHeight: CGFloat) -> CGFloat {
        Self.cardTop(
            fullHeight: fullHeight,
            availableHeight: availableHeight,
            cardHeight: cardHeight,
            topMargin: topMargin,
            bottomMargin: bottomMargin
        )
    }
}

private struct PromptAlertCard: View {

    // MARK: - Properties

    let alert: PromptAlert

    @State private var isDelayOver = false
    @AccessibilityFocusState private var isTextFocused: Bool

    private var isDelayed: Bool { alert.isPrimaryDelayed && !isDelayOver }

    // MARK: - Body

    var body: some View {
        PromptCard(
            iconName: alert.iconName,
            title: alert.title,
            message: alert.message,
            input: alert.input,
            actionTitle: alert.primary.title,
            isActionDestructive: alert.primary.isDestructive,
            isActionDestructiveSecondary: alert.primary.isDestructiveSecondary,
            actionDelay: isDelayed ? DelayedActionPromptViewModel.buttonDelay : nil,
            secondaryAction: alert.secondary.map {
                PromptCard.SecondaryAction(title: $0.title, isDestructive: $0.isDestructive, handler: $0.handler)
            },
            close: alert.cancel.map {
                PromptCard.Close(accessibilityLabel: L10n.Common.buttonCancel, handler: $0.handler)
            },
            textFocus: $isTextFocused,
            onAction: alert.primary.handler
        )
        .task {
            isTextFocused = true
            guard alert.isPrimaryDelayed else { return }
            let viewModel = DelayedActionPromptViewModel()
            await viewModel.onAppear()
            // No focus move or announcement here: either would cut VoiceOver off in the middle of the message.
            isDelayOver = viewModel.areButtonsEnabled
        }
    }
}

#if DEBUG
// MARK: - Preview

// The previews render the alert's content directly: the canvas does not reliably show the window it is presented in.
#Preview("Error") {
    PromptAlertView(alert: .error(AlertItem(title: L10n.Common.errorUnknown)) {})
}

#Preview("One button with message") {
    PromptAlertView(
        alert: PromptAlert(
            iconName: .infoCircle,
            title: "Title of the alert",
            message: "A message that explains what has happened and takes more than a single line of the card.",
            primary: PromptAlert.Action(title: L10n.Common.ok)
        )
    )
}

#Preview("Confirmation") {
    PromptAlertView(
        alert: PromptAlert(
            iconName: .question,
            title: "Do you want to continue?",
            primary: PromptAlert.Action(title: L10n.Common.buttonYes),
            secondary: PromptAlert.Action(title: L10n.Common.buttonNo)
        )
    )
}

#Preview("Destructive confirmation") {
    PromptAlertView(
        alert: PromptAlert(
            iconName: .trash,
            title: L10n.Dashboard.confirmDeleteFood,
            primary: PromptAlert.Action(title: L10n.Common.buttonYes, isDestructive: true),
            secondary: PromptAlert.Action(title: L10n.Common.buttonNo)
        )
    )
}

#Preview("Cancellable") {
    PromptAlertView(
        alert: PromptAlert(
            iconName: .trash,
            title: L10n.MyCreatedMeal.confirmDelete,
            primary: PromptAlert.Action(title: L10n.MyCreatedMeal.buttonDelete, isDestructive: true),
            cancel: PromptAlert.Cancel()
        )
    )
}

#Preview("Destructive secondary") {
    PromptAlertView(
        alert: PromptAlert(
            iconName: .warning,
            title: "Unsaved changes",
            primary: PromptAlert.Action(title: "Keep editing"),
            secondary: PromptAlert.Action(title: "Discard", isDestructive: true)
        )
    )
}

#Preview("Red text, one button") {
    PromptAlertView(
        alert: PromptAlert(
            iconName: .question,
            title: L10n.Account.alertSignOutConfirmTitle,
            primary: PromptAlert.Action(title: L10n.Account.buttonSignOut, isDestructiveSecondary: true),
            cancel: PromptAlert.Cancel()
        )
    )
}

#Preview("Red text, two buttons") {
    PromptAlertView(
        alert: PromptAlert(
            iconName: .question,
            title: L10n.Account.alertSignOutConfirmTitle,
            message: "You can sign in again at any time.",
            primary: PromptAlert.Action(title: L10n.Account.buttonSignOut, isDestructiveSecondary: true),
            secondary: PromptAlert.Action(title: L10n.Common.buttonNo)
        )
    )
}

#Preview("Red text, stacked buttons") {
    PromptAlertView(
        alert: PromptAlert(
            iconName: .question,
            title: "Labels too long for one row",
            primary: PromptAlert.Action(title: "Yes, discard everything I have", isDestructiveSecondary: true),
            secondary: PromptAlert.Action(title: "No, keep what I have now")
        )
    )
}

#Preview("Red text input") {
    @Previewable @State var text = "The photo does not match the label."
    PromptAlertView(
        alert: PromptAlert(
            iconName: .reject,
            title: L10n.Moderation.buttonReject,
            input: PromptCard.Input(placeholder: L10n.Moderation.rejectReasonPlaceholder, text: $text),
            primary: PromptAlert.Action(title: L10n.Moderation.buttonReject, isDestructiveSecondary: true),
            cancel: PromptAlert.Cancel()
        )
    )
}

#Preview("Stacked buttons") {
    PromptAlertView(
        alert: PromptAlert(
            iconName: .question,
            title: "Labels too long for one row",
            primary: PromptAlert.Action(title: "Yes, replace everything I have"),
            secondary: PromptAlert.Action(title: "No, keep what I have now")
        )
    )
}

#Preview("Delayed") {
    PromptAlertView(
        alert: PromptAlert(
            iconName: .dailyGoal,
            title: "Skip the daily goal?",
            message: "Without a daily goal you will not see the daily circle or your macro progress.",
            primary: PromptAlert.Action(title: "Yes, skip"),
            cancel: PromptAlert.Cancel(),
            isPrimaryDelayed: true
        )
    )
}

#Preview("Text input with limit") {
    @Previewable @State var text = ""
    PromptAlertView(alert: .reportReason(text: $text) {})
}

#Preview("Text input over limit") {
    @Previewable @State var text = String(repeating: "Wrong protein value. ", count: 25)
    PromptAlertView(alert: .reportReason(text: $text) {})
}

#Preview("Destructive text input") {
    @Previewable @State var text = "The photo does not match the label."
    PromptAlertView(
        alert: PromptAlert(
            iconName: .reject,
            title: L10n.Moderation.buttonReject,
            input: PromptCard.Input(placeholder: L10n.Moderation.rejectReasonPlaceholder, text: $text),
            primary: PromptAlert.Action(title: L10n.Moderation.buttonReject, isDestructive: true),
            cancel: PromptAlert.Cancel()
        )
    )
}
#endif

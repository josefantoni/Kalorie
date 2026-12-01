//
//  OutlinedToggleStyle.swift
//  Kalorie
//
//  Created by Josef Antoni on 01.12.2026.
//

import SwiftUI

struct OutlinedToggleStyle: ToggleStyle {

    // MARK: - Properties

    let color: Color

    // MARK: - Body

    func makeBody(configuration: Configuration) -> some View {
        HStack(spacing: 12) {
            configuration.label
                .frame(maxWidth: .infinity, alignment: .leading)
            OutlinedSwitch(isOn: configuration.$isOn, color: UIColor(color))
                .fixedSize()
        }
        .accessibilityRepresentation {
            Toggle(isOn: configuration.$isOn) {
                configuration.label
            }
            .toggleStyle(.switch)
        }
    }
}

private struct OutlinedSwitch: UIViewRepresentable {

    // MARK: - Properties

    @Binding var isOn: Bool
    let color: UIColor

    // MARK: - Functions

    func makeUIView(context: Context) -> UISwitch {
        let view = UISwitch()
        view.onTintColor = color
        view.layer.borderColor = color.cgColor
        view.addAction(
            UIAction { [weak view] _ in
                guard let view else { return }
                context.coordinator.isOn.wrappedValue = view.isOn
                style(view)
            },
            for: .valueChanged
        )
        return view
    }

    func updateUIView(_ view: UISwitch, context: Context) {
        context.coordinator.isOn = $isOn
        view.setOn(isOn, animated: context.transaction.animation != nil)
        style(view)
    }

    func makeCoordinator() -> Coordinator {
        Coordinator(isOn: $isOn)
    }

    private func style(_ view: UISwitch) {
        view.thumbTintColor = view.isOn ? .white : color
        view.layer.cornerRadius = view.intrinsicContentSize.height / 2
        view.layer.borderWidth = view.isOn ? 0 : 1
    }

    final class Coordinator {

        // MARK: - Properties

        var isOn: Binding<Bool>

        // MARK: - Init

        init(isOn: Binding<Bool>) {
            self.isOn = isOn
        }
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    VStack(spacing: 12) {
        Toggle("On", isOn: .constant(true))
        Toggle("Off", isOn: .constant(false))
    }
    .toggleStyle(OutlinedToggleStyle(color: .black))
    .padding()
    .background(Color.warning)
}
#endif

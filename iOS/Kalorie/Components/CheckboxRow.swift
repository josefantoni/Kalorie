//
//  CheckboxRow.swift
//  Kalorie
//
//  Created by Josef Antoni on 01.12.2026.
//

import SwiftUI

struct CheckboxRow: View {

    // MARK: - Properties

    let title: String
    @Binding var isChecked: Bool
    var checkboxColor: Color = .accentColor

    // MARK: - Body

    var body: some View {
        Button {
            isChecked.toggle()
        } label: {
            HStack(spacing: 12) {
                Text(title)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)
                BaseImage(
                    imageName: isChecked ? .checkboxChecked : .checkboxEmpty,
                    imageSize: 22,
                    imageWeight: .regular
                )
                .foregroundStyle(checkboxColor)
            }
            .padding(.vertical, 2)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(.isToggle)
        .accessibilityAddTraits(isChecked ? .isSelected : [])
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    VStack(spacing: 12) {
        CheckboxRow(title: "Checked", isChecked: .constant(true))
        CheckboxRow(title: "Unchecked", isChecked: .constant(false))
    }
    .padding()
}
#endif

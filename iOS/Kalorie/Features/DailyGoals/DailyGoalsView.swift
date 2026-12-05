//
//  DailyGoalsView.swift
//  Kalorie
//
//  Created by Josef Antoni on 06.11.2026.
//

import SwiftUI

enum DailyGoalsPresentation {
    case pushed
    case onboardingBodyData(onContinue: () -> Void, onSkip: () -> Void)
    case onboardingGoal(onSkip: () -> Void)
}

struct DailyGoalsView: View {

    // MARK: - Properties

    private let presentation: DailyGoalsPresentation
    @StateObject private var viewModel: DailyGoalsViewModel
    @Environment(\.dismiss) private var dismiss
    @FocusState private var isKcalFocused: Bool
    private static let kcalRowID = "kcalRow"
    private static let muscleFocusRowID = "muscleFocusRow"
    @State private var muscleFocusFrame: CGRect = .zero
    @State private var isMuscleFocusSpotlightReady = false

    // MARK: - Init

    init(presentation: DailyGoalsPresentation = .pushed, viewModel: @autoclosure @escaping () -> DailyGoalsViewModel) {
        self.presentation = presentation
        self._viewModel = StateObject(wrappedValue: viewModel())
    }

    // MARK: - Body

    var body: some View {
        ScrollViewReader { proxy in
            list
                .overlay {
                    if viewModel.isMuscleFocusSpotlightVisible && isMuscleFocusSpotlightReady {
                        SpotlightView(
                            targetFrame: muscleFocusFrame,
                            cutoutShape: .roundedRectangle(cornerRadius: 12),
                            title: L10n.Goals.muscleFocusSpotlightTitle,
                            message: L10n.Goals.muscleFocusSpotlightMessage,
                            autoDismissSeconds: 15,
                            onDismiss: viewModel.onMuscleFocusSpotlightDismissed
                        )
                        .transition(.opacity)
                    }
                }
                .animation(.easeInOut(duration: 0.25), value: isMuscleFocusSpotlightReady)
                .task {
                    guard viewModel.isMuscleFocusSpotlightVisible else { return }
                    try? await Task.sleep(for: .milliseconds(600))
                    withAnimation {
                        proxy.scrollTo(Self.muscleFocusRowID, anchor: .center)
                    }
                    try? await Task.sleep(for: .milliseconds(500))
                    isMuscleFocusSpotlightReady = true
                }
                .onChange(of: isKcalFocused) { _, isFocused in
                    if !isFocused {
                        viewModel.onKcalEditingEnded()
                    }
                }
                .onChange(of: viewModel.kcalFocusRequestCount) {
                    isKcalFocused = true
                    Task {
                        try? await Task.sleep(for: .milliseconds(350))
                        withAnimation {
                            proxy.scrollTo(Self.kcalRowID, anchor: .center)
                        }
                    }
                }
        }
    }

    private var list: some View {
        presentedList
            .appSectionSpacing()
            .environment(\.defaultMinListRowHeight, 56)
            .navigationBarTitleDisplayMode(.inline)
            .keyboardDoneToolbar()
    }

    @ViewBuilder private var presentedList: some View {
        switch presentation {
        case .pushed:
            savingList {
                bodyDataSection
                activitySection
                currentGoalSection
                kcalOutsideRangeSection
                saveGoalSection
                if viewModel.hasActiveGoal {
                    endGoalSection
                }
            }
            .navigationTitle(L10n.Goals.navigationTitle)
            .promptAlert(isPresented: $viewModel.isSaveConfirmationVisible) {
                PromptAlert(
                    iconName: .dailyGoal,
                    title: L10n.Goals.saveTitle,
                    message: L10n.Goals.saveMessage,
                    primary: PromptAlert.Action(title: L10n.Goals.buttonSave) {
                        Task { await viewModel.onSaveTapped() }
                    },
                    cancel: PromptAlert.Cancel()
                )
            }
            .task { await viewModel.onAppear() }
        case .onboardingBodyData(let onContinue, let onSkip):
            List {
                bodyDataSection
                activitySection
            }
            .bottomPinnedButtons {
                PrimaryButton(L10n.Onboarding.buttonContinue, style: .primary, action: onContinue)
                    .disabled(!viewModel.canContinueFromBodyData)
            }
            .navigationTitle(L10n.Onboarding.bodyDataNavigationTitle)
            .navigationSubtitle(L10n.Onboarding.stepIndicator(1, of: 2))
            .toolbar {
                OnboardingSkipToolbarItem(isDisabled: viewModel.isSaving, action: onSkip)
            }
            .promptAlert(item: $viewModel.alertItem)
            .task { await viewModel.onAppear() }
        case .onboardingGoal(let onSkip):
            savingList {
                currentGoalSection
                kcalOutsideRangeSection
            }
            .bottomPinnedButtons(staysBehindKeyboard: true) {
                saveGoalButton
            }
            .navigationTitle(L10n.Goals.navigationTitle)
            .navigationSubtitle(L10n.Onboarding.stepIndicator(2, of: 2))
            .toolbar {
                OnboardingSkipToolbarItem(isDisabled: viewModel.isSaving) {
                    dismissKeyboard()
                    onSkip()
                }
            }
        }
    }

    private func savingList(@ViewBuilder content: () -> some View) -> some View {
        List(content: content)
            .onChange(of: viewModel.didFinish) { _, didFinish in
                if
                    didFinish,
                    isPushed
                {
                    dismiss()
                }
            }
            .promptAlert(item: $viewModel.alertItem)
            .promptAlert(isPresented: $viewModel.isEndConfirmationVisible) {
                PromptAlert(
                    iconName: .dailyGoal,
                    title: L10n.Goals.endTitle,
                    message: L10n.Goals.endMessage,
                    primary: PromptAlert.Action(title: L10n.Goals.buttonEnd, isDestructiveSecondary: true) {
                        Task { await viewModel.onEndConfirmed() }
                    },
                    cancel: PromptAlert.Cancel()
                )
            }
    }

    // MARK: - Sections

    private var currentGoalSection: some View {
        Section(
            header: Text(L10n.Goals.sectionCurrent)
                .appFirstSectionHeader(isOnboardingGoal)
        ) {
            infoRow(L10n.Goals.footerCurrent)
            if let estimate = viewModel.estimate {
                VStack(alignment: .leading, spacing: 12){
                    valueRow(title: L10n.Goals.estimateExpenditure, value: kcalString(estimate.expenditure))
                    valueRow(title: L10n.Goals.estimateBmr, value: kcalString(estimate.basalRate))
                    dotCaption(Text(L10n.Goals.estimateDisclaimer))
                }
                VStack(alignment: .leading, spacing: 10){
                    variantSlider(estimate.variants)
                    kcalRow
                }
                if viewModel.selectedVariant?.isRaisedToBasalRate == true {
                    Text(L10n.Goals.variantRaised)
                        .font(.caption)
                        .foregroundStyle(Color.secondary)
                }
            } else {
                Text(L10n.Goals.estimateHint)
                    .font(.footnote)
                    .foregroundStyle(Color.secondary)
                kcalRow
            }
            VStack(spacing: 24){
                Picker(
                    L10n.Goals.sectionCurrent,
                    selection: Binding(
                        get: { viewModel.macroMode },
                        set: { viewModel.onMacroModeChanged($0) }
                    )
                ) {
                    Text(L10n.Goals.macroModePercent).tag(GoalMacroMode.percent)
                    Text(L10n.Goals.macroModeGrams).tag(GoalMacroMode.grams)
                }
                .pickerStyle(.segmented)
                macroRow(title: L10n.FoodQuantity.protein, macro: .protein, text: $viewModel.proteinText, grams: viewModel.gramsInPercentMode?.protein)
                macroRow(title: L10n.FoodQuantity.carbs, macro: .carbs, text: $viewModel.carbsText, grams: viewModel.gramsInPercentMode?.carbs)
                macroRow(title: L10n.FoodQuantity.fat, macro: .fat, text: $viewModel.fatText, grams: viewModel.gramsInPercentMode?.fat)
                dotCaption(Text(editableHint))
                    .accessibilityHidden(true)
                if viewModel.isPercentSumInvalid {
                    Text(L10n.Goals.errorPercentSum)
                        .font(.caption)
                        .foregroundStyle(Color.error)
                }
                if let kcal = viewModel.kcalOfEnteredGramsDifferingFromGoal {
                    dotCaption(Text(L10n.Goals.gramsKcal(Int(kcal.rounded()).formatted())))
                }
            }
        }
    }

    private var bodyDataSection: some View {
        Section {
            if isPushed && viewModel.isBodyDataCollapsed {
                summaryRow(bodyDataSummary, action: viewModel.onBodyDataToggled)
            } else {
                bodyDataRows
            }
        } header: {
            collapsibleHeader(
                L10n.Goals.sectionBody,
                isCollapsible: isPushed && viewModel.isBodyDataRemembered,
                isCollapsed: viewModel.isBodyDataCollapsed,
                action: viewModel.onBodyDataToggled
            )
            .appFirstSectionHeader()
        }
    }

    private var bodyDataRows: some View {
        Group {
            VStack(spacing: 12) {
                infoRow(L10n.Goals.footerBody)
                Picker(L10n.Goals.fieldSex, selection: $viewModel.sex) {
                    Text(L10n.Goals.sexMale).tag(GoalSex?.some(.male))
                    Text(L10n.Goals.sexFemale).tag(GoalSex?.some(.female))
                }
                .pickerStyle(.segmented)
            }
            wheelRow(
                title: L10n.Goals.fieldBirthYear,
                value: viewModel.birthYear.map(String.init),
                isPresented: $viewModel.isBirthYearPickerVisible,
                selection: Binding(
                    get: { viewModel.birthYear ?? viewModel.currentYear - 30 },
                    set: { viewModel.birthYear = $0 }
                ),
                wheel: (options: viewModel.birthYears, label: { String($0) }),
                onTap: viewModel.onBirthYearTapped
            )
            VStack(spacing: 12) {
                wheelRow(
                    title: L10n.Goals.fieldHeight,
                    value: viewModel.heightCm.map { viewModel.heightLabel(cm: $0) },
                    isPresented: $viewModel.isHeightPickerVisible,
                    selection: Binding(
                        get: { viewModel.heightWheelSelection(for: viewModel.heightCm ?? 178) },
                        set: { viewModel.heightCm = $0 }
                    ),
                    wheel: (options: viewModel.heightWheelOptions, label: { viewModel.heightLabel(cm: $0) }),
                    onTap: viewModel.onHeightTapped
                )
                unitPicker(
                    title: L10n.Settings.heightUnit,
                    selection: Binding(
                        get: { viewModel.heightUnit },
                        set: { viewModel.onHeightUnitSelected($0) }
                    ),
                    symbol: \.symbol
                )
            }
            weightRow
        }
    }

    private var weightRow: some View {
        VStack(spacing: 12) {
            Button {
                viewModel.onWeightTapped()
            } label: {
                HStack {
                    Text(L10n.Goals.fieldWeight)
                        .foregroundStyle(Color.primary)
                    Spacer()
                    pickerValue(viewModel.weightKilograms.map { viewModel.unit.formatted(kilograms: $0) })
                }
                .contentShape(Rectangle())
            }
            .popover(isPresented: $viewModel.isWeightPickerVisible) {
                WeightPickerView(
                    kilograms: Binding(
                        get: { viewModel.weightKilograms ?? Constants.BodyWeight.defaultKilograms },
                        set: { viewModel.onWeightChanged($0) }
                    ),
                    unit: viewModel.unit
                )
                .padding()
                .frame(width: 280)
                .dynamicTypeLimit()
                .presentationCompactAdaptation(.popover)
            }
            unitPicker(
                title: L10n.Settings.bodyWeightUnit,
                selection: Binding(
                    get: { viewModel.unit },
                    set: { viewModel.onUnitSelected($0) }
                ),
                symbol: \.symbol
            )
        }
    }

    private func unitPicker<Unit: CaseIterable & Hashable>(
        title: String,
        selection: Binding<Unit>,
        symbol: KeyPath<Unit, String>
    ) -> some View where Unit.AllCases: RandomAccessCollection {
        Picker(title, selection: selection) {
            ForEach(Array(Unit.allCases), id: \.self) { unit in
                Text(unit[keyPath: symbol]).tag(unit)
            }
        }
        .pickerStyle(.segmented)
    }

    private var activitySection: some View {
        Section {
            if isPushed && viewModel.isActivityCollapsed {
                summaryRow(viewModel.activityLevel?.title ?? "—", action: viewModel.onActivityToggled)
            } else {
                activityRows
            }
        } header: {
            collapsibleHeader(
                L10n.Goals.sectionActivity,
                isCollapsible: isPushed && viewModel.isActivityRemembered,
                isCollapsed: viewModel.isActivityCollapsed,
                action: viewModel.onActivityToggled
            )
        }
    }

    private var activityLevels: [GoalActivityLevel] { GoalActivityLevel.allCases }

    private var activityRows: some View {
        VStack(spacing: 4) {
            HStack {
                Text(L10n.Goals.activityScaleLow)
                Spacer()
                Text(L10n.Goals.activityScaleHigh)
            }
            .font(.caption)
            .foregroundStyle(Color.secondary)
            Slider(
                value: Binding(
                    get: { Double(activityLevels.firstIndex(of: viewModel.activityLevel ?? .light) ?? 0) },
                    set: { value in
                        let index = Int(value.rounded())
                        if activityLevels.indices.contains(index) {
                            viewModel.activityLevel = activityLevels[index]
                        }
                    }
                ),
                in: 0...Double(activityLevels.count - 1),
                step: 1
            )
            .accessibilityValue(viewModel.activityLevel?.title ?? "")
            activityDetail
            Toggle(L10n.Goals.muscleFocus, isOn: $viewModel.isMuscleFocused)
                .tint(.accentColor)
                .font(.footnote)
                .foregroundStyle(Color.secondary)
                .id(Self.muscleFocusRowID)
                .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { muscleFocusFrame = $0 }
                .padding(.top, 8)
        }
    }

    @ViewBuilder private var activityDetail: some View {
        if let level = viewModel.activityLevel {
            VStack(alignment: .leading, spacing: 2) {
                Text(level.title)
                    .font(.headline)
                Text(level.detail)
                    .font(.footnote)
                    .foregroundStyle(Color.secondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.top, 4)
        }
    }

    private var bodyDataSummary: String {
        [
            viewModel.sex.map { $0 == .male ? L10n.Goals.sexMale : L10n.Goals.sexFemale },
            viewModel.birthYear.map(String.init),
            viewModel.heightCm.map { viewModel.heightLabel(cm: $0) },
            viewModel.weightKilograms.map { viewModel.unit.formatted(kilograms: $0) }
        ]
        .compactMap { $0 }
        .joined(separator: " · ")
    }

    private func summaryRow(_ text: String, action: @escaping () -> Void) -> some View {
        Button {
            withAnimation(.easeInOut(duration: 0.25)) {
                action()
            }
        } label: {
            Text(text)
                .foregroundStyle(Color.secondary)
                .font(.footnote)
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func collapsibleHeader(
        _ title: String,
        isCollapsible: Bool,
        isCollapsed: Bool,
        action: @escaping () -> Void
    ) -> some View {
        ButtonSectionHeader(title: title) {
            if isCollapsible {
                BadgeButton(
                    imageName: .chevronDown,
                    size: 28,
                    iconRotation: .degrees(isCollapsed ? 90 : 0)
                ) {
                    withAnimation(.easeInOut(duration: 0.25)) {
                        action()
                    }
                }
            }
        }
    }

    private func variantSlider(_ variants: [GoalVariant]) -> some View {
        VStack(spacing: 4) {
            SliderLabelsLayout {
                ForEach(Array(variants.enumerated()), id: \.element.id) { index, variant in
                    Text(variant.shortTitle)
                        .font(.caption)
                        .foregroundStyle(viewModel.matchingVariantIndex == index ? Color.primary : Color.secondary)
                }
            }
            Slider(
                value: Binding(
                    get: { viewModel.variantSliderPosition },
                    set: { viewModel.onVariantSliderMoved(Int($0.rounded())) }
                ),
                in: 0...Double(variants.count - 1)
            ) { editing in
                if !editing {
                    viewModel.onVariantSliderReleased()
                }
            }
            .accessibilityAdjustableAction { direction in
                switch direction {
                case .increment: viewModel.onVariantStep(direction: 1)
                case .decrement: viewModel.onVariantStep(direction: -1)
                @unknown default: break
                }
            }
        }
    }

    private var saveGoalSection: some View {
        Section {
            PrimaryButton(L10n.Goals.buttonSave, style: .primary) {
                viewModel.onKcalEditingEnded()
                viewModel.isSaveConfirmationVisible = true
            }
            .disabled(!viewModel.canSave)
            .listRowInsets(EdgeInsets())
            .listRowBackground(Color.clear)
        }
    }

    private var saveGoalButton: some View {
        PrimaryButton(L10n.Goals.buttonSave, style: .primary) {
            Task { await viewModel.onSaveTapped() }
        }
        .disabled(!viewModel.canSave)
    }

    private var endGoalSection: some View {
        Section {
            PrimaryButton(L10n.Goals.buttonEnd, style: .destructive) {
                viewModel.isEndConfirmationVisible = true
            }
            .disabled(viewModel.isSaving)
            .listRowInsets(EdgeInsets())
            .listRowBackground(Color.clear)
        }
    }

    // MARK: - Functions

    private var isPushed: Bool {
        if case .pushed = presentation { true } else { false }
    }

    private var isOnboardingGoal: Bool {
        if case .onboardingGoal = presentation { true } else { false }
    }

    private func dismissKeyboard() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }

    private func wheelRow(
        title: String,
        value: String?,
        isPresented: Binding<Bool>,
        selection: Binding<Int>,
        wheel: (options: [Int], label: (Int) -> String),
        onTap: @escaping () -> Void
    ) -> some View {
        Button(action: onTap) {
            HStack {
                Text(title)
                    .foregroundStyle(Color.primary)
                Spacer()
                pickerValue(value)
            }
            .contentShape(Rectangle())
        }
        .popover(isPresented: isPresented) {
            Picker(title, selection: selection) {
                ForEach(wheel.options, id: \.self) { option in
                    Text(wheel.label(option)).tag(option)
                }
            }
            .pickerStyle(.wheel)
            .frame(width: 200, height: 216)
            .padding()
            .dynamicTypeLimit()
            .presentationCompactAdaptation(.popover)
        }
    }

    private func pickerValue(_ value: String?) -> some View {
        HStack(spacing: 4) {
            Text(value ?? "—")
            Image(systemName: BaseImageName.chevronUpDown.rawValue)
                .font(.footnote.weight(.semibold))
        }
        .foregroundStyle(Color.accentColor)
    }

    private func kcalString(_ kcal: Int) -> String {
        "\(kcal.formatted()) \(L10n.Common.unitKcal)"
    }

    @ViewBuilder private var kcalOutsideRangeSection: some View {
        if let range = viewModel.kcalRangeExceededByGoal {
            Section {
                kcalOutsideRangeContent(range)
                    .listRowBackground(Color.warning)
            }
        }
    }

    private func kcalOutsideRangeContent(_ range: ClosedRange<Int>) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Group {
                Text(L10n.Goals.errorKcalOutsideVariants(range.lowerBound.formatted(), range.upperBound.formatted()))
                    .fontWeight(.semibold)
                Text(L10n.Goals.kcalOutsideVariantsAdvice)
            }
            .fixedSize(horizontal: false, vertical: true)
            Divider()
                .overlay(Color.black.opacity(0.2))
            Toggle(
                L10n.Goals.kcalOutsideVariantsAccept,
                isOn: Binding(
                    get: { viewModel.isKcalOutsideRangeAccepted },
                    set: { isOn in
                        guard isOn != viewModel.isKcalOutsideRangeAccepted else { return }
                        viewModel.onKcalOutsideRangeAcceptanceToggled()
                    }
                )
            )
            .toggleStyle(OutlinedToggleStyle(color: .black))
            .fontWeight(.semibold)
        }
        .font(.footnote)
        .foregroundStyle(.black)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, 4)
    }

    private var kcalRow: some View {
        VStack(alignment: .leading, spacing: 4) {
            numberRow(title: L10n.Goals.fieldNewKcal, placeholder: viewModel.kcalPlaceholder, text: $viewModel.kcalText)
            if let hint = viewModel.macroModeHint {
                Text(hint)
                    .font(.caption)
                    .foregroundStyle(Color.error)
            }
        }
        .id(Self.kcalRowID)
    }

    private func numberRow(title: String, placeholder: String, text: Binding<String>) -> some View {
        HStack {
            Text(title)
                .layoutPriority(1)
            Spacer()
            TextField(placeholder, text: text)
                .keyboardType(.decimalPad)
                .multilineTextAlignment(.trailing)
                .focused($isKcalFocused)
                .editableMarker(value: text.wrappedValue.isEmpty ? placeholder : text.wrappedValue, alignment: .trailing)
            Text(L10n.Common.unitKcal)
                .foregroundStyle(Color.secondary)
        }
    }

    private func macroRow(title: String, macro: GoalMacro, text: Binding<String>, grams: Double?) -> some View {
        HStack(spacing: 8) {
            Text(title)
            Spacer()
            if let grams {
                Text(grams.formattedGrams(fractionDigits: 0))
                    .font(.footnote)
                    .foregroundStyle(Color.secondary)
            }
            stepButton(.minusCircle, macro: macro, direction: -1)
            TextField("", text: text)
                .keyboardType(.decimalPad)
                .multilineTextAlignment(.center)
                .frame(width: 52)
                .editableMarker(value: text.wrappedValue, alignment: .center)
            stepButton(.plusCircle, macro: macro, direction: 1)
            Text(viewModel.macroMode == .percent ? "%" : L10n.Common.unitGrams)
                .foregroundStyle(Color.secondary)
                .frame(width: 18, alignment: .leading)
        }
    }

    private func stepButton(_ imageName: BaseImageName, macro: GoalMacro, direction: Int) -> some View {
        Button {
            viewModel.onStep(macro, direction: direction)
        } label: {
            Image(systemName: imageName.rawValue)
                .font(.title3)
                .foregroundStyle(Color.accentColor)
        }
        .buttonStyle(.borderless)
    }

    private var editableHint: AttributedString {
        var hint = AttributedString(L10n.Goals.editableHint)
        if let marker = hint.range(of: "*") {
            hint[marker].foregroundColor = Color.accentColor
        }
        return hint
    }

    private func dotCaption(_ text: Text) -> some View {
        HStack(spacing: 8) {
            Circle()
                .fill(Color.accentColor)
                .frame(width: 8, height: 8)
            text
                .font(.caption)
                .foregroundStyle(Color.secondary)
                .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
    }

    private func infoRow(_ text: String) -> some View {
        Text(text)
            .font(.footnote)
            .foregroundStyle(Color.secondary)
    }

    private func valueRow(title: String, value: String) -> some View {
        HStack {
            Text(title)
            Spacer()
            Text(value)
                .foregroundStyle(Color.secondary)
        }
    }
}

private extension View {

    // MARK: - Functions

    func editableMarker(value: String, alignment: Alignment) -> some View {
        overlay(alignment: alignment) {
            Text(value)
                .lineLimit(1)
                .hidden()
                .overlay(alignment: .topLeading) {
                    Text(verbatim: "*")
                        .foregroundStyle(Color.accentColor)
                        .fixedSize()
                        .alignmentGuide(.leading) { $0[.trailing] }
                }
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
    }
}

extension GoalActivityLevel {

    // MARK: - Properties

    var title: String {
        switch self {
        case .sedentary: L10n.Goals.activitySedentary
        case .light: L10n.Goals.activityLight
        case .moderate: L10n.Goals.activityModerate
        case .high: L10n.Goals.activityHigh
        case .veryHigh: L10n.Goals.activityVeryHigh
        }
    }

    var detail: String {
        switch self {
        case .sedentary: L10n.Goals.activitySedentaryDetail
        case .light: L10n.Goals.activityLightDetail
        case .moderate: L10n.Goals.activityModerateDetail
        case .high: L10n.Goals.activityHighDetail
        case .veryHigh: L10n.Goals.activityVeryHighDetail
        }
    }
}

extension GoalVariant {

    // MARK: - Properties

    var shortTitle: String {
        if percentChange > 0 {
            "+\(percentChange) %"
        } else if percentChange < 0 {
            "\(percentChange) %"
        } else {
            L10n.Goals.variantMaintain
        }
    }

    var title: String {
        if percentChange > 0 {
            "\(L10n.Goals.variantGain) +\(percentChange) %"
        } else if percentChange < 0 {
            "\(L10n.Goals.variantLose) \(percentChange) %"
        } else {
            L10n.Goals.variantMaintain
        }
    }
}

#if DEBUG
// MARK: - Preview

#Preview("First goal") {
    NavigationStack {
        DailyGoalsView(
            viewModel: DailyGoalsViewModel(
                history: .empty,
                unit: .kg,
                heightUnit: .cm,
                fetchBodyWeights: FetchBodyWeightsUseCaseFake(),
                saveDailyGoal: SaveDailyGoalUseCaseFake(),
                saveBodyWeight: SaveBodyWeightUseCaseFake(),
                saveBodyWeightUnit: SaveBodyWeightUnitUseCaseFake(),
                saveHeightUnit: SaveHeightUnitUseCaseFake()
            ) { _ in }
        )
    }
}

#Preview("Onboarding body data") {
    NavigationStack {
        DailyGoalsView(
            presentation: .onboardingBodyData(onContinue: {}, onSkip: {}),
            viewModel: DailyGoalsViewModel(
                history: .empty,
                unit: .kg,
                heightUnit: .cm,
                fetchBodyWeights: FetchBodyWeightsUseCaseFake(),
                saveDailyGoal: SaveDailyGoalUseCaseFake(),
                saveBodyWeight: SaveBodyWeightUseCaseFake(),
                saveBodyWeightUnit: SaveBodyWeightUnitUseCaseFake(),
                saveHeightUnit: SaveHeightUnitUseCaseFake()
            ) { _ in }
        )
    }
}

#Preview("Onboarding goal") {
    NavigationStack {
        DailyGoalsView(
            presentation: .onboardingGoal {},
            viewModel: DailyGoalsViewModel(
                history: .empty,
                unit: .kg,
                heightUnit: .cm,
                fetchBodyWeights: FetchBodyWeightsUseCaseFake(),
                saveDailyGoal: SaveDailyGoalUseCaseFake(),
                saveBodyWeight: SaveBodyWeightUseCaseFake(),
                saveBodyWeightUnit: SaveBodyWeightUnitUseCaseFake(),
                saveHeightUnit: SaveHeightUnitUseCaseFake()
            ) { _ in }
        )
    }
}

#Preview("Existing goal") {
    var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: 2300, macroMode: .percent)
    goal.proteinPercent = 25
    goal.carbsPercent = 45
    goal.fatPercent = 30
    goal.sex = .male
    goal.birthYear = 1990
    goal.heightCm = 180
    goal.weightKg = 80
    goal.activityLevel = .moderate
    return NavigationStack {
        DailyGoalsView(
            viewModel: DailyGoalsViewModel(
                history: DailyGoalHistory(entries: [goal]),
                unit: .kg,
                heightUnit: .cm,
                fetchBodyWeights: FetchBodyWeightsUseCaseFake(),
                saveDailyGoal: SaveDailyGoalUseCaseFake(),
                saveBodyWeight: SaveBodyWeightUseCaseFake(),
                saveBodyWeightUnit: SaveBodyWeightUnitUseCaseFake(),
                saveHeightUnit: SaveHeightUnitUseCaseFake()
            ) { _ in }
        )
    }
}
#endif

private struct SliderLabelsLayout: Layout {
    // MARK: - Properties

    private let thumbInset: CGFloat = 21

    // MARK: - Functions

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let height = subviews.map { $0.sizeThatFits(.unspecified).height }.max() ?? 0
        return CGSize(width: proposal.width ?? 0, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let lastIndex = max(subviews.count - 1, 1)
        let travel = bounds.width - 2 * thumbInset
        for (index, subview) in subviews.enumerated() {
            let size = subview.sizeThatFits(.unspecified)
            let thumbCenter = thumbInset + CGFloat(index) / CGFloat(lastIndex) * travel
            let center = min(max(thumbCenter, size.width / 2), bounds.width - size.width / 2)
            subview.place(
                at: CGPoint(x: bounds.minX + center, y: bounds.midY),
                anchor: .center,
                proposal: .unspecified
            )
        }
    }
}

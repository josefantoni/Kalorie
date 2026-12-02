//
//  EmptyStateView.swift
//  Kalorie
//
//  Created by Josef Antoni on 02.12.2026.
//

import SwiftUI

struct EmptyStateView: View {

    // MARK: - Properties

    let imageName: BaseImageName
    let title: String
    var searchFieldBottom: CGFloat?

    // MARK: - Body

    @ViewBuilder var body: some View {
        if let searchFieldBottom {
            label
                .positionedBelowSearchField(bottom: searchFieldBottom)
        } else {
            label
                .offset(y: -100)
        }
    }

    private var label: some View {
        VStack(spacing: 12) {
            Image(systemName: imageName.rawValue)
                .font(.system(size: Constants.ImageSize.extraLarge))
            Text(title)
                .font(.title3)
        }
        .foregroundStyle(Color(uiColor: UIColor { $0.userInterfaceStyle == .dark ? .systemGray4 : .systemGray3 }))
        .accessibilityElement(children: .combine)
    }
}

extension View {
    func positionedBelowSearchField(bottom: CGFloat) -> some View {
        GeometryReader { proxy in
            let top = proxy.frame(in: .global).minY
            let windowScenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
            let hostScene = windowScenes.first { $0.activationState == .foregroundActive } ?? windowScenes.first
            let windowHeight = hostScene?.keyWindow?.bounds.height ?? proxy.size.height
            StatusBelowSearchFieldLayout(
                searchFieldBottom: bottom - top,
                screenCenter: windowHeight * Constants.Layout.statusScreenCenterFraction - top
            ) {
                self
            }
            .frame(width: proxy.size.width, height: proxy.size.height)
        }
    }
}

private struct StatusBelowSearchFieldLayout: Layout {

    // MARK: - Properties

    let searchFieldBottom: CGFloat
    let screenCenter: CGFloat

    // MARK: - Functions

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        proposal.replacingUnspecifiedDimensions()
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard let subview = subviews.first else { return }
        let size = subview.sizeThatFits(.unspecified)
        let lowestTop = bounds.height - size.height
        let freeTop = max(searchFieldBottom, 0) + Constants.Layout.statusMinGap
        let highestTop = min(freeTop, lowestTop)
        let freeAreaCenter = freeTop + (bounds.height - freeTop) * Constants.Layout.statusFreeAreaFraction
        let preferredTop = min(screenCenter, freeAreaCenter) - size.height / 2
        let top = min(max(preferredTop, highestTop), max(lowestTop, highestTop))
        subview.place(at: CGPoint(x: bounds.midX, y: bounds.minY + top), anchor: .top, proposal: .unspecified)
    }
}

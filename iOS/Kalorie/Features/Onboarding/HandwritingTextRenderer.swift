//
//  HandwritingTextRenderer.swift
//  Kalorie
//
//  Created by Josef Antoni on 27.11.2026.
//

import SwiftUI

struct HandwritingTextRenderer: TextRenderer {

    // MARK: - Properties

    var progress: Double

    var animatableData: Double {
        get { progress }
        set { progress = newValue }
    }

    private let slant: CGFloat = 0.45
    private let overhang: CGFloat = 4

    // MARK: - Functions

    func draw(layout: Text.Layout, in context: inout GraphicsContext) {
        let glyphs = layout.flatMap { line in line.flatMap { run in Array(run) } }
        var remaining = glyphs.reduce(0) { $0 + $1.typographicBounds.width } * progress
        for glyph in glyphs {
            let bounds = glyph.typographicBounds.rect
            guard remaining < bounds.width else {
                context.draw(glyph)
                remaining -= bounds.width
                continue
            }
            guard remaining > 0 else { return }
            var partial = context
            partial.clip(to: penPath(in: bounds.insetBy(dx: -overhang, dy: -overhang), fraction: remaining / bounds.width))
            partial.draw(glyph)
            return
        }
    }

    private func penPath(in rect: CGRect, fraction: CGFloat) -> Path {
        let lean = rect.height * slant
        let edge = rect.minX + (rect.width + lean) * fraction
        var path = Path()
        path.move(to: CGPoint(x: rect.minX, y: rect.minY))
        path.addLine(to: CGPoint(x: edge, y: rect.minY))
        path.addLine(to: CGPoint(x: edge - lean, y: rect.maxY))
        path.addLine(to: CGPoint(x: rect.minX, y: rect.maxY))
        path.closeSubpath()
        return path
    }
}

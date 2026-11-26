//
//  ScribbleGrainView.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import SwiftUI

private struct ScribbleSegment {

    // MARK: - Properties

    let start: CGPoint
    let control: CGPoint
    let end: CGPoint

    var length: CGFloat {
        let points = (0...24).map { point(at: CGFloat($0) / 24) }
        return zip(points, points.dropFirst()).reduce(0) { $0 + hypot($1.1.x - $1.0.x, $1.1.y - $1.0.y) }
    }

    // MARK: - Functions

    func point(at fraction: CGFloat) -> CGPoint {
        let rest = 1 - fraction
        return CGPoint(
            x: rest * rest * start.x + 2 * rest * fraction * control.x + fraction * fraction * end.x,
            y: rest * rest * start.y + 2 * rest * fraction * control.y + fraction * fraction * end.y
        )
    }

    func normalAngle(at fraction: CGFloat) -> CGFloat {
        let rest = 1 - fraction
        let deltaX = rest * (control.x - start.x) + fraction * (end.x - control.x)
        let deltaY = rest * (control.y - start.y) + fraction * (end.y - control.y)
        return atan2(deltaY, deltaX) + .pi / 2
    }
}

struct ScribbleShape: Shape {

    // MARK: - Properties

    static let sourceFrame = CGRect(x: 500, y: 160, width: 1575, height: 780)
    static let sourceLineWidth: CGFloat = 115

    private static let strokes: [(bottom: CGPoint, top: CGPoint)] = [
        (CGPoint(x: 590, y: 558), CGPoint(x: 568, y: 490)),
        (CGPoint(x: 585, y: 560), CGPoint(x: 615, y: 440)),
        (CGPoint(x: 590, y: 550), CGPoint(x: 685, y: 408)),
        (CGPoint(x: 610, y: 775), CGPoint(x: 743, y: 362)),
        (CGPoint(x: 715, y: 708), CGPoint(x: 828, y: 314)),
        (CGPoint(x: 745, y: 700), CGPoint(x: 910, y: 283)),
        (CGPoint(x: 796, y: 882), CGPoint(x: 1000, y: 318)),
        (CGPoint(x: 862, y: 848), CGPoint(x: 1055, y: 428)),
        (CGPoint(x: 955, y: 866), CGPoint(x: 1160, y: 305)),
        (CGPoint(x: 1030, y: 822), CGPoint(x: 1218, y: 242)),
        (CGPoint(x: 1128, y: 826), CGPoint(x: 1298, y: 258)),
        (CGPoint(x: 1182, y: 815), CGPoint(x: 1355, y: 290)),
        (CGPoint(x: 1240, y: 795), CGPoint(x: 1442, y: 275)),
        (CGPoint(x: 1335, y: 808), CGPoint(x: 1520, y: 390)),
        (CGPoint(x: 1440, y: 745), CGPoint(x: 1612, y: 222)),
        (CGPoint(x: 1532, y: 785), CGPoint(x: 1728, y: 298)),
        (CGPoint(x: 1560, y: 732), CGPoint(x: 1776, y: 286)),
        (CGPoint(x: 1640, y: 612), CGPoint(x: 1865, y: 302)),
        (CGPoint(x: 1735, y: 684), CGPoint(x: 1868, y: 422)),
        (CGPoint(x: 1800, y: 655), CGPoint(x: 1928, y: 482)),
        (CGPoint(x: 1876, y: 684), CGPoint(x: 2014, y: 534))
    ]

    // MARK: - Functions

    static func scale(in size: CGSize) -> CGFloat {
        min(size.width / sourceFrame.width, size.height / sourceFrame.height)
    }

    fileprivate func segments(in rect: CGRect) -> [ScribbleSegment] {
        let scale = Self.scale(in: rect.size)
        func convert(_ point: CGPoint) -> CGPoint {
            CGPoint(
                x: rect.midX + (point.x - Self.sourceFrame.midX) * scale,
                y: rect.midY + (point.y - Self.sourceFrame.midY) * scale
            )
        }
        let points = Self.strokes.flatMap { [$0.bottom, $0.top] }
        return zip(points, points.dropFirst()).enumerated().map { offset, pair in
            let (start, end) = pair
            let bend: CGFloat = (offset + 1).isMultiple(of: 3) ? 18 : -12
            let control = CGPoint(x: (start.x + end.x) / 2 + bend, y: (start.y + end.y) / 2 + bend / 2)
            return ScribbleSegment(start: convert(start), control: convert(control), end: convert(end))
        }
    }

    func path(in rect: CGRect) -> Path {
        let segments = segments(in: rect)
        var path = Path()
        guard let first = segments.first else { return path }
        path.move(to: first.start)
        for segment in segments {
            path.addQuadCurve(to: segment.end, control: segment.control)
        }
        return path
    }
}

private struct ScribbleTeethShape: Shape {

    // MARK: - Properties

    var progress: CGFloat

    var animatableData: CGFloat {
        get { progress }
        set { progress = newValue }
    }

    private let spacing: CGFloat = 1.8

    // MARK: - Functions

    func path(in rect: CGRect) -> Path {
        let segments = ScribbleShape().segments(in: rect)
        let lengths = segments.map(\.length)
        let reached = lengths.reduce(0, +) * progress
        let radius = (ScribbleShape.sourceLineWidth * ScribbleShape.scale(in: rect.size) - 1) / 2
        var generator = SeededGenerator(seed: 11)
        var path = Path()
        var travelled: CGFloat = 0
        for (segment, length) in zip(segments, lengths) {
            guard travelled < reached else { break }
            addCap(to: &path, center: segment.start, radius: radius, generator: &generator)
            let count = max(Int(length / spacing), 1)
            for step in 0...count {
                let fraction = CGFloat(step) / CGFloat(count)
                guard travelled + length * fraction <= reached else { return path }
                let center = segment.point(at: fraction)
                let angle = segment.normalAngle(at: fraction)
                addTooth(to: &path, center: center, angle: angle, radius: radius, generator: &generator)
                addTooth(to: &path, center: center, angle: angle + .pi, radius: radius, generator: &generator)
            }
            travelled += length
        }
        if progress >= 1, let last = segments.last {
            addCap(to: &path, center: last.end, radius: radius, generator: &generator)
        }
        return path
    }

    private func addCap(to path: inout Path, center: CGPoint, radius: CGFloat, generator: inout SeededGenerator) {
        let count = max(Int(2 * .pi * radius / spacing), 1)
        for step in 0..<count {
            let angle = 2 * .pi * CGFloat(step) / CGFloat(count)
            addTooth(to: &path, center: center, angle: angle, radius: radius, generator: &generator)
        }
    }

    private func addTooth(
        to path: inout Path,
        center: CGPoint,
        angle: CGFloat,
        radius: CGFloat,
        generator: inout SeededGenerator
    ) {
        let isLarge = Int.random(in: 0..<5, using: &generator) == 0
        let diameter = isLarge ? 2.6 : CGFloat.random(in: 1.1...1.8, using: &generator)
        let distance = radius + .random(in: -0.4...0.4, using: &generator)
        path.addEllipse(in: CGRect(
            x: center.x + cos(angle) * distance - diameter / 2,
            y: center.y + sin(angle) * distance - diameter / 2,
            width: diameter,
            height: diameter
        ))
    }
}

struct SeededGenerator: RandomNumberGenerator {

    // MARK: - Properties

    private var state: UInt64

    // MARK: - Init

    init(seed: UInt64) {
        state = seed
    }

    // MARK: - Functions

    mutating func next() -> UInt64 {
        state &+= 0x9E3779B97F4A7C15
        var value = state
        value = (value ^ (value >> 30)) &* 0xBF58476D1CE4E5B9
        value = (value ^ (value >> 27)) &* 0x94D049BB133111EB
        return value ^ (value >> 31)
    }
}

struct GrainTextureView: View {

    // MARK: - Body

    var body: some View {
        Canvas { context, size in
            var generator = SeededGenerator(seed: 7)
            context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(Color.accentColor))
            drawStreaks(in: context, size: size, generator: &generator)
            drawSpecks(in: context, size: size, generator: &generator)
        }
    }

    // MARK: - Functions

    private func drawStreaks(in context: GraphicsContext, size: CGSize, generator: inout SeededGenerator) {
        let count = Int(size.width * size.height / 90)
        for _ in 0..<count {
            let start = randomPoint(in: size, generator: &generator)
            let length = CGFloat.random(in: 6...40, using: &generator)
            var streak = Path()
            streak.move(to: start)
            streak.addLine(to: CGPoint(x: start.x + length * 0.45, y: start.y - length * 0.89))
            context.stroke(
                streak,
                with: .color(Color.white.opacity(.random(in: 0.03...0.22, using: &generator))),
                style: StrokeStyle(lineWidth: .random(in: 0.3...1.3, using: &generator), lineCap: .round)
            )
        }
    }

    private func drawSpecks(in context: GraphicsContext, size: CGSize, generator: inout SeededGenerator) {
        let count = Int(size.width * size.height / 45)
        for _ in 0..<count {
            let width = CGFloat.random(in: 0.4...1.4, using: &generator)
            let speck = CGRect(
                origin: randomPoint(in: size, generator: &generator),
                size: CGSize(width: width, height: width * .random(in: 0.6...1.6, using: &generator))
            )
            context.fill(
                Path(ellipseIn: speck),
                with: .color(Color.white.opacity(.random(in: 0.2...0.75, using: &generator)))
            )
        }
    }

    private func randomPoint(in size: CGSize, generator: inout SeededGenerator) -> CGPoint {
        CGPoint(
            x: .random(in: 0...size.width, using: &generator),
            y: .random(in: 0...size.height, using: &generator)
        )
    }
}

struct ScribbleGrainView: View {

    // MARK: - Properties

    let progress: CGFloat

    // MARK: - Body

    var body: some View {
        GrainTextureView()
            .mask {
                GeometryReader { proxy in
                    let width = ScribbleShape.sourceLineWidth * ScribbleShape.scale(in: proxy.size)
                    ZStack {
                        ScribbleShape()
                            .trim(from: 0, to: progress)
                            .stroke(style: StrokeStyle(lineWidth: width - 1, lineCap: .round, lineJoin: .round))
                        ScribbleTeethShape(progress: progress)
                    }
                }
            }
    }
}

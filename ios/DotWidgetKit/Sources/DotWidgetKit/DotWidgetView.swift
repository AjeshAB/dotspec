#if canImport(SwiftUI)
import SwiftUI

/// Draws a DotWidget with SwiftUI. Widget extensions and in-app galleries both use it,
/// and it follows the same layout rules as the Compose preview and the Glance hosts:
/// column/row lay children out with `gap` between them and `align` on the cross axis;
/// `grow` (and a spacer with no size) shares the leftover space; `fill` stretches across
/// the cross axis; stack overlays children at `align`.
///
/// The caller draws the theme background (a widget uses `containerBackground`), or passes
/// `drawsBackground: true` to get the rounded card used in the gallery.
///
/// Image nodes (v2) show the picture `images` returns for their `src` key, or a muted box
/// when it returns nil. Widgets should pass pictures they have already saved; never load
/// from the network while rendering.
///
/// Tap actions (v3): an app passes `onTap` to hear which action a tap chose (the widget's own,
/// or a container's), JavaScript actions included; a widget passes `actionButton` to wrap each
/// box with a JavaScript action in `Button(intent:)` (iOS 17 and later), and `tapURL` so other
/// taps become a `Link` to a URL the host app handles.
public struct DotWidgetView: View {
    let spec: DotWidgetSpec
    let resolver: BindingResolver
    let drawsBackground: Bool
    let images: (String) -> Image?
    let interactive: Bool
    let onTap: ((TapAction) -> Void)?
    let tapURL: ((TapAction) -> URL?)?
    let actionButton: ((TapAction, AnyView) -> AnyView)?

    public init(
        spec: DotWidgetSpec,
        device: DeviceSnapshot,
        drawsBackground: Bool = false,
        images: @escaping (String) -> Image? = { _ in nil },
        interactive: Bool = false,
        onTap: ((TapAction) -> Void)? = nil,
        tapURL: ((TapAction) -> URL?)? = nil,
        actionButton: ((TapAction, AnyView) -> AnyView)? = nil
    ) {
        self.spec = spec
        self.resolver = BindingResolver(spec: spec, device: device)
        self.drawsBackground = drawsBackground
        self.images = images
        self.interactive = interactive
        self.onTap = onTap
        self.tapURL = tapURL
        self.actionButton = actionButton
    }

    public var body: some View {
        let ctx = RenderContext(spec: spec, resolver: resolver, images: images,
                                interactive: interactive, onTap: onTap, tapURL: tapURL,
                                actionButton: actionButton)
        let content = NodeView(node: spec.root, ctx: ctx)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .modifier(WidgetTap(tap: spec.tap, onTap: onTap))
        if drawsBackground {
            content
                .background(Color(dot: spec.theme.bg, spec.theme))
                .clipShape(BoxShape(pill: spec.theme.pill, radius: CGFloat(spec.theme.radius)))
        } else {
            content
        }
    }
}

/// The widget's own tap action, heard by an app that passes onTap.
private struct WidgetTap: ViewModifier {
    let tap: TapAction?
    let onTap: ((TapAction) -> Void)?
    func body(content: Content) -> some View {
        if let tap, tap.kind != .none, let onTap {
            content.contentShape(Rectangle()).onTapGesture { onTap(tap) }
        } else {
            content
        }
    }
}

public extension Color {
    /// A colour token ("fg", "accent", "#RRGGBB", "#RRGGBBAA") resolved against a theme.
    init(dot token: String, _ theme: Theme) {
        let c = Colors.resolve(token, theme)
        self.init(.sRGB, red: c.r, green: c.g, blue: c.b, opacity: c.a)
    }
}

/// A rounded rectangle, or a capsule when pill is set. Insettable so borders draw inside it.
struct BoxShape: InsettableShape {
    var pill: Bool
    var radius: CGFloat
    var inset: CGFloat = 0

    func path(in rect: CGRect) -> Path {
        let r = rect.insetBy(dx: inset, dy: inset)
        if pill { return Capsule(style: .continuous).path(in: r) }
        return RoundedRectangle(cornerRadius: max(radius - inset, 0), style: .continuous).path(in: r)
    }

    func inset(by amount: CGFloat) -> BoxShape {
        var copy = self
        copy.inset += amount
        return copy
    }
}

struct RenderContext {
    let spec: DotWidgetSpec
    let resolver: BindingResolver
    var images: (String) -> Image? = { _ in nil }
    var interactive = false
    var onTap: ((TapAction) -> Void)?
    var tapURL: ((TapAction) -> URL?)?
    var actionButton: ((TapAction, AnyView) -> AnyView)?
    func color(_ token: String) -> Color { Color(dot: token, spec.theme) }
}

struct NodeView: View {
    let node: Node
    let ctx: RenderContext
    /// Whether the parent wants this node to take all the width or height it is offered.
    var expandWidth = false
    var expandHeight = false

    var body: some View {
        switch node {
        case .column(let c), .row(let c), .stack(let c):
            ContainerView(container: c, ctx: ctx, expandWidth: expandWidth, expandHeight: expandHeight)
        case .spacer(let s):
            if let size = s.size {
                Color.clear.frame(width: CGFloat(size), height: CGFloat(size))
            } else {
                Spacer(minLength: 0)
            }
        case .text(let t): TextNodeView(node: t, ctx: ctx)
        case .icon(let i): IconNodeView(node: i, ctx: ctx)
        case .progress(let p): ProgressNodeView(node: p, ctx: ctx)
        case .shape(let s): ShapeNodeView(node: s, ctx: ctx)
        case .chart(let c): ChartNodeView(node: c, ctx: ctx)
        case .grid(let g): GridNodeView(node: g, ctx: ctx)
        case .dotmatrix(let d): DotMatrixNodeView(node: d, ctx: ctx)
        case .clock(let c): ClockNodeView(node: c, ctx: ctx)
        case .image(let i): ImageNodeView(node: i, ctx: ctx)
        }
    }
}

// MARK: Containers

struct ContainerView: View {
    let container: Container
    let ctx: RenderContext
    let expandWidth: Bool
    let expandHeight: Bool

    var body: some View {
        if let tap = container.tap, tap.kind == .action, let wrap = ctx.actionButton {
            wrap(tap, AnyView(box))
        } else if let tap = container.tap, tap.kind != .none, tap.kind != .action, let url = ctx.tapURL?(tap) {
            Link(destination: url) { box }
        } else if let tap = container.tap, tap.kind != .none, let onTap = ctx.onTap {
            box.contentShape(Rectangle()).onTapGesture { onTap(tap) }
        } else {
            box
        }
    }

    private var box: some View {
        laidOut
            // When the container is bigger than its children, `align` places them on the cross
            // axis and `arrange` on the main axis, as Arrangement.spacedBy(gap, arrange) does.
            .frame(maxWidth: expandWidth ? .infinity : nil, maxHeight: expandHeight ? .infinity : nil,
                   alignment: contentAlignment)
            .padding(edgeInsets)
            // width and height (v2) are the box's outer size, padding included.
            .frame(width: container.width.map { CGFloat($0) }, height: container.height.map { CGFloat($0) },
                   alignment: contentAlignment)
            .background { fillView }
            .clipShape(shape)
            .overlay {
                if let border = container.border {
                    shape.strokeBorder(ctx.color(border), lineWidth: CGFloat(container.borderWidth))
                }
            }
    }

    private var edgeInsets: EdgeInsets {
        let i = container.insets
        return EdgeInsets(top: CGFloat(i.top), leading: CGFloat(i.start), bottom: CGFloat(i.bottom), trailing: CGFloat(i.end))
    }

    private var shape: BoxShape { BoxShape(pill: container.pill, radius: CGFloat(container.radius)) }

    @ViewBuilder private var fillView: some View {
        if let g = container.gradient, g.colors.count >= 2 {
            let line = Geometry.gradientUnitLine(g.angle)
            LinearGradient(colors: g.colors.map { ctx.color($0) },
                           startPoint: UnitPoint(x: line.start.x, y: line.start.y),
                           endPoint: UnitPoint(x: line.end.x, y: line.end.y))
        } else if let bg = container.bg {
            ctx.color(bg)
        } else {
            Color.clear
        }
    }

    private var contentAlignment: Alignment {
        switch container.kind {
        case .column: Alignment(horizontal: container.align.horizontal, vertical: container.arrange.vertical)
        case .row: Alignment(horizontal: container.arrange.horizontal, vertical: container.align.vertical)
        case .stack: Alignment(horizontal: container.stackAlign.horizontal.horizontal,
                               vertical: container.stackAlign.vertical.vertical)
        }
    }

    private var children: [(offset: Int, element: Node)] { Array(container.children.enumerated()) }

    @ViewBuilder private var laidOut: some View {
        switch container.kind {
        case .column:
            VStack(alignment: container.align.horizontal, spacing: CGFloat(container.gap)) {
                ForEach(children, id: \.offset) { _, child in
                    ChildView(child: child, ctx: ctx, alignment: contentAlignment,
                              expandWidth: child.fill, expandHeight: child.takesRemainingSpace,
                              shrinks: child.shrinksToFit(among: container.children))
                }
            }
        case .row:
            HStack(alignment: container.align.vertical, spacing: CGFloat(container.gap)) {
                ForEach(children, id: \.offset) { _, child in
                    ChildView(child: child, ctx: ctx, alignment: contentAlignment,
                              expandWidth: child.takesRemainingSpace, expandHeight: child.fill,
                              shrinks: child.shrinksToFit(among: container.children))
                }
            }
        case .stack:
            ZStack(alignment: contentAlignment) {
                ForEach(children, id: \.offset) { _, child in
                    let expand = child.fill || child.grow
                    ChildView(child: child, ctx: ctx, alignment: contentAlignment,
                              expandWidth: expand, expandHeight: expand)
                }
            }
        }
    }
}

struct ChildView: View {
    let child: Node
    let ctx: RenderContext
    let alignment: Alignment
    let expandWidth: Bool
    let expandHeight: Bool
    /// A grid that takes what its siblings leave and shrinks into it (see `shrinksToFit`).
    var shrinks = false

    var body: some View {
        NodeView(node: child, ctx: ctx, expandWidth: expandWidth, expandHeight: expandHeight)
            .frame(maxWidth: expandWidth ? .infinity : nil, maxHeight: expandHeight ? .infinity : nil,
                   alignment: alignment)
            // Fixed-size children keep their size; growing ones, and grids that shrink, share what is left.
            .layoutPriority(child.takesRemainingSpace || shrinks ? 0 : 1)
    }
}

extension Node {
    var takesRemainingSpace: Bool {
        if grow { return true }
        if case .spacer(let s) = self, s.size == nil { return true }
        return false
    }

    /// A grid sized by its cells can be taller or wider than the space its siblings leave it,
    /// which would push them (a game's buttons) off the widget. It is laid out last and shrinks
    /// to fit instead; not when a sibling takes the remaining space, which would split that space.
    /// The same rule as the Compose preview and the Glance renderer.
    func shrinksToFit(among siblings: [Node]) -> Bool {
        guard case .grid = self, !takesRemainingSpace else { return false }
        return !siblings.contains { $0.takesRemainingSpace }
    }
}

/// Lays out one view at most at its own size, and smaller, keeping its shape, when offered less.
struct ShrinkToFit: Layout {
    let width: CGFloat
    let height: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let s = scale(proposal)
        return CGSize(width: width * s, height: height * s)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        for view in subviews {
            view.place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: ProposedViewSize(bounds.size))
        }
    }

    private func scale(_ p: ProposedViewSize) -> CGFloat {
        let w = p.width.map { $0 / width } ?? 1
        let h = p.height.map { $0 / height } ?? 1
        return max(0, min(1, w, h))
    }
}

extension Align {
    var horizontal: HorizontalAlignment {
        switch self { case .start: .leading; case .center: .center; case .end: .trailing }
    }
    var vertical: VerticalAlignment {
        switch self { case .start: .top; case .center: .center; case .end: .bottom }
    }
    var textAlignment: TextAlignment {
        switch self { case .start: .leading; case .center: .center; case .end: .trailing }
    }
}

// MARK: Leaves

struct TextNodeView: View {
    let node: TextNode
    let ctx: RenderContext

    var body: some View {
        Text(ctx.resolver.text(node.value))
            .font(Self.font(node.font ?? ctx.spec.theme.font, node.style, weight: node.weight, size: node.size))
            .strikethrough(node.strike, color: ctx.color(node.color))
            .foregroundStyle(ctx.color(node.color))
            .multilineTextAlignment(node.align.textAlignment)
            .lineLimit(node.maxLines)
            .truncationMode(.tail)
            .minimumScaleFactor(0.8)
    }

    static func font(_ token: FontToken, _ style: TextStyleToken, weight w: FontWeightToken? = nil, size s: Int? = nil) -> Font {
        let size = CGFloat(s.map(Double.init) ?? style.size)
        let weight: Font.Weight
        if let w {
            weight = switch w {
            case .thin: .thin
            case .light: .light
            case .regular: .regular
            case .medium: .medium
            case .semibold: .semibold
            case .bold: .bold
            case .black: .black
            }
        } else {
            weight = switch style.weight {
            case ...300: .light
            case 600...: .bold
            case 500...: .medium
            default: .regular
            }
        }
        // The Noto tokens fall back to the system fonts that cover those scripts on iOS.
        switch token {
        case .serif: return .system(size: size, weight: weight, design: .serif)
        case .mono: return .system(size: size, weight: weight, design: .monospaced)
        case .condensed: return .system(size: size, weight: weight).width(.condensed)
        case .malayalam: return .custom("Malayalam Sangam MN", size: size).weight(weight)
        case .devanagari: return .custom("Kohinoor Devanagari", size: size).weight(weight)
        case .tamil: return .custom("Tamil Sangam MN", size: size).weight(weight)
        case .sans: return .system(size: size, weight: weight)
        }
    }
}

struct IconNodeView: View {
    let node: IconNode
    let ctx: RenderContext

    var body: some View {
        let name = ctx.resolver.icon(node.name)
        if let symbol = Icons.sfSymbols[name] {
            Image(systemName: symbol)
                .resizable()
                .scaledToFit()
                .frame(width: CGFloat(node.size), height: CGFloat(node.size))
                .foregroundStyle(ctx.color(node.color))
        }
    }
}

struct ProgressNodeView: View {
    let node: ProgressNode
    let ctx: RenderContext

    var body: some View {
        let fraction = ctx.resolver.fraction(node.value)
        let thickness = CGFloat(node.thickness)
        let wide = node.fill || node.grow
        switch node.kind {
        case .bar where node.segments > 1:
            let lit = Geometry.litSegments(node.segments, fraction)
            GeometryReader { geo in
                let gap = geo.size.width * Geometry.segmentGap(node.segments)
                HStack(spacing: CGFloat(gap)) {
                    ForEach(0..<node.segments, id: \.self) { i in
                        Capsule().fill(ctx.color(i < lit ? node.color : node.track))
                    }
                }
            }
            .frame(width: wide ? nil : CGFloat(node.size), height: thickness)
            .frame(maxWidth: wide ? .infinity : nil)
        case .bar:
            Capsule()
                .fill(ctx.color(node.track))
                .overlay(alignment: .leading) {
                    GeometryReader { geo in
                        Capsule().fill(ctx.color(node.color))
                            .frame(width: geo.size.width * fraction)
                    }
                }
                .frame(width: wide ? nil : CGFloat(node.size), height: thickness)
                .frame(maxWidth: wide ? .infinity : nil)
        case .ring, .arc:
            // A ring starts at 12 o'clock; an arc sweeps 270 degrees with the gap at the bottom.
            let sweep = node.kind == .arc ? Geometry.arcSweep / 360 : 1.0
            let rotation = node.kind == .arc ? Geometry.arcStart : -90
            ZStack {
                if node.segments > 1 {
                    let lit = Geometry.litSegments(node.segments, fraction)
                    let segs = Geometry.segments(node.segments, gapFraction: Geometry.segmentGap(node.segments))
                    ForEach(0..<segs.count, id: \.self) { i in
                        Circle()
                            .trim(from: segs[i].start * sweep, to: (segs[i].start + segs[i].length) * sweep)
                            .stroke(ctx.color(i < lit ? node.color : node.track), style: StrokeStyle(lineWidth: thickness, lineCap: .butt))
                    }
                } else {
                    Circle().trim(from: 0, to: sweep)
                        .stroke(ctx.color(node.track), style: StrokeStyle(lineWidth: thickness, lineCap: .round))
                    if fraction > 0 {
                        Circle()
                            .trim(from: 0, to: fraction * sweep)
                            .stroke(ctx.color(node.color), style: StrokeStyle(lineWidth: thickness, lineCap: .round))
                    }
                }
            }
            .rotationEffect(.degrees(rotation))
            .padding(thickness / 2)
            .frame(width: CGFloat(node.size), height: CGFloat(node.size))
        }
    }
}

struct ShapeNodeView: View {
    let node: ShapeNode
    let ctx: RenderContext

    var body: some View {
        let color = ctx.color(node.color)
        let radius = CGFloat(node.radius)
        switch node.shape {
        case .dot:
            Circle().fill(color).frame(width: CGFloat(node.size), height: CGFloat(node.size))
        case .line:
            RoundedRectangle(cornerRadius: radius).fill(color)
                .frame(width: node.width.map { CGFloat($0) }, height: CGFloat(node.size))
                .frame(maxWidth: node.width == nil ? .infinity : nil)
        case .rect:
            RoundedRectangle(cornerRadius: radius, style: .continuous).fill(color)
                .frame(width: CGFloat(node.width ?? node.size), height: CGFloat(node.height ?? node.size))
        }
    }
}

// MARK: v2 leaves

struct ChartNodeView: View {
    let node: ChartNode
    let ctx: RenderContext

    var body: some View {
        Canvas { gc, size in
            let w = Double(size.width), h = Double(size.height)
            let gap = Double(node.gap)
            switch node.kind {
            case .bar:
                if let track = node.track {
                    for r in Geometry.barSlots(node.values.count, width: w, height: h, gap: gap) {
                        gc.fill(Path(roundedRect: r, cornerRadius: CGFloat(node.radius)), with: .color(ctx.color(track)))
                    }
                }
                for (i, r) in Geometry.bars(node.values, node.max, width: w, height: h, gap: gap).enumerated() where r.height > 0 {
                    let token = node.highlight == nil || node.highlight == i ? node.color : node.dim
                    gc.fill(Path(roundedRect: r, cornerRadius: min(CGFloat(node.radius), r.width / 2, r.height / 2)),
                            with: .color(ctx.color(token)))
                }
            case .line, .area:
                let t = Double(node.thickness)
                let pts = Geometry.linePoints(node.values, node.max, width: w, height: h, inset: t / 2)
                guard let first = pts.first, let last = pts.last else { return }
                var line = Path()
                line.move(to: first)
                pts.dropFirst().forEach { line.addLine(to: $0) }
                if node.kind == .area {
                    var area = line
                    area.addLine(to: CGPoint(x: last.x, y: h))
                    area.addLine(to: CGPoint(x: first.x, y: h))
                    area.closeSubpath()
                    gc.fill(area, with: .color(ctx.color(node.color).opacity(0.25)))
                }
                gc.stroke(line, with: .color(ctx.color(node.color)),
                          style: StrokeStyle(lineWidth: CGFloat(t), lineCap: .round, lineJoin: .round))
                if let hi = node.highlight, hi >= 0, hi < pts.count {
                    let r = t * 2
                    gc.fill(Path(ellipseIn: CGRect(x: pts[hi].x - r, y: pts[hi].y - r, width: r * 2, height: r * 2)),
                            with: .color(ctx.color(node.color)))
                }
            }
        }
        .frame(width: node.width.map { CGFloat($0) }, height: CGFloat(node.height))
        .frame(maxWidth: node.width == nil ? .infinity : nil)
    }
}

struct GridNodeView: View {
    let node: GridNode
    let ctx: RenderContext

    var body: some View {
        let levels = Geometry.gridLevels(node, fraction: ctx.resolver.fraction)
        let indices = Geometry.gridColors(node)
        let cell = Double(node.cell), gap = Double(node.gap)
        let w = max(Double(node.cols) * cell + Double(node.cols - 1) * gap, 1)
        let h = max(Double(node.rows) * cell + Double(node.rows - 1) * gap, 1)
        // At its own size unless the space is smaller; then the whole board scales down.
        ShrinkToFit(width: CGFloat(w), height: CGFloat(h)) {
            Canvas { gc, size in
                let s = size.width / CGFloat(w)
                gc.scaleBy(x: s, y: s)
                for r in 0..<node.rows {
                    for c in 0..<node.cols {
                        let i = r * node.cols + c
                        let level = levels[i]
                        let rect = CGRect(x: Double(c) * (cell + gap), y: Double(r) * (cell + gap), width: cell, height: cell)
                        let path = node.shape == .dot ? Path(ellipseIn: rect) : Path(roundedRect: rect, cornerRadius: cell / 4)
                        let color: Color
                        if let palette = node.colors, let indices {
                            color = indices[i] > 0 ? ctx.color(palette[indices[i] - 1]) : ctx.color(node.track)
                        } else {
                            color = level > 0 ? ctx.color(node.color).opacity(Geometry.cellAlpha(level)) : ctx.color(node.track)
                        }
                        gc.fill(path, with: .color(color))
                    }
                }
            }
        }
    }
}

struct DotMatrixNodeView: View {
    let node: DotMatrixNode
    let ctx: RenderContext

    var body: some View {
        let layout = DotMatrixFont.layout(ctx.resolver.text(node.value))
        let size = DotMatrixFont.size(cols: layout.cols, dot: node.dot, gap: node.gap)
        let dot = Double(node.dot), step = Double(node.dot + node.gap)
        Canvas { gc, _ in
            for r in 0..<DotMatrixFont.rows {
                for c in 0..<layout.cols {
                    let on = layout.lit[r][c]
                    guard on || node.off != nil else { continue }
                    let rect = CGRect(x: Double(c) * step, y: Double(r) * step, width: dot, height: dot)
                    let path = node.shape == .dot ? Path(ellipseIn: rect) : Path(rect)
                    gc.fill(path, with: .color(ctx.color(on ? node.color : node.off!)))
                }
            }
        }
        .frame(width: CGFloat(max(size.width, 1)), height: CGFloat(size.height))
    }
}

struct ClockNodeView: View {
    let node: ClockNode
    let ctx: RenderContext

    var body: some View {
        let time = ctx.resolver.hourMinute(zone: node.zone)
        let angles = Geometry.handAngles(hour: time.hour, minute: time.minute)
        let s = Double(node.size)
        Canvas { gc, _ in
            let c = s / 2
            if let face = node.face {
                gc.fill(Path(ellipseIn: CGRect(x: 0, y: 0, width: s, height: s)), with: .color(ctx.color(face)))
            }
            let tickCount = node.ticks == .minutes ? 60 : (node.ticks == .hours ? 12 : 0)
            for i in 0..<tickCount {
                let major = node.ticks == .hours || i % 5 == 0
                let len = s * (major ? 0.08 : 0.04)
                let deg = Double(i) * 360 / Double(tickCount)
                var p = Path()
                p.move(to: Geometry.onCircle(cx: c, cy: c, r: c - s * 0.06, degreesFromTop: deg))
                p.addLine(to: Geometry.onCircle(cx: c, cy: c, r: c - s * 0.06 - len, degreesFromTop: deg))
                gc.stroke(p, with: .color(ctx.color(node.tickColor)),
                          style: StrokeStyle(lineWidth: max(1, s * (major ? 0.025 : 0.012)), lineCap: .round))
            }
            func hand(_ deg: Double, _ length: Double, _ width: Double, _ token: String) {
                var p = Path()
                p.move(to: CGPoint(x: c, y: c))
                p.addLine(to: Geometry.onCircle(cx: c, cy: c, r: length, degreesFromTop: deg))
                gc.stroke(p, with: .color(ctx.color(token)), style: StrokeStyle(lineWidth: width, lineCap: .round))
            }
            hand(angles.hour, c * 0.5, s * 0.05, node.hands)
            hand(angles.minute, c * 0.75, s * 0.035, node.accent)
            let dot = s * 0.04
            gc.fill(Path(ellipseIn: CGRect(x: c - dot, y: c - dot, width: dot * 2, height: dot * 2)), with: .color(ctx.color(node.accent)))
        }
        .frame(width: CGFloat(node.size), height: CGFloat(node.size))
    }
}

struct ImageNodeView: View {
    let node: ImageNode
    let ctx: RenderContext

    var body: some View {
        let wide = node.width == nil && (node.fill || node.grow)
        let tall = node.height == nil && (node.fill || node.grow)
        let shape = BoxShape(pill: node.pill, radius: CGFloat(node.radius))
        Group {
            if let image = ctx.images(node.src) {
                Color.clear.overlay {
                    image.resizable()
                        .aspectRatio(contentMode: node.fit == .cover ? .fill : .fit)
                        .blur(radius: CGFloat(node.blur) / 2)
                }
            } else {
                ctx.color(ctx.spec.theme.muted).opacity(0.35)
            }
        }
        .overlay { if let scrim = node.scrim { ctx.color(scrim) } }
        .frame(width: node.width.map { CGFloat($0) } ?? (wide ? nil : 48),
               height: node.height.map { CGFloat($0) } ?? (tall ? nil : 48))
        .frame(maxWidth: wide ? .infinity : nil, maxHeight: tall ? .infinity : nil)
        .clipShape(shape)
    }
}

extension BindingResolver {
    /// The time an analog clock shows: the device zone, or a clock data source's zone.
    func hourMinute(zone key: String?) -> (hour: Int, minute: Int) {
        if let key, case .clock(let src) = spec.source(key), let tz = TimeZone(identifier: src.tz) {
            let t = LocalDateTime(device.now, tz)
            return (t.hour, t.minute)
        }
        return (local.hour, local.minute)
    }
}
#endif

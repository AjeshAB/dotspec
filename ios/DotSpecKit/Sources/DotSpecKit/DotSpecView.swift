#if canImport(SwiftUI)
import SwiftUI

/// Draws a DotSpec with SwiftUI. Widget extensions and in-app galleries both use it,
/// and it follows the same layout rules as the Compose preview and the Glance hosts:
/// column/row lay children out with `gap` between them and `align` on the cross axis;
/// `grow` (and a spacer with no size) shares the leftover space; `fill` stretches across
/// the cross axis; stack overlays children at `align`.
///
/// The caller draws the theme background (a widget uses `containerBackground`), or passes
/// `drawsBackground: true` to get the rounded card used in the gallery.
public struct DotSpecView: View {
    let spec: DotSpec
    let resolver: BindingResolver
    let drawsBackground: Bool

    public init(spec: DotSpec, device: DeviceSnapshot, drawsBackground: Bool = false) {
        self.spec = spec
        self.resolver = BindingResolver(spec: spec, device: device)
        self.drawsBackground = drawsBackground
    }

    public var body: some View {
        let content = NodeView(node: spec.root, ctx: RenderContext(spec: spec, resolver: resolver))
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        if drawsBackground {
            content
                .background(Color(dot: spec.theme.bg, spec.theme))
                .clipShape(RoundedRectangle(cornerRadius: CGFloat(spec.theme.radius), style: .continuous))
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

struct RenderContext {
    let spec: DotSpec
    let resolver: BindingResolver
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
        laidOut
            // When the container is bigger than its children, `align` places them on the cross
            // axis and `arrange` on the main axis, as Arrangement.spacedBy(gap, arrange) does.
            .frame(maxWidth: expandWidth ? .infinity : nil, maxHeight: expandHeight ? .infinity : nil,
                   alignment: contentAlignment)
            .padding(CGFloat(container.padding))
            .background(container.bg.map { ctx.color($0) } ?? Color.clear)
            .clipShape(RoundedRectangle(cornerRadius: CGFloat(container.radius), style: .continuous))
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
                              expandWidth: child.fill, expandHeight: child.takesRemainingSpace)
                }
            }
        case .row:
            HStack(alignment: container.align.vertical, spacing: CGFloat(container.gap)) {
                ForEach(children, id: \.offset) { _, child in
                    ChildView(child: child, ctx: ctx, alignment: contentAlignment,
                              expandWidth: child.takesRemainingSpace, expandHeight: child.fill)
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

    var body: some View {
        NodeView(node: child, ctx: ctx, expandWidth: expandWidth, expandHeight: expandHeight)
            .frame(maxWidth: expandWidth ? .infinity : nil, maxHeight: expandHeight ? .infinity : nil,
                   alignment: alignment)
            // Fixed-size children keep their size; growing ones share what is left.
            .layoutPriority(child.takesRemainingSpace ? 0 : 1)
    }
}

extension Node {
    var takesRemainingSpace: Bool {
        if grow { return true }
        if case .spacer(let s) = self, s.size == nil { return true }
        return false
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
            .font(Self.font(node.font ?? ctx.spec.theme.font, node.style))
            .foregroundStyle(ctx.color(node.color))
            .multilineTextAlignment(node.align.textAlignment)
            .lineLimit(node.maxLines)
            .truncationMode(.tail)
            .minimumScaleFactor(0.8)
    }

    static func font(_ token: FontToken, _ style: TextStyleToken) -> Font {
        let size = CGFloat(style.size)
        let weight: Font.Weight = switch style.weight {
        case ...300: .light
        case 600...: .bold
        case 500...: .medium
        default: .regular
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
        let fraction = CGFloat(ctx.resolver.fraction(node.value))
        let thickness = CGFloat(node.thickness)
        switch node.kind {
        case .bar:
            Capsule()
                .fill(ctx.color(node.track))
                .overlay(alignment: .leading) {
                    GeometryReader { geo in
                        Capsule().fill(ctx.color(node.color))
                            .frame(width: geo.size.width * fraction)
                    }
                }
                .frame(width: node.fill || node.grow ? nil : CGFloat(node.size), height: thickness)
                .frame(maxWidth: node.fill || node.grow ? .infinity : nil)
        case .ring:
            ZStack {
                Circle().stroke(ctx.color(node.track), style: StrokeStyle(lineWidth: thickness, lineCap: .round))
                if fraction > 0 {
                    Circle()
                        .trim(from: 0, to: fraction)
                        .stroke(ctx.color(node.color), style: StrokeStyle(lineWidth: thickness, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                }
            }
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
#endif

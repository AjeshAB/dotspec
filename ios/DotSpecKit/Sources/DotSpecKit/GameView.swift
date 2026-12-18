#if canImport(SwiftUI)
import SwiftUI

/// The board, score and buttons of a game node, drawn from one state. Widgets use it as is;
/// `ctx.gameButton` wraps each button so a tap can step the saved game.
struct GameBoardView: View {
    let node: GameNode
    let ctx: RenderContext
    let state: GameState
    var paused: String?
    var onMove: ((GameMove) -> Void)?

    var body: some View {
        VStack(spacing: 4) {
            board
            if node.controls { controls }
        }
    }

    private var boardSize: CGSize {
        let cell = Double(node.cell), gap = Double(node.gap)
        return CGSize(width: Double(node.cols) * cell + Double(node.cols - 1) * gap,
                      height: Double(node.rows) * cell + Double(node.rows - 1) * gap)
    }

    private var board: some View {
        let cells = Games.paint(state, node)
        let sprites = Games.palette(node)
        let cell = Double(node.cell), step = Double(node.cell + node.gap)
        let track = ctx.color(node.track)
        let colors = sprites.map { ctx.color($0.color).opacity($0.opacity) }
        let cols = state.cols, rows = state.rows
        return ZStack {
            Canvas { gc, _ in
                for r in 0..<rows {
                    for c in 0..<cols {
                        let n = cells[r * cols + c]
                        let lit = n > 0 && n <= sprites.count
                        let color = lit ? colors[n - 1] : track
                        let shape = lit ? sprites[n - 1].shape : node.shape
                        let rect = CGRect(x: Double(c) * step, y: Double(r) * step, width: cell, height: cell)
                        let path = shape == .dot ? Path(ellipseIn: rect) : Path(roundedRect: rect, cornerRadius: cell / 4)
                        gc.fill(path, with: .color(color))
                    }
                }
            }
            if let paused {
                Text(paused)
                    .font(.system(size: 10, weight: .bold, design: .monospaced))
                    .foregroundStyle(ctx.color(ctx.spec.theme.fg))
                    .padding(.horizontal, 4)
                    .padding(.vertical, 2)
                    .background(ctx.color(ctx.spec.theme.bg).opacity(0.8), in: RoundedRectangle(cornerRadius: 4))
            }
        }
        .frame(width: max(boardSize.width, 1), height: max(boardSize.height, 1))
        .accessibilityLabel(Games.status(state, node))
    }

    private var controls: some View {
        HStack(spacing: 4) {
            Text(Games.status(state, node))
                .font(.system(size: 11, weight: .bold, design: .monospaced))
                .foregroundStyle(ctx.color(ctx.spec.theme.fg))
                .lineLimit(1)
                .padding(.trailing, 4)
            ForEach(Games.moves(node), id: \.self) { move in
                button(move)
            }
        }
        .frame(height: CGFloat(Limits.gameControlsHeight))
    }

    @ViewBuilder
    private func button(_ move: GameMove) -> some View {
        let label = Image(systemName: Self.symbol(move))
            .font(.system(size: 12, weight: .bold))
            .foregroundStyle(ctx.color(ctx.spec.theme.fg))
            .frame(width: 26, height: 26)
            .background(ctx.color(node.track), in: RoundedRectangle(cornerRadius: 6, style: .continuous))
            .contentShape(Rectangle())
        if let onMove {
            Button { onMove(move) } label: { label }.buttonStyle(.plain)
        } else if let wrap = ctx.gameButton {
            wrap(move, AnyView(label))
        } else {
            label
        }
    }

    static func symbol(_ move: GameMove) -> String {
        switch move {
        case .up: "arrowtriangle.up.fill"
        case .down: "arrowtriangle.down.fill"
        case .left: "arrowtriangle.left.fill"
        case .right: "arrowtriangle.right.fill"
        case .fire: "circle.fill"
        case .wait: "pause.fill"
        }
    }
}

/// A game node that plays in real time inside an app.
struct PlayableGameView: View {
    let node: GameNode
    let ctx: RenderContext
    @State private var state: GameState?
    @State private var playing = false

    var body: some View {
        let current = state ?? start()
        GameBoardView(
            node: node,
            ctx: ctx,
            state: current,
            paused: playing ? nil : (current.over ? "\(Games.status(current, node)) - TAP" : "TAP TO PLAY"),
            onMove: press
        )
        .contentShape(Rectangle())
        .onTapGesture { press(moves.contains(.fire) && playing ? .fire : .wait) }
        .gesture(
            DragGesture(minimumDistance: 12).onEnded { value in
                let dx = value.translation.width, dy = value.translation.height
                if abs(dx) > abs(dy) {
                    press(dx > 0 ? .right : .left)
                } else if moves.contains(.up) {
                    press(dy > 0 ? .down : .up)
                } else {
                    press(.fire)
                }
            }
        )
        .task(id: playing) {
            while playing, !Task.isCancelled {
                let seconds = Games.tickSeconds(state ?? start(), node)
                try? await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
                guard playing, !Task.isCancelled else { break }
                let next = Games.tick(state ?? start(), node)
                state = next
                if next.over { playing = false }
            }
        }
    }

    private var moves: [GameMove] { Games.moves(node) }

    private func start() -> GameState {
        if let g = ctx.game, Games.matches(g, node) { return g }
        return Games.start(node, seed: Int64.random(in: 1...Int64.max))
    }

    private func press(_ move: GameMove) {
        state = Games.steer(state ?? start(), node, move)
        playing = true
    }
}
#endif

import Foundation

// v3 checks: tap actions, game rules and html nodes. Ports of checkTap (DotSpecValidator.kt),
// GameRulesValidator.kt and HtmlRules (HtmlPage.kt): same checks, same codes.

extension DotSpecValidator {
    static let blockedSchemes: Set<String> = [
        "http", "https", "file", "ftp", "javascript", "data", "about", "blob", "content", "intent", "tel", "telprompt", "sms", "mailto",
        "facetime", "facetime-audio",
    ]
    private static let androidRe = try! NSRegularExpression(pattern: Limits.androidPackage)
    private static let iosRe = try! NSRegularExpression(pattern: Limits.iosScheme)

    static func checkTap(_ spec: DotSpec, _ t: TapAction, _ path: String, _ issues: inout [Issue]) {
        func err(_ p: String, _ msg: String) { issues.append(Issue(path: p, code: "tap", message: msg, severity: .error)) }
        let sheetFields = t.text != nil || !t.rows.isEmpty
        let appFields = t.android != nil || t.ios != nil
        switch t.kind {
        case .sheet:
            if t.title == nil && t.text == nil && t.rows.isEmpty { err(path, "A sheet needs a title, text or rows.") }
            if appFields { err(path, "android and ios are only for do app.") }
        case .app:
            if !appFields { err(path, "do app needs an android package, an ios URL scheme, or both.") }
            if sheetFields { err(path, "text and rows are only for do sheet.") }
        case .open, .none:
            if t.title != nil || sheetFields || appFields { err(path, "do \(t.kind.rawValue) takes no other fields.") }
        }
        if let s = t.title {
            text(&issues, "\(path).title", s, Limits.sheetTitleMax)
            template(spec, "\(path).title", s, &issues)
        }
        if let s = t.text {
            text(&issues, "\(path).text", s, Limits.textMaxLen)
            template(spec, "\(path).text", s, &issues)
        }
        if t.rows.count > Limits.sheetMaxRows { err("\(path).rows", "At most \(Limits.sheetMaxRows) rows.") }
        for (i, row) in t.rows.enumerated() {
            for (field, v) in [("label", row.label), ("value", row.value)] {
                let p = "\(path).rows[\(i)].\(field)"
                text(&issues, p, v, Limits.sheetLabelMax)
                template(spec, p, v, &issues)
            }
        }
        if let a = t.android, !matches(androidRe, a) || a.utf16.count > 100 {
            err("\(path).android", "Use an Android package id like com.spotify.music.")
        }
        if let i = t.ios {
            if !matches(iosRe, i) {
                err("\(path).ios", "Use an iOS URL scheme name like spotify, without :// or a path.")
            } else if blockedSchemes.contains(i.lowercased()) {
                err("\(path).ios", "Taps open apps, not web pages, files, calls or messages.")
            }
        }
    }

    static func checkRules(_ r: GameRules, _ cols: Int, _ rows: Int, _ path: String, _ issues: inout [Issue]) {
        func err(_ p: String, _ code: String, _ msg: String) { issues.append(Issue(path: p, code: code, message: msg, severity: .error)) }
        func coord(_ p: String, _ x: Int, _ y: Int) {
            if x < -cols || x >= cols || y < -rows || y >= rows {
                err(p, "range", "The cell [\(x), \(y)] is off the \(cols)x\(rows) board (negative numbers count from the right or bottom).")
            }
        }
        func rng(_ p: String, _ v: Int, _ lo: Int, _ hi: Int) { range(&issues, p, v, lo...hi) }

        if r.things.isEmpty || r.things.count > Limits.gameMaxThings {
            err("\(path).things", "rules", "A game needs 1 to \(Limits.gameMaxThings) things.")
        }
        var ids: [String] = []
        for (i, t) in r.things.enumerated() {
            let p = "\(path).things[\(i)]"
            if !matches(dataKey, t.id) {
                err("\(p).id", "thing", "Thing ids are lowercase letters, digits and _, starting with a letter, up to 16 chars.")
            } else if Limits.gameEdges.contains(t.id) {
                err("\(p).id", "thing", "\"\(t.id)\" names an edge of the board; pick another id.")
            } else if ids.contains(t.id) {
                err("\(p).id", "thing", "Two things are called \"\(t.id)\".")
            } else {
                ids.append(t.id)
            }
            if !Colors.isRef(t.color) { err("\(p).color", "color", "Use a theme token (bg, fg, accent, muted) or hex like #FF4D2E.") }
            if !t.opacity.isFinite || t.opacity < Limits.gameOpacityMin || t.opacity > 1.0 {
                err("\(p).opacity", "range", "opacity goes from \(Limits.gameOpacityMin) to 1.")
            }
            if let m = t.move {
                rng("\(p).move.dx", m.dx, -1, 1)
                rng("\(p).move.dy", m.dy, -1, 1)
                rng("\(p).move.every", m.every, 1, Limits.gameEveryMax)
                if m.dx == 0 && m.dy == 0 { err("\(p).move", "rules", "A move needs dx or dy.") }
            }
            if t.edge == .lose { err("\(p).edge", "rules", "Things can remove, wrap, bounce or stop at the edge; lose is for the player.") }
        }
        func known(_ p: String, _ id: String) {
            if !ids.contains(id) { err(p, "thing", "No thing is called \"\(id)\". Things: \(ids.joined(separator: ", ")).") }
        }

        let pl = r.player
        let pp = "\(path).player"
        known("\(pp).thing", pl.thing)
        if pl.x != nil || pl.y != nil { coord(pp, pl.x ?? 0, pl.y ?? 0) }
        rng("\(pp).every", pl.every, 1, Limits.gameEveryMax)
        rng("\(pp).fall", pl.fall, 0, Limits.gameEveryMax)
        rng("\(pp).jump", pl.jump, 1, Limits.gameJumpMax)
        if pl.edge == .remove || pl.edge == .bounce { err("\(pp).edge", "rules", "The player can wrap, stop or lose at the edge.") }
        var parts: Set<String> = [pl.thing]
        if let t = pl.tail {
            known("\(pp).tail.thing", t.thing)
            rng("\(pp).tail.length", t.length, 0, Limits.gameTailMax)
            if t.thing == pl.thing { err("\(pp).tail.thing", "rules", "The tail needs its own thing, so hits can tell the head from the tail.") }
            parts.insert(t.thing)
        }
        if let b = pl.body {
            known("\(pp).body.thing", b.thing)
            if b.cells.isEmpty || b.cells.count > Limits.gameBodyMax {
                err("\(pp).body.cells", "rules", "A body has 1 to \(Limits.gameBodyMax) cells.")
            }
            let reach = Limits.gameBodyReach
            for (i, c) in b.cells.enumerated() {
                if c.count != 2 {
                    err("\(pp).body.cells[\(i)]", "rules", "Each cell is [dx, dy].")
                } else if c.contains(where: { $0 < -reach || $0 > reach }) || (c[0] == 0 && c[1] == 0) {
                    err("\(pp).body.cells[\(i)]", "range", "Body cells are offsets from -\(reach) to \(reach), not [0, 0].")
                }
            }
            parts.insert(b.thing)
        }
        if let f = pl.fire {
            known("\(pp).fire.thing", f.thing)
            rng("\(pp).fire.max", f.max, 1, Limits.gameFireMax)
            if parts.contains(f.thing) {
                err("\(pp).fire.thing", "rules", "The player can't fire a part of itself.")
            } else if r.things.first(where: { $0.id == f.thing })?.move == nil {
                err("\(pp).fire.thing", "rules", "A fired thing needs a move.")
            }
        }

        if r.spawn.count > Limits.gameMaxSpawns { err("\(path).spawn", "rules", "At most \(Limits.gameMaxSpawns) spawns.") }
        for (i, s) in r.spawn.enumerated() {
            let p = "\(path).spawn[\(i)]"
            known("\(p).thing", s.thing)
            if parts.contains(s.thing) {
                err("\(p).thing", "rules", "The player, its tail and its body are placed by the player, not spawned.")
            }
            if let st = s.start { rng("\(p).start", st, 0, Limits.gameSpawnStartMax) }
            rng("\(p).every", s.every, 0, Limits.gameSpawnEveryMax)
            rng("\(p).keep", s.keep, 0, Limits.gameKeepMax)
            rng("\(p).max", s.max, 1, Limits.gameMaxEntities)
            switch s.at {
            case .cells:
                if let cells = s.cells, !cells.isEmpty {
                    if cells.count > Limits.gameSpawnCellsMax {
                        err("\(p).cells", "rules", "At most \(Limits.gameSpawnCellsMax) cells.")
                    } else {
                        for (j, c) in cells.enumerated() {
                            if c.count != 2 { err("\(p).cells[\(j)]", "rules", "Each cell is [x, y].") } else { coord("\(p).cells[\(j)]", c[0], c[1]) }
                        }
                    }
                } else {
                    err("\(p).cells", "rules", "at cells needs a list of [x, y] cells.")
                }
                if s.area != nil { err("\(p).area", "rules", "area is only for at area.") }
            case .area:
                if let a = s.area {
                    coord("\(p).area", a.x, a.y)
                    let x0 = a.x < 0 ? cols + a.x : a.x
                    let y0 = a.y < 0 ? rows + a.y : a.y
                    if a.w < 1 || a.h < 1 || x0 + a.w > cols || y0 + a.h > rows {
                        err("\(p).area", "range", "The area must fit on the \(cols)x\(rows) board.")
                    }
                } else {
                    err("\(p).area", "rules", "at area needs an area.")
                }
                if s.cells != nil { err("\(p).cells", "rules", "cells is only for at cells.") }
            default:
                if s.cells != nil || s.area != nil { err(p, "rules", "cells and area are only for at cells and at area.") }
            }
        }

        if r.hits.count > Limits.gameMaxHits { err("\(path).hits", "rules", "At most \(Limits.gameMaxHits) hits.") }
        for (i, h) in r.hits.enumerated() {
            let p = "\(path).hits[\(i)]"
            known("\(p).a", h.a)
            if !Limits.gameEdges.contains(h.b) { known("\(p).b", h.b) }
            rng("\(p).points", h.points, 1, Limits.gamePointsMax)
            if h.actions.isEmpty || h.actions.count > Limits.gameActionsMax {
                err("\(p).do", "rules", "A hit does 1 to \(Limits.gameActionsMax) actions.")
            }
            for a in h.actions {
                let target: String?
                switch a {
                case .removeA, .bounceA: target = h.a
                case .removeB, .bounceB: target = h.b
                default: target = nil
                }
                if let t = target {
                    if parts.contains(t) {
                        err("\(p).do", "rules", "\"\(t)\" is part of the player; it can't be removed or bounced. Use life, lose or reset.")
                    }
                    if Limits.gameEdges.contains(t) { err("\(p).do", "rules", "b is an edge here; it can't be removed or bounced.") }
                }
                if a == .grow && pl.tail == nil { err("\(p).do", "rules", "grow needs a player with a tail.") }
            }
        }

        if r.whenRules.count > Limits.gameMaxWhen { err("\(path).when", "rules", "At most \(Limits.gameMaxWhen) value rules.") }
        for (i, w) in r.whenRules.enumerated() {
            let p = "\(path).when[\(i)]"
            rng("\(p).at", w.at, 0, Limits.gameWhenAtMax)
            rng("\(p).points", w.points, 0, Limits.gamePointsMax)
            if w.actions.count > Limits.gameActionsMax {
                err("\(p).do", "rules", "A value rule does at most \(Limits.gameActionsMax) actions.")
            }
            for a in w.actions {
                if ([.removeA, .removeB, .bounceA, .bounceB] as [HitAction]).contains(a) {
                    err("\(p).do", "rules", "A value rule has no a or b; use score, grow, life, lose, win or reset.")
                }
                if a == .grow && pl.tail == nil { err("\(p).do", "rules", "grow needs a player with a tail.") }
            }
            if let sp = w.speed { range(&issues, "\(p).speed", sp, Limits.gameSpeed) }
            if (w.spawn == nil) != (w.every == nil) { err(p, "rules", "Give spawn and every together.") }
            if let sp = w.spawn, sp < 0 || sp >= r.spawn.count {
                err("\(p).spawn", "range", "spawn is an index into spawn: 0 to \(r.spawn.count - 1).")
            }
            if let e = w.every { rng("\(p).every", e, 0, Limits.gameSpawnEveryMax) }
            if w.actions.isEmpty && w.speed == nil && w.spawn == nil {
                err(p, "rules", "A value rule needs do, speed or spawn and every.")
            }
        }

        rng("\(path).lives", r.lives, 1, Limits.gameLivesMax)
        rng("\(path).goal", r.goal, 0, Limits.gameGoalMax)
        rng("\(path).scoreEvery", r.scoreEvery, 0, Limits.gameSpawnEveryMax)
        rng("\(path).faster", r.faster, 0, Limits.gameGoalMax)
        if let c = r.clear {
            known("\(path).clear", c)
            if ids.contains(c) && !r.spawn.contains(where: { $0.thing == c }) {
                err("\(path).clear", "rules", "Nothing spawns \"\(c)\", so the game would be won at once.")
            }
        }
    }

    static func checkHtml(_ node: HtmlNode, _ path: String, _ issues: inout [Issue]) {
        func err(_ p: String, _ code: String, _ msg: String) { issues.append(Issue(path: p, code: code, message: msg, severity: .error)) }
        func size(_ p: String, _ s: String, _ max: Int) {
            let n = s.utf16.count
            if n > max { err(p, "html", "At most \(max) characters (found \(n)).") }
        }
        size("\(path).html", node.html, Limits.htmlMax)
        size("\(path).css", node.css, Limits.cssMax)
        size("\(path).js", node.js, Limits.jsMax)
        if node.html.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { err("\(path).html", "html", "An html node needs some markup.") }
        let html = node.html.lowercased()
        if let tag = HtmlPage.blockedTags.first(where: { html.contains($0) }) {
            err("\(path).html", "html", "\"\(tag)>\" is not allowed. Put scripts in js; pages can't load other pages, forms or files.")
        }
        for (field, value) in [("html", node.html), ("css", node.css), ("js", node.js)] {
            let low = value.lowercased()
            let hit = HtmlPage.blockedText.first { $0 == "//" ? HtmlPage.hasLink(low, js: field == "js") : low.contains($0) }
            if let hit {
                err("\(path).\(field)", "html", "\"\(hit)\" is not allowed. Pages run offline: no links, network, storage, other windows or eval.")
            }
        }
        if let h = node.height, !Limits.box.contains(h) {
            err("\(path).height", "range", "height goes from \(Limits.box.lowerBound) to \(Limits.box.upperBound).")
        }
        if let l = node.label {
            let n = l.utf16.count
            if n > Limits.labelMaxLen { err("\(path).label", "length", "Text is \(n) characters; the limit is \(Limits.labelMaxLen).") }
        }
    }
}

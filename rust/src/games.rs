//! Checks for v3 game rules. Port of GameRulesValidator.kt: same checks, same order, same codes
//! (`thing`, `rules`, `range`, `color`).

use crate::model::*;
use crate::validate::limits::*;
use crate::validate::{range, Report, COLOR_REF, DATA_KEY};
use std::collections::BTreeSet;

pub(crate) fn check(r: &GameRules, cols: i32, rows: i32, path: &str, rep: &mut Report) {
    let coord = |rep: &mut Report, p: &str, x: i32, y: i32| {
        if x < -cols || x >= cols || y < -rows || y >= rows {
            rep.error(
                p,
                "range",
                format!("The cell [{x}, {y}] is off the {cols}x{rows} board (negative numbers count from the right or bottom)."),
            );
        }
    };

    // Things
    if r.things.is_empty() || r.things.len() > GAME_MAX_THINGS {
        rep.error(format!("{path}.things"), "rules", format!("A game needs 1 to {GAME_MAX_THINGS} things."));
    }
    let mut ids: Vec<String> = Vec::new();
    for (i, t) in r.things.iter().enumerate() {
        let p = format!("{path}.things[{i}]");
        if !DATA_KEY.is_match(&t.id) {
            rep.error(format!("{p}.id"), "thing", "Thing ids are lowercase letters, digits and _, starting with a letter, up to 16 chars.");
        } else if GAME_EDGES.contains(&t.id.as_str()) {
            rep.error(format!("{p}.id"), "thing", format!("\"{}\" names an edge of the board; pick another id.", t.id));
        } else if ids.contains(&t.id) {
            rep.error(format!("{p}.id"), "thing", format!("Two things are called \"{}\".", t.id));
        } else {
            ids.push(t.id.clone());
        }
        if !COLOR_REF.is_match(&t.color) {
            rep.error(format!("{p}.color"), "color", "Use a theme token (bg, fg, accent, muted) or hex like #FF4D2E.");
        }
        if !t.opacity.is_finite() || t.opacity < GAME_OPACITY_MIN || t.opacity > 1.0 {
            rep.error(format!("{p}.opacity"), "range", format!("opacity goes from {GAME_OPACITY_MIN} to 1."));
        }
        if let Some(m) = &t.motion {
            range(rep, &format!("{p}.move.dx"), m.dx, -1, 1);
            range(rep, &format!("{p}.move.dy"), m.dy, -1, 1);
            range(rep, &format!("{p}.move.every"), m.every, 1, GAME_EVERY_MAX);
            if m.dx == 0 && m.dy == 0 {
                rep.error(format!("{p}.move"), "rules", "A move needs dx or dy.");
            }
        }
        if t.edge == GameEdge::Lose {
            rep.error(format!("{p}.edge"), "rules", "Things can remove, wrap, bounce or stop at the edge; lose is for the player.");
        }
    }
    let known = |rep: &mut Report, p: &str, id: &str| {
        if !ids.iter().any(|x| x == id) {
            rep.error(p, "thing", format!("No thing is called \"{id}\". Things: {}.", ids.join(", ")));
        }
    };

    // Player
    let pl = &r.player;
    let pp = format!("{path}.player");
    known(rep, &format!("{pp}.thing"), &pl.thing);
    if pl.x.is_some() || pl.y.is_some() {
        coord(rep, &pp, pl.x.unwrap_or(0), pl.y.unwrap_or(0));
    }
    range(rep, &format!("{pp}.every"), pl.every, 1, GAME_EVERY_MAX);
    range(rep, &format!("{pp}.fall"), pl.fall, 0, GAME_EVERY_MAX);
    range(rep, &format!("{pp}.jump"), pl.jump, 1, GAME_JUMP_MAX);
    if matches!(pl.edge, GameEdge::Remove | GameEdge::Bounce) {
        rep.error(format!("{pp}.edge"), "rules", "The player can wrap, stop or lose at the edge.");
    }
    let mut parts: BTreeSet<String> = BTreeSet::from([pl.thing.clone()]);
    if let Some(t) = &pl.tail {
        known(rep, &format!("{pp}.tail.thing"), &t.thing);
        range(rep, &format!("{pp}.tail.length"), t.length, 0, GAME_TAIL_MAX);
        if t.thing == pl.thing {
            rep.error(format!("{pp}.tail.thing"), "rules", "The tail needs its own thing, so hits can tell the head from the tail.");
        }
        parts.insert(t.thing.clone());
    }
    if let Some(b) = &pl.body {
        known(rep, &format!("{pp}.body.thing"), &b.thing);
        if b.cells.is_empty() || b.cells.len() > GAME_BODY_MAX {
            rep.error(format!("{pp}.body.cells"), "rules", format!("A body has 1 to {GAME_BODY_MAX} cells."));
        }
        for (i, c) in b.cells.iter().enumerate() {
            let reach = GAME_BODY_REACH;
            if c.len() != 2 {
                rep.error(format!("{pp}.body.cells[{i}]"), "rules", "Each cell is [dx, dy].");
            } else if c.iter().any(|v| *v < -reach || *v > reach) || (c[0] == 0 && c[1] == 0) {
                rep.error(format!("{pp}.body.cells[{i}]"), "range", format!("Body cells are offsets from -{reach} to {reach}, not [0, 0]."));
            }
        }
        parts.insert(b.thing.clone());
    }
    if let Some(f) = &pl.fire {
        known(rep, &format!("{pp}.fire.thing"), &f.thing);
        range(rep, &format!("{pp}.fire.max"), f.max, 1, GAME_FIRE_MAX);
        if parts.contains(&f.thing) {
            rep.error(format!("{pp}.fire.thing"), "rules", "The player can't fire a part of itself.");
        } else if r.things.iter().find(|t| t.id == f.thing).and_then(|t| t.motion.as_ref()).is_none() {
            rep.error(format!("{pp}.fire.thing"), "rules", "A fired thing needs a move.");
        }
    }

    // Spawns
    if r.spawn.len() > GAME_MAX_SPAWNS {
        rep.error(format!("{path}.spawn"), "rules", format!("At most {GAME_MAX_SPAWNS} spawns."));
    }
    for (i, s) in r.spawn.iter().enumerate() {
        let p = format!("{path}.spawn[{i}]");
        known(rep, &format!("{p}.thing"), &s.thing);
        if parts.contains(&s.thing) {
            rep.error(format!("{p}.thing"), "rules", "The player, its tail and its body are placed by the player, not spawned.");
        }
        if let Some(st) = s.start {
            range(rep, &format!("{p}.start"), st, 0, GAME_SPAWN_START_MAX);
        }
        range(rep, &format!("{p}.every"), s.every, 0, GAME_SPAWN_EVERY_MAX);
        range(rep, &format!("{p}.keep"), s.keep, 0, GAME_KEEP_MAX);
        range(rep, &format!("{p}.max"), s.max, 1, GAME_MAX_ENTITIES);
        match s.at {
            SpawnAt::Cells => {
                match &s.cells {
                    None => rep.error(format!("{p}.cells"), "rules", "at cells needs a list of [x, y] cells."),
                    Some(cells) if cells.is_empty() => rep.error(format!("{p}.cells"), "rules", "at cells needs a list of [x, y] cells."),
                    Some(cells) if cells.len() > GAME_SPAWN_CELLS_MAX => {
                        rep.error(format!("{p}.cells"), "rules", format!("At most {GAME_SPAWN_CELLS_MAX} cells."))
                    }
                    Some(cells) => {
                        for (j, c) in cells.iter().enumerate() {
                            if c.len() != 2 {
                                rep.error(format!("{p}.cells[{j}]"), "rules", "Each cell is [x, y].");
                            } else {
                                coord(rep, &format!("{p}.cells[{j}]"), c[0], c[1]);
                            }
                        }
                    }
                }
                if s.area.is_some() {
                    rep.error(format!("{p}.area"), "rules", "area is only for at area.");
                }
            }
            SpawnAt::Area => {
                match &s.area {
                    None => rep.error(format!("{p}.area"), "rules", "at area needs an area."),
                    Some(a) => {
                        coord(rep, &format!("{p}.area"), a.x, a.y);
                        let x0 = if a.x < 0 { cols + a.x } else { a.x };
                        let y0 = if a.y < 0 { rows + a.y } else { a.y };
                        if a.w < 1 || a.h < 1 || x0 + a.w > cols || y0 + a.h > rows {
                            rep.error(format!("{p}.area"), "range", format!("The area must fit on the {cols}x{rows} board."));
                        }
                    }
                }
                if s.cells.is_some() {
                    rep.error(format!("{p}.cells"), "rules", "cells is only for at cells.");
                }
            }
            _ => {
                if s.cells.is_some() || s.area.is_some() {
                    rep.error(&p, "rules", "cells and area are only for at cells and at area.");
                }
            }
        }
    }

    // Hits
    if r.hits.len() > GAME_MAX_HITS {
        rep.error(format!("{path}.hits"), "rules", format!("At most {GAME_MAX_HITS} hits."));
    }
    for (i, h) in r.hits.iter().enumerate() {
        let p = format!("{path}.hits[{i}]");
        known(rep, &format!("{p}.a"), &h.a);
        if !GAME_EDGES.contains(&h.b.as_str()) {
            known(rep, &format!("{p}.b"), &h.b);
        }
        range(rep, &format!("{p}.points"), h.points, 1, GAME_POINTS_MAX);
        if h.actions.is_empty() || h.actions.len() > GAME_ACTIONS_MAX {
            rep.error(format!("{p}.do"), "rules", format!("A hit does 1 to {GAME_ACTIONS_MAX} actions."));
        }
        for a in &h.actions {
            let target = match a {
                HitAction::RemoveA | HitAction::BounceA => Some(&h.a),
                HitAction::RemoveB | HitAction::BounceB => Some(&h.b),
                _ => None,
            };
            if let Some(t) = target {
                if parts.contains(t) {
                    rep.error(
                        format!("{p}.do"),
                        "rules",
                        format!("\"{t}\" is part of the player; it can't be removed or bounced. Use life, lose or reset."),
                    );
                }
                if GAME_EDGES.contains(&t.as_str()) {
                    rep.error(format!("{p}.do"), "rules", "b is an edge here; it can't be removed or bounced.");
                }
            }
            if *a == HitAction::Grow && pl.tail.is_none() {
                rep.error(format!("{p}.do"), "rules", "grow needs a player with a tail.");
            }
        }
    }

    // Value rules
    if r.when_rules.len() > GAME_MAX_WHEN {
        rep.error(format!("{path}.when"), "rules", format!("At most {GAME_MAX_WHEN} value rules."));
    }
    for (i, w) in r.when_rules.iter().enumerate() {
        let p = format!("{path}.when[{i}]");
        range(rep, &format!("{p}.at"), w.at, 0, GAME_WHEN_AT_MAX);
        range(rep, &format!("{p}.points"), w.points, 0, GAME_POINTS_MAX);
        if w.actions.len() > GAME_ACTIONS_MAX {
            rep.error(format!("{p}.do"), "rules", format!("A value rule does at most {GAME_ACTIONS_MAX} actions."));
        }
        for a in &w.actions {
            if matches!(a, HitAction::RemoveA | HitAction::RemoveB | HitAction::BounceA | HitAction::BounceB) {
                rep.error(format!("{p}.do"), "rules", "A value rule has no a or b; use score, grow, life, lose, win or reset.");
            }
            if *a == HitAction::Grow && pl.tail.is_none() {
                rep.error(format!("{p}.do"), "rules", "grow needs a player with a tail.");
            }
        }
        if let Some(sp) = w.speed {
            range(rep, &format!("{p}.speed"), sp, GAME_SPEED.0, GAME_SPEED.1);
        }
        if w.spawn.is_none() != w.every.is_none() {
            rep.error(&p, "rules", "Give spawn and every together.");
        }
        if let Some(sp) = w.spawn {
            if sp < 0 || sp as usize >= r.spawn.len() {
                rep.error(format!("{p}.spawn"), "range", format!("spawn is an index into spawn: 0 to {}.", r.spawn.len() as i64 - 1));
            }
        }
        if let Some(e) = w.every {
            range(rep, &format!("{p}.every"), e, 0, GAME_SPAWN_EVERY_MAX);
        }
        if w.actions.is_empty() && w.speed.is_none() && w.spawn.is_none() {
            rep.error(&p, "rules", "A value rule needs do, speed or spawn and every.");
        }
    }

    // Ending
    range(rep, &format!("{path}.lives"), r.lives, 1, GAME_LIVES_MAX);
    range(rep, &format!("{path}.goal"), r.goal, 0, GAME_GOAL_MAX);
    range(rep, &format!("{path}.scoreEvery"), r.score_every, 0, GAME_SPAWN_EVERY_MAX);
    range(rep, &format!("{path}.faster"), r.faster, 0, GAME_GOAL_MAX);
    if let Some(c) = &r.clear {
        known(rep, &format!("{path}.clear"), c);
        if ids.contains(c) && !r.spawn.iter().any(|s| &s.thing == c) {
            rep.error(format!("{path}.clear"), "rules", format!("Nothing spawns \"{c}\", so the game would be won at once."));
        }
    }
}

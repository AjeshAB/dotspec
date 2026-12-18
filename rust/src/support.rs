//! Where a widget works, from its spec alone. Mirrors Support.kt; hosts show it as platform
//! badges and filter on it. DotSpec knows nothing of feeds or filters: this is only a report.

use crate::model::*;
use serde::{Deserialize, Serialize};

/// How a widget works in one place: inside the host app, or on the home screen.
#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "lowercase")]
pub enum SupportLevel {
    /// Works as designed.
    Live,
    /// A game played one move per button tap instead of in real time.
    Turns,
    /// A picture of an html page, taken by the host app; tapping opens the live page.
    Snapshot,
}

/// What one platform can do with a widget. `full` is false when some part of it does nothing there.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct PlatformSupport {
    pub full: bool,
    pub app: SupportLevel,
    pub home: SupportLevel,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub notes: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct Support {
    pub android: PlatformSupport,
    pub ios: PlatformSupport,
}

fn push(notes: &mut Vec<String>, s: &str) {
    if !notes.iter().any(|n| n == s) {
        notes.push(s.to_string());
    }
}

impl Support {
    pub fn of(spec: &DotSpec) -> Support {
        let (mut game, mut html) = (false, false);
        let mut taps: Vec<(&TapAction, bool)> = Vec::new(); // action, on a container
        if let Some(t) = &spec.tap {
            taps.push((t, false));
        }
        spec.root.walk(1, &mut |n, _| {
            match n {
                Node::Game(_) => game = true,
                Node::Html(_) => html = true,
                _ => {}
            }
            if let Some(t) = n.container().and_then(|c| c.tap) {
                taps.push((t, true));
            }
        });
        let home = if html {
            SupportLevel::Snapshot
        } else if game {
            SupportLevel::Turns
        } else {
            SupportLevel::Live
        };
        let (mut a, mut i) = (Vec::new(), Vec::new());
        let (mut a_full, mut i_full) = (true, true);
        if html {
            push(&mut a, "Home screen shows a picture of the page");
            push(&mut i, "Home screen shows a picture of the page");
        }
        if game {
            push(&mut a, "Home screen game moves one step per tap");
            push(&mut i, "Home screen game moves one step per tap (iOS 17 or later)");
        }
        for (t, _) in taps.iter().filter(|(t, _)| t.kind == TapKind::App) {
            if t.android.is_none() {
                a_full = false;
                push(&mut a, "Opens an app only on iPhone");
            }
            if t.ios.is_none() {
                i_full = false;
                push(&mut i, "Opens an app only on Android");
            }
        }
        if spec.size == WidgetSize::Small && taps.iter().any(|(_, c)| *c) {
            push(&mut i, "Small iPhone widgets use one tap action for the whole widget");
        }
        Support {
            android: PlatformSupport { full: a_full, app: SupportLevel::Live, home, notes: a },
            ios: PlatformSupport { full: i_full, app: SupportLevel::Live, home, notes: i },
        }
    }
}

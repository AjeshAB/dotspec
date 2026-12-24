//! Where a widget works, from its trees and what it uses. Mirrors Support.kt; hosts show it as platform
//! badges and filter on it. DotWidget knows nothing of feeds or filters: this is only a report.

use crate::model::*;
use serde::{Deserialize, Serialize};

/// How a widget works in one place: inside the host app, or on the home screen.
#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "lowercase")]
pub enum SupportLevel {
    /// Works as designed.
    Live,
    /// A game that moves one step per tap instead of in real time.
    Turns,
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
    /// From a drawn tree alone.
    pub fn of(spec: &DotWidgetSpec) -> Support {
        Support::of_widget(&[spec], 0, &[])
    }

    /// From a widget's trees, its tick (0 when it doesn't tick) and the phone data it uses.
    /// Mirrors Support.of(info, trees) in Kotlin.
    pub fn of_widget(trees: &[&DotWidgetSpec], tick: i32, uses: &[String]) -> Support {
        let mut taps: Vec<(&TapAction, bool)> = Vec::new(); // action, on a container
        for spec in trees {
            if let Some(t) = &spec.tap {
                taps.push((t, false));
            }
            spec.root.walk(1, &mut |n, _| {
                if let Some(t) = n.container().and_then(|c| c.tap) {
                    taps.push((t, true));
                }
            });
        }
        let home = if tick > 0 { SupportLevel::Turns } else { SupportLevel::Live };
        let (mut a, mut i) = (Vec::new(), Vec::new());
        let (mut a_full, mut i_full) = (true, true);
        if tick > 0 {
            push(&mut a, "Home screen game moves one step per tap");
            push(&mut i, "Home screen game moves one step per tap");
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
        if taps.iter().any(|(t, _)| t.kind == TapKind::Action) {
            push(&mut i, "Buttons on the home screen need iOS 17 or later");
        }
        if trees.iter().any(|s| s.size == WidgetSize::Small) && taps.iter().any(|(_, c)| *c) {
            push(&mut i, "Small iPhone widgets use one tap action for the whole widget");
        }
        let android_only: Vec<&str> = uses
            .iter()
            .filter_map(|u| match u.as_str() {
                "audio" => Some("ringer mode"),
                "alarm" => Some("next alarm"),
                "dnd" => Some("Do Not Disturb"),
                _ => None,
            })
            .collect();
        if !android_only.is_empty() {
            i_full = false;
            push(&mut i, &format!("No {} on iPhone", android_only.join(", ")));
        }
        Support {
            android: PlatformSupport { full: a_full, app: SupportLevel::Live, home, notes: a },
            ios: PlatformSupport { full: i_full, app: SupportLevel::Live, home, notes: i },
        }
    }
}

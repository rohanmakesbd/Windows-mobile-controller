use super::*;

fn bind(action: &str, outputs: Vec<Output>, mode: PressMode) -> (Action, Binding) {
    (
        Action {
            id: action.into(),
            display_name: action.into(),
            control_type: ControlType::Button,
            user_editable: true,
        },
        Binding {
            action: action.into(),
            outputs,
            mode,
            source: DetectionSource::UserConfirmed,
            confidence: Confidence::Verified,
            repeat_ms: 100,
        },
    )
}

fn key(k: &str) -> Output {
    Output::Key {
        key: k.into(),
        modifiers: vec![],
    }
}

fn engine(items: Vec<(Action, Binding)>) -> Engine<MockBackend> {
    let mut p = Profile::new("t", "T");
    p.input_mode = InputMode::Hybrid;
    for (a, b) in items {
        p.actions.push(a);
        p.bindings.push(b);
    }
    ug_core::validate_profile(&p).expect("test profile valid");
    let mut e = Engine::new(MockBackend::default());
    e.set_profile(Some(p));
    e.backend_mut().log.clear();
    e
}

const SPACE: u16 = 0x20;

#[test]
fn hold_press_release_pairs() {
    let mut e = engine(vec![bind("JUMP", vec![key("SPACE")], PressMode::Hold)]);
    e.handle_button("JUMP", true, 0);
    e.handle_button("JUMP", true, 1); // duplicate press ignored
    assert_eq!(
        e.backend().log,
        vec![Cmd::KeyDown {
            vk: SPACE,
            extended: false
        }]
    );
    e.handle_button("JUMP", false, 2);
    assert_eq!(e.backend().log.len(), 2);
    assert_eq!(e.held_count(), 0);
}

#[test]
fn unknown_action_is_ignored() {
    let mut e = engine(vec![bind("JUMP", vec![key("SPACE")], PressMode::Hold)]);
    e.handle_button("FLY", true, 0);
    assert!(e.backend().log.is_empty());
}

#[test]
fn shared_key_is_refcounted() {
    let mut e = engine(vec![
        bind("JUMP", vec![key("SPACE")], PressMode::Hold),
        bind("BRAKE", vec![key("SPACE")], PressMode::Hold),
    ]);
    e.handle_button("JUMP", true, 0);
    e.handle_button("BRAKE", true, 0);
    e.handle_button("JUMP", false, 1);
    assert_eq!(e.held_count(), 1, "still held by BRAKE");
    e.handle_button("BRAKE", false, 2);
    assert_eq!(e.held_count(), 0);
    let ups = e
        .backend()
        .log
        .iter()
        .filter(|c| matches!(c, Cmd::KeyUp { .. }))
        .count();
    assert_eq!(ups, 1);
}

#[test]
fn modifiers_wrap_key() {
    let out = Output::Key {
        key: "R".into(),
        modifiers: vec!["LCTRL".into()],
    };
    let mut e = engine(vec![bind("QS", vec![out], PressMode::Hold)]);
    e.handle_button("QS", true, 0);
    e.handle_button("QS", false, 1);
    let log = &e.backend().log;
    assert_eq!(
        log[0],
        Cmd::KeyDown {
            vk: 0xA2,
            extended: false
        }
    );
    assert_eq!(
        log[1],
        Cmd::KeyDown {
            vk: 0x52,
            extended: false
        }
    );
    assert_eq!(
        log[2],
        Cmd::KeyUp {
            vk: 0x52,
            extended: false
        }
    );
    assert_eq!(
        log[3],
        Cmd::KeyUp {
            vk: 0xA2,
            extended: false
        }
    );
}

#[test]
fn toggle_mode() {
    let mut e = engine(vec![bind("CROUCH", vec![key("LCTRL")], PressMode::Toggle)]);
    e.handle_button("CROUCH", true, 0);
    e.handle_button("CROUCH", false, 1);
    assert_eq!(e.held_count(), 1);
    e.handle_button("CROUCH", true, 2);
    e.handle_button("CROUCH", false, 3);
    assert_eq!(e.held_count(), 0);
}

#[test]
fn tap_mode_releases_on_tick() {
    let mut e = engine(vec![bind("USE", vec![key("E")], PressMode::Tap)]);
    e.handle_button("USE", true, 100);
    assert_eq!(e.held_count(), 1);
    e.tick(110);
    assert_eq!(e.held_count(), 1);
    e.tick(100 + TAP_MS);
    assert_eq!(e.held_count(), 0);
}

#[test]
fn repeat_mode_toggles_and_stops_released() {
    let mut e = engine(vec![bind("FIRE", vec![key("F")], PressMode::Repeat)]);
    e.handle_button("FIRE", true, 0); // down
    e.tick(49); // before half (50)
    assert_eq!(e.held_count(), 1);
    e.tick(50); // up
    assert_eq!(e.held_count(), 0);
    e.tick(100); // down
    assert_eq!(e.held_count(), 1);
    e.handle_button("FIRE", false, 110);
    assert_eq!(e.held_count(), 0);
    e.tick(500);
    assert_eq!(e.held_count(), 0);
}

#[test]
fn stick_to_wasd_with_deadzone() {
    let out = Output::StickKeys {
        up: "W".into(),
        down: "S".into(),
        left: "A".into(),
        right: "D".into(),
        threshold: 0.4,
    };
    let mut e = engine(vec![bind("MOVE", vec![out], PressMode::Hold)]);
    e.handle_axis("MOVE", 0.05, 0.05); // inside deadzone
    assert_eq!(e.held_count(), 0);
    e.handle_axis("MOVE", 0.0, 1.0);
    assert_eq!(e.held_count(), 1); // W
    e.handle_axis("MOVE", 0.9, 0.9);
    assert_eq!(e.held_count(), 2); // W + D
    e.handle_axis("MOVE", 0.0, 0.0);
    assert_eq!(e.held_count(), 0);
}

#[test]
fn stick_to_mouse_moves_over_time() {
    let mut e = engine(vec![bind(
        "LOOK",
        vec![Output::MouseMove { sensitivity: 1.0 }],
        PressMode::Hold,
    )]);
    e.handle_axis("LOOK", 1.0, 0.0);
    e.tick(0);
    e.tick(10);
    let moved: i32 = e
        .backend()
        .log
        .iter()
        .map(|c| {
            if let Cmd::MouseMove { dx, .. } = c {
                *dx
            } else {
                0
            }
        })
        .sum();
    assert!(moved > 0, "mouse should have moved right, got {moved}");
    e.handle_axis("LOOK", 0.0, 0.0);
    let n = e.backend().log.len();
    e.tick(20);
    assert_eq!(e.backend().log.len(), n, "no movement after release");
}

#[test]
fn motion_accumulates_fractions() {
    let mut e = engine(vec![bind(
        "AIM",
        vec![Output::MouseMove { sensitivity: 0.5 }],
        PressMode::Hold,
    )]);
    e.handle_motion("AIM", 1.0, 0.0); // 0.5 -> nothing yet
    assert!(e.backend().log.is_empty());
    e.handle_motion("AIM", 1.0, 0.0); // 1.0 -> emit
    assert_eq!(e.backend().log, vec![Cmd::MouseMove { dx: 1, dy: 0 }]);
}

#[test]
fn release_all_clears_everything_and_disable_blocks_input() {
    let mut e = engine(vec![
        bind("JUMP", vec![key("SPACE")], PressMode::Hold),
        bind(
            "FIRE",
            vec![Output::Mouse {
                button: MouseButton::Left,
            }],
            PressMode::Hold,
        ),
    ]);
    e.handle_button("JUMP", true, 0);
    e.handle_button("FIRE", true, 0);
    assert_eq!(e.held_count(), 2);
    e.set_enabled(false); // emergency stop
    assert_eq!(e.held_count(), 0);
    e.handle_button("JUMP", true, 1);
    assert_eq!(e.held_count(), 0, "ignored while disabled");
    e.set_enabled(true);
    e.handle_button("JUMP", true, 2);
    assert_eq!(e.held_count(), 1);
}

#[test]
fn profile_switch_releases_held_keys() {
    let mut e = engine(vec![bind("JUMP", vec![key("SPACE")], PressMode::Hold)]);
    e.handle_button("JUMP", true, 0);
    e.set_profile(None);
    assert_eq!(e.held_count(), 0);
}

#[test]
fn drop_releases() {
    let mut e = engine(vec![bind("JUMP", vec![key("SPACE")], PressMode::Hold)]);
    e.handle_button("JUMP", true, 0);
    // Can't inspect after drop; verify release_all equivalent via set_enabled path above.
    e.release_all();
    assert!(e.backend().log.contains(&Cmd::KeyUp {
        vk: SPACE,
        extended: false
    }));
}

#[test]
fn trigger_digital_and_pad() {
    let mut e = engine(vec![
        bind("BRAKE", vec![key("S")], PressMode::Hold),
        bind(
            "LTRIG",
            vec![Output::PadButton {
                button: GamepadButton::Lt,
            }],
            PressMode::Hold,
        ),
    ]);
    e.handle_trigger("BRAKE", 0.8, 0);
    assert_eq!(e.held_count(), 1);
    e.handle_trigger("BRAKE", 0.2, 1);
    assert_eq!(e.held_count(), 0);
    e.handle_trigger("LTRIG", 0.7, 2);
    assert_eq!(
        e.backend().log.last(),
        Some(&Cmd::PadTrigger {
            right: false,
            value: 0.7
        })
    );
}

#[test]
fn system_mouse_actions_work_without_a_profile() {
    let mut e = Engine::new(MockBackend::default());
    e.handle_motion("SYS_MOUSE", 10.0, 4.0);
    e.handle_button("SYS_CLICK_LEFT", true, 0);
    e.handle_button("SYS_CLICK_LEFT", false, 100);
    assert_eq!(
        e.backend().log,
        vec![
            Cmd::MouseMove { dx: 15, dy: 6 },
            Cmd::MouseDown(MouseButton::Left),
            Cmd::MouseUp(MouseButton::Left),
        ]
    );
}

#[test]
fn keyboard_and_stick_presets_work_without_a_profile() {
    let mut e = Engine::new(MockBackend::default());
    e.handle_button("KEY_SPACE", true, 0);
    e.handle_button("KEY_SPACE", false, 100);
    e.handle_axis("SYS_WASD", 0.0, 1.0);
    e.handle_axis("SYS_WASD", 0.0, 0.0);
    e.handle_axis("SYS_ARROWS", -1.0, 0.0);
    e.release_all();
    let down = |vk, extended| Cmd::KeyDown { vk, extended };
    let up = |vk, extended| Cmd::KeyUp { vk, extended };
    assert_eq!(
        e.backend().log,
        vec![
            down(0x20, false),
            up(0x20, false),
            down(0x57, false),
            up(0x57, false),
            down(0x25, true),
            up(0x25, true),
        ]
    );
}

#[test]
fn windows_key_and_unknown_keys_are_refused() {
    let mut e = Engine::new(MockBackend::default());
    e.handle_button("KEY_LWIN", true, 0);
    e.handle_button("KEY_NOPE", true, 0);
    assert!(e.backend().log.is_empty());
}

#[test]
fn a_very_quick_key_tap_is_held_long_enough_for_games_to_see_it() {
    let mut e = Engine::new(MockBackend::default());
    e.handle_button("KEY_A", true, 100);
    e.handle_button("KEY_A", false, 101);
    assert_eq!(e.held_count(), 1);
    e.tick(100 + TAP_MS);
    assert_eq!(e.held_count(), 0);
    assert_eq!(e.backend().log.len(), 2);

    // Pressing again before the delayed release still gives two separate presses.
    e.handle_button("KEY_A", true, 200);
    e.handle_button("KEY_A", false, 201);
    e.handle_button("KEY_A", true, 202);
    e.tick(300);
    assert_eq!(e.held_count(), 1);
    e.handle_button("KEY_A", false, 400);
    assert_eq!(e.held_count(), 0);
    assert_eq!(e.backend().log.len(), 6);
}

#[test]
fn scrolling_follows_the_finger_and_wheel_buttons_step_one_notch() {
    let mut e = Engine::new(MockBackend::default());
    e.handle_motion("SYS_SCROLL", 0.0, -10.0);
    e.handle_motion("SYS_SCROLL", 4.0, 0.0);
    e.handle_button("SYS_SCROLL_UP", true, 0);
    e.handle_button("SYS_SCROLL_UP", false, 1);
    e.handle_button("SYS_SCROLL_DOWN", true, 2);
    let wheel = |delta, horizontal| Cmd::MouseWheel { delta, horizontal };
    assert_eq!(
        e.backend().log,
        vec![
            wheel(-30, false),
            wheel(-12, true),
            wheel(120, false),
            wheel(-120, false),
        ]
    );
}

#[test]
fn shortcuts_press_modifiers_first_and_release_them_last() {
    let mut e = Engine::new(MockBackend::default());
    e.handle_button("SYS_SC_COPY", true, 0);
    e.handle_button("SYS_SC_COPY", false, 100);
    let down = |vk, extended| Cmd::KeyDown { vk, extended };
    let up = |vk, extended| Cmd::KeyUp { vk, extended };
    assert_eq!(
        e.backend().log,
        vec![
            down(0xA2, false),
            down(0x43, false),
            up(0x43, false),
            up(0xA2, false)
        ]
    );
}

#[test]
fn typed_text_keeps_bangla_and_emoji_and_drops_control_characters() {
    let mut e = Engine::new(MockBackend::default());
    e.handle_text("আ😀\u{7}\n");
    let mut want: Vec<Cmd> = "আ😀".encode_utf16().map(Cmd::Char).collect();
    want.push(Cmd::KeyDown {
        vk: 0x0D,
        extended: false,
    });
    want.push(Cmd::KeyUp {
        vk: 0x0D,
        extended: false,
    });
    assert_eq!(e.backend().log, want);
}

#[test]
fn power_actions_fire_once_and_obey_the_emergency_stop() {
    let mut e = Engine::new(MockBackend::default());
    e.handle_button("SYS_POWER_LOCK", true, 0);
    e.handle_button("SYS_POWER_LOCK", false, 100);
    e.set_enabled(false);
    e.handle_button("SYS_POWER_SHUTDOWN", true, 200);
    e.handle_text("x");
    assert_eq!(e.backend().log, vec![Cmd::Power(PowerAction::Lock)]);
}

#[test]
fn pointer_is_clamped_and_respects_emergency_stop() {
    let mut e = Engine::new(MockBackend::default());
    e.handle_pointer(0.0, 1.0);
    e.handle_pointer(-3.0, 7.0);
    e.handle_pointer(f32::NAN, 0.5);
    let corner = Cmd::MouseTo { x: 0, y: u16::MAX };
    assert_eq!(e.backend().log, vec![corner.clone(), corner]);
    e.backend_mut().log.clear();
    e.set_enabled(false);
    e.handle_pointer(0.5, 0.5);
    assert!(e.backend().log.is_empty());
}

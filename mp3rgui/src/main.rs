#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use mp3rgui::app::Mp3rgainApp;
use mp3rgui::{panic_hook, startup};

fn main() {
    panic_hook::install();

    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default()
            .with_inner_size([1100.0, 700.0])
            .with_min_inner_size([700.0, 500.0])
            .with_drag_and_drop(true),
        renderer: startup::renderer(),
        ..Default::default()
    };

    if let Err(e) = eframe::run_native(
        "mp3rgain",
        options,
        Box::new(|cc| Ok(Box::new(Mp3rgainApp::new(cc)))),
    ) {
        let msg = startup::startup_error_message(startup::classify(&e), &e.to_string());
        eprintln!("{msg}");
        rfd::MessageDialog::new()
            .set_title("mp3rgain Error")
            .set_description(&msg)
            .set_level(rfd::MessageLevel::Error)
            .show();
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .run(tauri::generate_context!())
        .expect("error while running CloudNest");
}

#[cfg(test)]
mod tests {
    #[test]
    fn bootstrap_compiles() {
        assert_eq!(env!("CARGO_PKG_NAME"), "cloudnest");
    }
}

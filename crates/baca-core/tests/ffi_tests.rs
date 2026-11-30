use baca_core::ffi::BacaCore;
use baca_core::ffi_models::DownloadProgressListener;
use std::io::Write;
use std::sync::{Arc, Mutex};
use tempfile::TempDir;
use zip::write::SimpleFileOptions;
use zip::ZipWriter;

fn write_sample_epub(path: &std::path::Path) {
    let file = std::fs::File::create(path).expect("create epub");
    let mut zip = ZipWriter::new(file);
    let opts = SimpleFileOptions::default().compression_method(zip::CompressionMethod::Stored);
    zip.start_file("META-INF/container.xml", opts).unwrap();
    zip.write_all(br#"<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>"#).unwrap();
    zip.start_file("content.opf", opts).unwrap();
    zip.write_all(br#"<package><metadata><dc:title>FFI Book</dc:title><dc:creator>FFI Author</dc:creator></metadata><manifest><item id="c1" href="c1.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="c1"/></spine></package>"#).unwrap();
    zip.start_file("c1.xhtml", opts).unwrap();
    zip.write_all(br#"<html><body><h1>Chapter One</h1><p>Hello native reader.</p></body></html>"#).unwrap();
    zip.finish().unwrap();
}

#[test]
fn test_baca_core_end_to_end_lifecycle_and_delete_path_safety() {
    let data_dir = TempDir::new().expect("temp data dir");
    let external_dir = TempDir::new().expect("external dir");
    let staged_epub = external_dir.path().join("staged.epub");
    let innocent_external_file = external_dir.path().join("keep_me.txt");
    write_sample_epub(&staged_epub);
    std::fs::write(&innocent_external_file, b"important").unwrap();

    let core = BacaCore::open(data_dir.path().to_string_lossy().to_string()).expect("open core");
    let imported = core
        .import_file(staged_epub.to_string_lossy().to_string(), "staged.epub".to_string())
        .expect("import epub file");
    assert_eq!(imported.title, "FFI Book");
    assert_eq!(imported.total_chapters, 1);

    let blocks_book = core.parse_epub_blocks(imported.file_path.clone()).expect("parse blocks");
    assert_eq!(blocks_book.chapters.len(), 1);
    assert!(!blocks_book.chapters[0].blocks.is_empty());

    core.update_progress(imported.id.clone(), 0, 0.75).expect("update progress");
    let added = core
        .toggle_bookmark(imported.id.clone(), 0, "Chapter One".into(), "Hello".into())
        .expect("toggle bookmark");
    assert!(added);

    let backup = core.export_backup_json().expect("export backup");
    assert!(backup.contains("FFI Book"));

    core.delete_book(imported.id.clone(), innocent_external_file.to_string_lossy().to_string())
        .expect("delete book");
    assert!(innocent_external_file.exists(), "Must never delete outside books_dir");
    assert!(core.get_all_books().expect("list").is_empty());
}

#[test]
fn test_live_archive_search_download_progress_and_open() {
    let data_dir = TempDir::new().expect("temp data dir");
    let core = BacaCore::open(data_dir.path().to_string_lossy().to_string()).expect("open core");

    let results = core.search_online("goodytwoshoes00newyiala".into(), 1, true).expect("search");
    let target = results
        .into_iter()
        .find(|b| b.identifier == "goodytwoshoes00newyiala")
        .expect("must find Archive.org EPUB item");

    struct CaptureProgress(Arc<Mutex<Vec<f32>>>);
    impl DownloadProgressListener for CaptureProgress {
        fn on_progress(&self, progress: f32) {
            if let Ok(mut guard) = self.0.lock() {
                guard.push(progress);
            }
        }
    }

    let captured = Arc::new(Mutex::new(Vec::new()));
    let saved = core
        .download_online_book(
            target.identifier.clone(),
            target.title.clone(),
            target.creator.clone(),
            "epub".into(),
            target.epub_url.clone(),
            Box::new(CaptureProgress(Arc::clone(&captured))),
        )
        .expect("live Archive.org EPUB download & import must succeed");

    assert!(!saved.title.is_empty());
    assert_ne!(saved.title, "Untitled Book", "Must keep Explore title when OPF omits dc:title");
    assert!(saved.total_chapters > 0);
    assert!(captured.lock().unwrap().last().copied().unwrap_or(0.0) >= 0.99);

    let reader_book = core.parse_epub_blocks(saved.file_path.clone()).expect("open downloaded EPUB");
    assert!(!reader_book.chapters.is_empty());
}

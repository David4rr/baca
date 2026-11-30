use baca_core::blocks::{html_to_blocks, ReaderBlock};
use baca_core::engine::http::is_allowed_download_host;
use baca_core::engine::updater::is_newer_version;
use baca_core::ffi::BacaCore;
use std::io::Write;
use tempfile::TempDir;
use zip::write::SimpleFileOptions;
use zip::ZipWriter;

fn build_xss_epub_bytes() -> Vec<u8> {
    let mut cursor = std::io::Cursor::new(Vec::new());
    {
        let mut zip = ZipWriter::new(&mut cursor);
        let opts = SimpleFileOptions::default().compression_method(zip::CompressionMethod::Stored);
        zip.start_file("META-INF/container.xml", opts).unwrap();
        zip.write_all(br#"<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>"#).unwrap();
        zip.start_file("content.opf", opts).unwrap();
        zip.write_all(br#"<package><metadata><dc:title>Adversarial</dc:title><dc:creator>Tester</dc:creator></metadata><manifest><item id="c1" href="c1.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="c1"/></spine></package>"#).unwrap();
        zip.start_file("c1.xhtml", opts).unwrap();
        zip.write_all(br#"<html><head><style>body{display:none}</style><script>alert(1)</script></head><body><h1>Safe Heading</h1><svg onload="evil()"></svg><p onclick="steal()">Hello <a href="javascript:alert(2)">link</a> world</p><iframe src="https://evil.example"></iframe></body></html>"#).unwrap();
        zip.finish().unwrap();
    }
    cursor.into_inner()
}

fn build_empty_spine_epub_bytes() -> Vec<u8> {
    let mut cursor = std::io::Cursor::new(Vec::new());
    {
        let mut zip = ZipWriter::new(&mut cursor);
        let opts = SimpleFileOptions::default().compression_method(zip::CompressionMethod::Stored);
        zip.start_file("META-INF/container.xml", opts).unwrap();
        zip.write_all(br#"<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>"#).unwrap();
        zip.start_file("content.opf", opts).unwrap();
        zip.write_all(br#"<package><metadata><dc:title>Empty</dc:title></metadata><manifest/><spine/></package>"#).unwrap();
        zip.finish().unwrap();
    }
    cursor.into_inner()
}

#[test]
fn rejects_spoofed_and_insecure_download_hosts() {
    assert!(is_allowed_download_host("https://archive.org/download/x/a.epub"));
    assert!(is_allowed_download_host("https://dn721605.ca.archive.org/0/items/a.epub"));
    assert!(is_allowed_download_host("https://www.gutenberg.org/ebooks/1.epub3.images"));

    // Extreme / spoofing attempts must be rejected
    assert!(!is_allowed_download_host("http://archive.org/download/x/a.epub"));
    assert!(!is_allowed_download_host("https://archive.org.evil.com/a.epub"));
    assert!(!is_allowed_download_host("https://evil.com/https://archive.org/a.epub"));
    assert!(!is_allowed_download_host("https://user@archive.org/a.epub"));
    assert!(!is_allowed_download_host("https://archive.org@evil.com/a.epub"));
    assert!(!is_allowed_download_host("https://archive.org\\@evil.com/a.epub"));
    assert!(!is_allowed_download_host("javascript:alert(1)"));
    assert!(!is_allowed_download_host(""));
}

#[test]
fn rejects_corrupt_empty_and_invalid_imports_without_orphans() {
    let dir = TempDir::new().unwrap();
    let core = BacaCore::open(dir.path().to_string_lossy().to_string()).unwrap();
    let books_dir = dir.path().join("books");

    assert!(core.import_bytes("empty.epub".into(), vec![]).is_err());
    assert!(core.import_bytes("bad_ext.txt".into(), b"hello".to_vec()).is_err());
    assert!(core.import_bytes(".epub".into(), b"PK".to_vec()).is_err());
    assert!(core.import_bytes("notzip.epub".into(), b"corrupt".to_vec()).is_err());
    assert!(core.import_bytes("zero_chapters.epub".into(), build_empty_spine_epub_bytes()).is_err());
    assert!(core.import_file("/nonexistent/../outside.epub".into(), "outside.epub".into()).is_err());

    assert!(core.get_all_books().unwrap().is_empty());
    let leftover = std::fs::read_dir(&books_dir).unwrap().count();
    assert_eq!(leftover, 0, "Failed imports must never leave orphaned files in books_dir");
}

#[test]
fn strips_xss_vectors_during_epub_reader_block_extraction() {
    let dir = TempDir::new().unwrap();
    let core = BacaCore::open(dir.path().to_string_lossy().to_string()).unwrap();
    let saved = core
        .import_bytes("xss_probe.epub".into(), build_xss_epub_bytes())
        .expect("valid structure should import");

    let parsed = core.parse_epub_blocks(saved.file_path).expect("parse blocks");
    let blocks = &parsed.chapters[0].blocks;
    let joined: String = blocks
        .iter()
        .map(|b| match b {
            ReaderBlock::Heading { text, .. }
            | ReaderBlock::Paragraph { text }
            | ReaderBlock::Blockquote { text } => text.as_str(),
            ReaderBlock::Divider => "",
        })
        .collect::<Vec<_>>()
        .join(" ");

    assert!(joined.contains("Safe Heading"));
    assert!(joined.contains("Hello link world"));
    assert!(!joined.contains("alert("));
    assert!(!joined.contains("display:none"));
    assert!(!joined.contains("evil()"));
    assert!(html_to_blocks("<svg onload=alert(1)><script>x</script><p>hidden</p></svg>").is_empty());
    assert_eq!(
        html_to_blocks("<svg onload=alert(1)><script>x</script></svg><p>ok</p>"),
        vec![ReaderBlock::Paragraph { text: "ok".into() }]
    );
}

#[test]
fn backup_restore_rejects_malformed_json_and_handles_extremes() {
    let dir = TempDir::new().unwrap();
    let core = BacaCore::open(dir.path().to_string_lossy().to_string()).unwrap();
    assert!(core.import_backup_json("".into()).is_err());
    assert!(core.import_backup_json("{invalid".into()).is_err());
    assert!(core.import_backup_json("[]".into()).is_err());

    assert!(is_newer_version("v3.5.10", "3.5.2"));
    assert!(!is_newer_version("3.5.2", "3.5.2"));
    assert!(!is_newer_version("3.5.2-rc1", "3.5.2"));
}

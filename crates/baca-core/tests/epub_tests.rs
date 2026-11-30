use baca_core::engine::{parse_epub, parse_epub_for_reader, parse_epub_metadata};
use std::io::Write;
use tempfile::NamedTempFile;
use zip::write::SimpleFileOptions;
use zip::ZipWriter;

#[test]
fn test_parse_valid_epub() {
    let mut temp = NamedTempFile::new().expect("Should create temp file");
    {
        let mut zip = ZipWriter::new(&mut temp);
        let options = SimpleFileOptions::default().compression_method(zip::CompressionMethod::Stored);

        zip.start_file("mimetype", options).unwrap();
        zip.write_all(b"application/epub+zip").unwrap();

        zip.start_file("META-INF/container.xml", options).unwrap();
        zip.write_all(br#"<?xml version="1.0"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>"#).unwrap();

        zip.start_file("OEBPS/content.opf", options).unwrap();
        zip.write_all(br#"<?xml version="1.0" encoding="utf-8"?>
<package version="2.0" xmlns="http://www.idpf.org/2007/opf" unique-identifier="BookId">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Test Book Title</dc:title>
    <dc:creator>Test Author</dc:creator>
  </metadata>
  <manifest>
    <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="ch1"/>
  </spine>
</package>"#).unwrap();

        zip.start_file("OEBPS/ch1.xhtml", options).unwrap();
        zip.write_all(br#"<?xml version="1.0" encoding="utf-8"?>
<!DOCTYPE html>
<html>
  <head><title>Chapter 1</title></head>
  <body>
    <h1>Chapter 1: The Beginning</h1>
    <p>It was a dark and stormy night in the world of systems programming.</p>
  </body>
</html>"#).unwrap();

        zip.finish().unwrap();
    }

    let parsed = parse_epub(temp.path()).expect("Should parse synthetic EPUB cleanly");
    assert_eq!(parsed.title, "Test Book Title");
    assert_eq!(parsed.author, "Test Author");
    assert_eq!(parsed.chapters.len(), 1);
    assert_eq!(parsed.chapters[0].title, "Chapter 1: The Beginning");
    assert!(parsed.chapters[0].html_content.contains("dark and stormy night"));
    assert_eq!(parsed.toc.len(), 1);
    assert_eq!(parsed.toc[0].title, "Chapter 1: The Beginning");
}

#[test]
fn test_minified_single_line_opf_and_nested_heading_and_epub3_cover() {
    let mut temp = NamedTempFile::new().expect("temp epub");
    {
        let mut zip = ZipWriter::new(&mut temp);
        let options = SimpleFileOptions::default().compression_method(zip::CompressionMethod::Stored);

        zip.start_file("META-INF/container.xml", options).unwrap();
        zip.write_all(br#"<container><rootfiles><rootfile full-path='content.opf'/></rootfiles></container>"#).unwrap();

        // Minified single-line OPF with single quotes, xml:id trap, and EPUB3 cover-image
        zip.start_file("content.opf", options).unwrap();
        zip.write_all(
            br#"<package><metadata><dc:title><span>Minified</span> Book</dc:title><dc:creator>Ada</dc:creator></metadata><manifest><item xml:id='trap' id='cover' href='cover.png' media-type='image/png' properties='cover-image'/><item id='c1' href='c1.xhtml' media-type='application/xhtml+xml'/><item id='c2' href='c2.xhtml' media-type='application/xhtml+xml'/></manifest><spine><itemref idref='c1'/><itemref idref='c2'/></spine></package>"#,
        ).unwrap();

        zip.start_file("cover.png", options).unwrap();
        zip.write_all(&[137, 80, 78, 71, 13, 10, 26, 10]).unwrap();

        zip.start_file("c1.xhtml", options).unwrap();
        zip.write_all(br#"<html><body><h1><span>Bab Satu</span></h1><p>Halo</p></body></html>"#).unwrap();

        zip.start_file("c2.xhtml", options).unwrap();
        zip.write_all(br#"<html><body><h2>Bab Dua</h2><p>Dunia</p></body></html>"#).unwrap();

        zip.finish().unwrap();
    }

    let meta = parse_epub_metadata(temp.path()).expect("metadata parse");
    assert_eq!(meta.title, "Minified Book");
    assert_eq!(meta.author, "Ada");
    assert_eq!(meta.total_chapters, 2);
    assert!(meta.cover_image.as_deref().unwrap_or("").starts_with("data:image/png;base64,"));

    let reader = parse_epub_for_reader(temp.path()).expect("reader parse");
    assert!(reader.cover_image.is_none(), "reader parse skips redundant cover encoding");
    assert_eq!(reader.chapters.len(), 2);
    assert_eq!(reader.chapters[0].title, "Bab Satu");
    assert_eq!(reader.chapters[1].title, "Bab Dua");
}

#[test]
fn test_corrupted_epub_fails_fast() {
    let mut temp = NamedTempFile::new().expect("temp bad file");
    temp.write_all(b"not a zip archive at all").unwrap();
    assert!(parse_epub_metadata(temp.path()).is_err());
    assert!(parse_epub_for_reader(temp.path()).is_err());
}

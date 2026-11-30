use baca_core::engine::archive::{get_archive_format_file, search_archive};

#[tokio::test]
async fn test_format_detection_and_query() {
    let results = search_archive("pride and prejudice", 1).await;
    assert!(results.is_ok(), "Search should succeed");
    let books = results.unwrap();
    assert!(!books.is_empty(), "Should find books for 'pride and prejudice'");

    assert!(
        books.iter().any(|b| b.has_epub || b.has_pdf),
        "At least one result should expose a known format"
    );

    let epub_file = get_archive_format_file(&books[0].identifier, "epub").await;
    assert!(epub_file.is_ok(), "Resolving EPUB format should not error");
}

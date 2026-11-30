use baca_core::engine::{search_archive, search_archive_with_cache};
use std::time::Instant;

#[tokio::test]
async fn test_online_search_finds_books_and_caches_subsequent_calls() {
    let result = search_archive("sherlock", 1).await;
    assert!(result.is_ok(), "Online book search must succeed: {:?}", result.err());
    let books = result.unwrap();
    assert!(!books.is_empty(), "Should find at least one book for 'sherlock'");
    let first = &books[0];
    assert!(!first.title.is_empty(), "Book title must not be empty");
    assert!(!first.identifier.is_empty(), "Book identifier must not be empty");

    // Subsequent call with normalized whitespace/case must resolve instantaneously from TTL cache.
    let start = Instant::now();
    let cached = search_archive_with_cache("  SHERLOCK ", 1, false)
        .await
        .expect("Cached search must succeed");
    assert_eq!(cached.len(), books.len());
    assert!(
        start.elapsed().as_millis() < 50,
        "Cached search took {:?}, expected < 50ms",
        start.elapsed()
    );
}

#[tokio::test]
async fn test_search_sanitizes_quotes_and_parens() {
    let result = search_archive("(\"alice\")", 1).await;
    assert!(result.is_ok(), "Lucene special chars must not crash search: {:?}", result.err());
}

pub mod archive;
pub mod epub;
pub mod gemini;
pub mod http;
pub mod sanitizer;
pub mod updater;

pub use archive::{
    download_archive_book, download_archive_book_with_client, download_archive_book_with_progress,
    get_archive_epub_file, get_archive_format_file, get_archive_format_file_with_client,
    search_archive, search_archive_with_cache, search_archive_with_client, ArchiveBook,
};
pub use epub::{
    parse_epub, parse_epub_for_reader, parse_epub_metadata, Chapter, EpubBook, EpubMetadata,
    TocItem,
};
pub use gemini::ask_gemini;
pub use sanitizer::sanitize_html;
pub use updater::{check_latest_release, download_update_package, is_newer_version, ReleaseInfo};

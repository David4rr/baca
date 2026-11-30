pub mod download;
pub mod models;
pub mod search;

pub use download::{
    download_archive_book, download_archive_book_with_client, download_archive_book_with_progress,
    get_archive_epub_file, get_archive_format_file, get_archive_format_file_with_client,
};
pub use models::{detect_formats, extract_string, ArchiveBook};
pub use search::{search_archive, search_archive_with_cache, search_archive_with_client};

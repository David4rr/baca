use crate::blocks::ReaderBlock;
use crate::db::models::{Book, Bookmark, DailyReadingStats};
use crate::engine::ArchiveBook;

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum BacaError {
    #[error("{reason}")]
    Message { reason: String },
}

impl From<String> for BacaError {
    fn from(reason: String) -> Self {
        Self::Message { reason }
    }
}

impl From<rusqlite::Error> for BacaError {
    fn from(err: rusqlite::Error) -> Self {
        Self::Message { reason: err.to_string() }
    }
}

#[uniffi::export(callback_interface)]
pub trait DownloadProgressListener: Send + Sync {
    fn on_progress(&self, progress: f32);
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NativeBook {
    pub id: String,
    pub title: String,
    pub author: String,
    pub file_path: String,
    pub format: String,
    pub cover_image: Option<String>,
    pub total_chapters: u32,
    pub current_chapter: u32,
    pub progress_percent: f32,
    pub last_read_at: i64,
    pub created_at: i64,
}

impl From<Book> for NativeBook {
    fn from(b: Book) -> Self {
        Self {
            id: b.id,
            title: b.title,
            author: b.author,
            file_path: b.file_path,
            format: b.format,
            cover_image: b.cover_image,
            total_chapters: b.total_chapters as u32,
            current_chapter: b.current_chapter as u32,
            progress_percent: b.progress_percent,
            last_read_at: b.last_read_at,
            created_at: b.created_at,
        }
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NativeTocItem {
    pub title: String,
    pub chapter_index: u32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NativeChapter {
    pub index: u32,
    pub title: String,
    pub blocks: Vec<ReaderBlock>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NativeEpubBook {
    pub title: String,
    pub author: String,
    pub toc: Vec<NativeTocItem>,
    pub chapters: Vec<NativeChapter>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NativeBookmark {
    pub id: String,
    pub book_id: String,
    pub chapter_index: u32,
    pub chapter_title: String,
    pub text_snippet: String,
    pub created_at: i64,
}

impl From<Bookmark> for NativeBookmark {
    fn from(b: Bookmark) -> Self {
        Self {
            id: b.id,
            book_id: b.book_id,
            chapter_index: b.chapter_index as u32,
            chapter_title: b.chapter_title,
            text_snippet: b.text_snippet,
            created_at: b.created_at,
        }
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NativeSettings {
    pub theme: String,
    pub font_family: String,
    pub font_size: u32,
    pub line_height: f32,
    pub margin_horizontal: u32,
    pub gemini_api_key: Option<String>,
    pub gemini_model: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NativeDailyStat {
    pub date_str: String,
    pub minutes: u32,
    pub day_label: String,
}

impl From<DailyReadingStats> for NativeDailyStat {
    fn from(s: DailyReadingStats) -> Self {
        Self {
            date_str: s.date_str,
            minutes: s.minutes,
            day_label: s.day_label,
        }
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NativeSearchBook {
    pub identifier: String,
    pub title: String,
    pub creator: String,
    pub description: String,
    pub cover_url: String,
    pub epub_url: Option<String>,
    pub pdf_url: Option<String>,
    pub has_epub: bool,
    pub has_pdf: bool,
}

impl From<ArchiveBook> for NativeSearchBook {
    fn from(r: ArchiveBook) -> Self {
        let creator = r.author_display();
        let cover_url = r.thumbnail_url();
        Self {
            identifier: r.identifier,
            title: r.title,
            creator,
            description: r.description.unwrap_or_default(),
            cover_url,
            epub_url: r.direct_epub_url,
            pdf_url: r.direct_pdf_url,
            has_epub: r.has_epub,
            has_pdf: r.has_pdf,
        }
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NativeReleaseInfo {
    pub tag_name: String,
    pub version: String,
    pub name: String,
    pub body: String,
    pub html_url: String,
    pub apk_url: Option<String>,
}

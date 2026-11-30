use std::path::{Path, PathBuf};

use crate::db::models::Book;
use crate::db::Database;
use crate::engine::parse_epub_metadata;
use crate::ffi_models::{BacaError, NativeBook};

pub fn validated_ext(file_name: &str) -> Result<&'static str, BacaError> {
    let ext = Path::new(file_name)
        .extension()
        .and_then(|e| e.to_str())
        .unwrap_or("")
        .to_ascii_lowercase();
    match ext.as_str() {
        "epub" => Ok("epub"),
        "pdf" => Ok("pdf"),
        _ => Err(BacaError::Message {
            reason: "Format harus .epub atau .pdf".to_string(),
        }),
    }
}

pub fn validated_format(format: &str) -> Result<&'static str, BacaError> {
    match format.trim().to_ascii_lowercase().as_str() {
        "epub" => Ok("epub"),
        "pdf" => Ok("pdf"),
        _ => Err(BacaError::Message {
            reason: "Format buku harus EPUB atau PDF".to_string(),
        }),
    }
}

pub fn title_stem(file_name: &str) -> Result<String, BacaError> {
    let stem = Path::new(file_name)
        .file_stem()
        .and_then(|s| s.to_str())
        .map(str::trim)
        .unwrap_or("");
    if stem.is_empty() {
        return Err(BacaError::Message {
            reason: "Nama berkas buku tidak valid".to_string(),
        });
    }
    Ok(stem.to_string())
}

pub fn register_book_at_path(
    db: &Database,
    id: String,
    dest: PathBuf,
    ext: &'static str,
    source_title: String,
    source_author: String,
) -> Result<NativeBook, BacaError> {
    let dest_str = dest.to_string_lossy().to_string();
    let now = chrono::Utc::now().timestamp();
    let book = if ext == "epub" {
        let meta = parse_epub_metadata(&dest_str).map_err(|e| {
            let _ = std::fs::remove_file(&dest);
            BacaError::Message {
                reason: format!("EPUB tidak valid: {e}"),
            }
        })?;
        if meta.total_chapters == 0 {
            let _ = std::fs::remove_file(&dest);
            return Err(BacaError::Message {
                reason: "EPUB tidak memiliki bab yang dapat dibaca".to_string(),
            });
        }
        let resolved_title = if !meta.title.trim().is_empty() {
            meta.title
        } else if !source_title.trim().is_empty() {
            source_title
        } else {
            let _ = std::fs::remove_file(&dest);
            return Err(BacaError::Message {
                reason: "Metadata judul EPUB tidak ditemukan".to_string(),
            });
        };
        Book {
            id,
            title: resolved_title,
            author: if !meta.author.trim().is_empty() {
                meta.author
            } else {
                source_author
            },
            file_path: dest_str,
            format: "epub".to_string(),
            cover_image: meta.cover_image,
            total_chapters: meta.total_chapters,
            current_chapter: 0,
            progress_percent: 0.0,
            last_read_at: 0,
            created_at: now,
        }
    } else {
        if source_title.trim().is_empty() {
            let _ = std::fs::remove_file(&dest);
            return Err(BacaError::Message {
                reason: "Judul dokumen PDF tidak boleh kosong".to_string(),
            });
        }
        Book {
            id,
            title: source_title,
            author: source_author,
            file_path: dest_str,
            format: "pdf".to_string(),
            cover_image: None,
            total_chapters: 1,
            current_chapter: 0,
            progress_percent: 0.0,
            last_read_at: 0,
            created_at: now,
        }
    };

    db.insert_or_update_book(&book)?;
    Ok(NativeBook::from(book))
}

use std::path::Path;
use std::sync::{Arc, Mutex};

use crate::blocks::html_to_blocks;
use crate::db::models::{BackupData, Bookmark, UserSettings};
use crate::db::Database;
use crate::engine::http::shared_http;
use crate::engine::{
    ask_gemini, check_latest_release, download_archive_book_with_client,
    get_archive_format_file_with_client, parse_epub_for_reader, search_archive_with_client,
};
use crate::ffi_import::{register_book_at_path, title_stem, validated_ext, validated_format};
use crate::ffi_models::*;

#[derive(uniffi::Object)]
pub struct BacaCore {
    db: Mutex<Database>,
    books_dir: String,
}

#[uniffi::export]
impl BacaCore {
    #[uniffi::constructor]
    pub fn open(data_dir: String) -> Result<Self, BacaError> {
        let root = Path::new(&data_dir);
        let books_dir = root.join("books");
        std::fs::create_dir_all(&books_dir)
            .map_err(|e| BacaError::Message { reason: format!("Gagal membuat folder buku: {e}") })?;
        let db_path = root.join("library.db");
        let db = Database::open_path(&db_path)?;
        Ok(Self {
            db: Mutex::new(db),
            books_dir: books_dir.to_string_lossy().to_string(),
        })
    }

    pub fn get_all_books(&self) -> Result<Vec<NativeBook>, BacaError> {
        Ok(self.lock_db()?.get_all_books()?.into_iter().map(NativeBook::from).collect())
    }

    pub fn import_file(&self, source_path: String, file_name: String) -> Result<NativeBook, BacaError> {
        let ext = validated_ext(&file_name)?;
        let stem = title_stem(&file_name)?;
        let id = uuid::Uuid::new_v4().to_string();
        let dest = Path::new(&self.books_dir).join(format!("{id}.{ext}"));
        let src = Path::new(&source_path);
        if std::fs::rename(src, &dest).is_err() {
            std::fs::copy(src, &dest)
                .map_err(|e| BacaError::Message { reason: format!("Gagal menyalin berkas: {e}") })?;
            let _ = std::fs::remove_file(src);
        }
        let db = self.lock_db()?;
        register_book_at_path(&db, id, dest, ext, stem, "Dokumen PDF".to_string())
    }

    pub fn import_bytes(&self, file_name: String, bytes: Vec<u8>) -> Result<NativeBook, BacaError> {
        let ext = validated_ext(&file_name)?;
        let stem = title_stem(&file_name)?;
        let id = uuid::Uuid::new_v4().to_string();
        let dest = Path::new(&self.books_dir).join(format!("{id}.{ext}"));
        std::fs::write(&dest, &bytes)
            .map_err(|e| BacaError::Message { reason: format!("Gagal menulis berkas: {e}") })?;
        let db = self.lock_db()?;
        register_book_at_path(&db, id, dest, ext, stem, "Dokumen PDF".to_string())
    }

    pub fn delete_book(&self, book_id: String, file_path: String) -> Result<(), BacaError> {
        self.lock_db()?.delete_book(&book_id)?;
        let target = Path::new(&file_path);
        if let (Ok(canon_dir), Ok(canon_file)) = (
            std::fs::canonicalize(&self.books_dir),
            std::fs::canonicalize(target),
        ) {
            if canon_file.starts_with(&canon_dir) {
                let _ = std::fs::remove_file(&canon_file);
            }
        }
        Ok(())
    }

    pub fn parse_epub_blocks(&self, file_path: String) -> Result<NativeEpubBook, BacaError> {
        let parsed = parse_epub_for_reader(&file_path).map_err(|e| BacaError::Message { reason: e })?;
        Ok(NativeEpubBook {
            title: parsed.title,
            author: parsed.author,
            toc: parsed
                .toc
                .into_iter()
                .map(|t| NativeTocItem {
                    title: t.title,
                    chapter_index: t.chapter_index as u32,
                })
                .collect(),
            chapters: parsed
                .chapters
                .into_iter()
                .map(|ch| NativeChapter {
                    index: ch.index as u32,
                    title: ch.title,
                    blocks: html_to_blocks(&ch.html_content),
                })
                .collect(),
        })
    }

    pub fn touch_last_read(&self, book_id: String) -> Result<(), BacaError> {
        self.lock_db()?.touch_last_read(&book_id)?;
        Ok(())
    }

    pub fn update_progress(&self, book_id: String, chapter: u32, progress: f32) -> Result<(), BacaError> {
        self.lock_db()?
            .update_progress(&book_id, chapter as usize, progress.clamp(0.0, 1.0))?;
        Ok(())
    }

    pub fn record_reading_session(&self, book_id: String, duration_seconds: u32) -> Result<(), BacaError> {
        self.lock_db()?.record_reading_session(&book_id, duration_seconds)?;
        Ok(())
    }

    pub fn get_7_day_stats(&self) -> Result<Vec<NativeDailyStat>, BacaError> {
        Ok(self.lock_db()?.get_7_day_stats()?.into_iter().map(NativeDailyStat::from).collect())
    }

    pub fn get_total_reading_minutes(&self) -> Result<u32, BacaError> {
        Ok(self.lock_db()?.get_total_reading_minutes()?)
    }

    pub fn get_bookmarks(&self, book_id: String) -> Result<Vec<NativeBookmark>, BacaError> {
        Ok(self.lock_db()?.get_bookmarks(&book_id)?.into_iter().map(NativeBookmark::from).collect())
    }

    pub fn toggle_bookmark(
        &self,
        book_id: String,
        chapter_index: u32,
        chapter_title: String,
        snippet: String,
    ) -> Result<bool, BacaError> {
        let db = self.lock_db()?;
        let existing = db
            .get_bookmarks(&book_id)?
            .into_iter()
            .find(|b| b.chapter_index == chapter_index as usize);
        if let Some(bm) = existing {
            db.delete_bookmark(&bm.id)?;
            Ok(false)
        } else {
            let mark = Bookmark {
                id: uuid::Uuid::new_v4().to_string(),
                book_id,
                chapter_index: chapter_index as usize,
                chapter_title,
                text_snippet: snippet,
                note: None,
                color_tag: "amber".to_string(),
                created_at: chrono::Utc::now().timestamp(),
            };
            db.add_bookmark(&mark)?;
            Ok(true)
        }
    }

    pub fn delete_bookmark(&self, bookmark_id: String) -> Result<(), BacaError> {
        self.lock_db()?.delete_bookmark(&bookmark_id)?;
        Ok(())
    }

    pub fn get_settings(&self) -> Result<NativeSettings, BacaError> {
        let s = self.lock_db()?.get_settings()?;
        Ok(NativeSettings {
            theme: s.theme,
            font_family: s.font_family,
            font_size: s.font_size,
            line_height: s.line_height,
            margin_horizontal: s.margin_horizontal,
            gemini_api_key: s.gemini_api_key,
            gemini_model: s.gemini_model,
        })
    }

    pub fn save_settings(&self, settings: NativeSettings) -> Result<(), BacaError> {
        self.lock_db()?.save_settings(&UserSettings {
            theme: settings.theme,
            font_family: settings.font_family,
            font_size: settings.font_size,
            line_height: settings.line_height,
            margin_horizontal: settings.margin_horizontal,
            gemini_api_key: settings.gemini_api_key,
            gemini_model: settings.gemini_model,
        })?;
        Ok(())
    }

    pub fn search_online(
        &self,
        query: String,
        page: u32,
        force_refresh: bool,
    ) -> Result<Vec<NativeSearchBook>, BacaError> {
        let http = shared_http().map_err(BacaError::from)?;
        let results = http
            .runtime
            .block_on(search_archive_with_client(&http.api, &query, page, force_refresh))
            .map_err(BacaError::from)?;
        Ok(results.into_iter().map(NativeSearchBook::from).collect())
    }

    pub fn download_online_book(
        &self,
        identifier: String,
        title: String,
        author: String,
        format: String,
        direct_url: Option<String>,
        listener: Box<dyn DownloadProgressListener>,
    ) -> Result<NativeBook, BacaError> {
        let ext = validated_format(&format)?;
        let http = shared_http().map_err(BacaError::from)?;

        let target = http
            .runtime
            .block_on(async {
                if let Some(u) = direct_url.filter(|s| !s.trim().is_empty()) {
                    Ok(u)
                } else {
                    get_archive_format_file_with_client(&http.api, &identifier, ext)
                        .await?
                        .ok_or_else(|| format!("Format {} tidak tersedia", ext.to_uppercase()))
                }
            })
            .map_err(BacaError::from)?;

        let id = uuid::Uuid::new_v4().to_string();
        let dest = Path::new(&self.books_dir).join(format!("{id}.{ext}"));
        let shared_listener: Arc<dyn DownloadProgressListener> = Arc::from(listener);

        http.runtime
            .block_on(download_archive_book_with_client(
                &http.download,
                &identifier,
                &target,
                &dest,
                move |pct| shared_listener.on_progress(pct),
            ))
            .map_err(|e| {
                let _ = std::fs::remove_file(&dest);
                BacaError::Message { reason: e }
            })?;

        let db = self.lock_db()?;
        register_book_at_path(&db, id, dest, ext, title, author)
    }

    pub fn ask_ai(&self, prompt: String, api_key: String, model: String) -> Result<String, BacaError> {
        let http = shared_http().map_err(BacaError::from)?;
        http.runtime
            .block_on(ask_gemini(&api_key, &model, &prompt))
            .map_err(BacaError::from)
    }

    pub fn export_backup_json(&self) -> Result<String, BacaError> {
        let backup = self.lock_db()?.export_backup()?;
        serde_json::to_string_pretty(&backup)
            .map_err(|e| BacaError::Message { reason: format!("Gagal serialisasi backup: {e}") })
    }

    pub fn import_backup_json(&self, json: String) -> Result<u32, BacaError> {
        let data: BackupData = serde_json::from_str(&json)
            .map_err(|e| BacaError::Message { reason: format!("Format backup JSON tidak valid: {e}") })?;
        let count = data.books.len() as u32;
        self.lock_db()?.restore_backup(data)?;
        Ok(count)
    }

    pub fn check_for_update(&self, current_version: String) -> Result<Option<NativeReleaseInfo>, BacaError> {
        let http = shared_http().map_err(BacaError::from)?;
        let rel = http
            .runtime
            .block_on(check_latest_release(&current_version))
            .map_err(BacaError::from)?;
        Ok(rel.map(|r| NativeReleaseInfo {
            tag_name: r.tag_name,
            version: r.version,
            name: r.name,
            body: r.body,
            html_url: r.html_url,
            apk_url: r.apk_url,
        }))
    }
}

impl BacaCore {
    fn lock_db(&self) -> Result<std::sync::MutexGuard<'_, Database>, BacaError> {
        self.db.lock().map_err(|e| BacaError::Message { reason: e.to_string() })
    }
}

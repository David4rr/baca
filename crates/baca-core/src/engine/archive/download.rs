use crate::engine::http::{
    build_api_client, build_download_client, format_reqwest_error, is_allowed_download_host,
};
use reqwest::header::{ACCEPT_RANGES, CONTENT_RANGE, CONTENT_TYPE, ETAG, IF_RANGE, RANGE};
use reqwest::StatusCode;
use serde::Deserialize;
use std::fs::{File, OpenOptions};
use std::io::Write;
use std::path::Path;
use std::time::Duration;

const MAX_DOWNLOAD_BYTES: usize = 512 * 1024 * 1024;
const MAX_DOWNLOAD_ATTEMPTS: usize = 3;
const MAX_METADATA_ATTEMPTS: usize = 2;

#[derive(Debug, Clone, Deserialize)]
struct ArchiveMetadata {
    files: Option<Vec<ArchiveFile>>,
}

#[derive(Debug, Clone, Deserialize)]
struct ArchiveFile {
    name: Option<String>,
    format: Option<String>,
    #[serde(default)]
    private: Option<serde_json::Value>,
}

impl ArchiveFile {
    fn is_private(&self) -> bool {
        match &self.private {
            Some(serde_json::Value::Bool(b)) => *b,
            Some(serde_json::Value::String(s)) => s.eq_ignore_ascii_case("true"),
            _ => false,
        }
    }
}

pub async fn get_archive_format_file(identifier: &str, format_kind: &str) -> Result<Option<String>, String> {
    let client = build_api_client()?;
    get_archive_format_file_with_client(&client, identifier, format_kind).await
}

pub async fn get_archive_format_file_with_client(
    client: &reqwest::Client,
    identifier: &str,
    format_kind: &str,
) -> Result<Option<String>, String> {
    let is_pdf = format_kind.to_lowercase() == "pdf";

    if identifier.starts_with("http://") || identifier.starts_with("https://") {
        return if is_allowed_download_host(identifier) {
            Ok(Some(identifier.to_string()))
        } else {
            Err("Sumber unduhan tidak diizinkan".to_string())
        };
    }

    if let Some(rest) = identifier.strip_prefix("gutenberg:") {
        let (epub_direct, pdf_direct) = rest.split_once('|').unwrap_or((rest, ""));
        let chosen = if is_pdf { pdf_direct } else { epub_direct };
        if chosen.is_empty() {
            return Ok(None);
        }
        return if is_allowed_download_host(chosen) {
            Ok(Some(chosen.to_string()))
        } else {
            Err("Sumber unduhan tidak diizinkan".to_string())
        };
    }

    if !identifier.chars().all(|c| c.is_ascii_alphanumeric() || matches!(c, '.' | '_' | '-')) {
        return Err("Identifier buku tidak valid".to_string());
    }

    let url = format!("https://archive.org/metadata/{identifier}");
    let mut last_err = String::new();
    for attempt in 1..=MAX_METADATA_ATTEMPTS {
        let resp = match client.get(&url).send().await {
            Ok(r) => r,
            Err(e) => {
                last_err = format!("Failed to fetch metadata: {}", format_reqwest_error(&e));
                if attempt < MAX_METADATA_ATTEMPTS && (e.is_timeout() || e.is_connect()) {
                    tokio::time::sleep(Duration::from_millis(300)).await;
                    continue;
                }
                return Err(last_err);
            }
        };

        if !resp.status().is_success() {
            return Err(format!("Metadata request failed: {}", resp.status()));
        }

        if resp
            .headers()
            .get(CONTENT_TYPE)
            .and_then(|v| v.to_str().ok())
            .is_some_and(|ct| ct.to_ascii_lowercase().contains("text/html"))
        {
            return Err("Archive.org mengembalikan halaman HTML, bukan JSON metadata".to_string());
        }

        match resp.json::<ArchiveMetadata>().await {
            Ok(meta) => {
                let files = meta.files.unwrap_or_default();
                return Ok(pick_best_archive_file(&files, is_pdf));
            }
            Err(e) => {
                last_err = format!("JSON parse error: {}", format_reqwest_error(&e));
                if attempt < MAX_METADATA_ATTEMPTS && (e.is_decode() || e.is_timeout() || e.is_body()) {
                    tokio::time::sleep(Duration::from_millis(300)).await;
                    continue;
                }
                return Err(last_err);
            }
        }
    }
    Err(last_err)
}

fn pick_best_archive_file(files: &[ArchiveFile], is_pdf: bool) -> Option<String> {
    let mut secondary_pdf: Option<String> = None;
    for file in files {
        if file.is_private() {
            continue;
        }
        let Some(name) = file.name.as_deref() else {
            continue;
        };
        let lower = name.to_ascii_lowercase();
        let fmt = file.format.as_deref().unwrap_or("").to_ascii_lowercase();
        if is_pdf {
            if !lower.ends_with(".pdf") || lower.contains("_thumb") {
                continue;
            }
            if fmt == "text pdf" || (!lower.ends_with("_bw.pdf") && !lower.ends_with("_text.pdf")) {
                return Some(name.to_string());
            }
            if secondary_pdf.is_none() {
                secondary_pdf = Some(name.to_string());
            }
        } else {
            if !lower.ends_with(".epub") || lower.contains("_lcp") || fmt.contains("lcp") {
                continue;
            }
            return Some(name.to_string());
        }
    }
    secondary_pdf
}

pub async fn get_archive_epub_file(identifier: &str) -> Result<Option<String>, String> {
    get_archive_format_file(identifier, "epub").await
}

pub async fn download_archive_book_with_progress<F>(
    identifier: &str,
    filename: &str,
    destination: &Path,
    on_progress: F,
) -> Result<(), String>
where
    F: Fn(f32) + Send + 'static,
{
    let client = build_download_client()?;
    download_archive_book_with_client(&client, identifier, filename, destination, on_progress).await
}

fn build_download_url(identifier: &str, filename: &str) -> Result<String, String> {
    if filename.starts_with("http://") || filename.starts_with("https://") {
        if !is_allowed_download_host(filename) {
            return Err("Sumber unduhan tidak diizinkan".to_string());
        }
        return Ok(filename.to_string());
    }
    if !identifier.chars().all(|c| c.is_ascii_alphanumeric() || matches!(c, '.' | '_' | '-')) {
        return Err("Identifier buku tidak valid".to_string());
    }
    let encoded_path = filename
        .trim_start_matches('/')
        .split('/')
        .map(|seg| urlencoding::encode(seg).into_owned())
        .collect::<Vec<_>>()
        .join("/");
    Ok(format!("https://archive.org/download/{identifier}/{encoded_path}"))
}

fn parse_content_range_start(header_val: &str) -> Option<usize> {
    let trimmed = header_val.trim();
    if !trimmed.get(..6).is_some_and(|p| p.eq_ignore_ascii_case("bytes ")) {
        return None;
    }
    let range_spec = trimmed[6..].trim_start().split('/').next()?;
    let start_str = range_spec.split('-').next()?;
    start_str.trim().parse::<usize>().ok()
}

pub async fn download_archive_book_with_client<F>(
    client: &reqwest::Client,
    identifier: &str,
    filename: &str,
    destination: &Path,
    on_progress: F,
) -> Result<(), String>
where
    F: Fn(f32) + Send + 'static,
{
    let initial_url = build_download_url(identifier, filename)?;
    if let Some(parent) = destination.parent() {
        std::fs::create_dir_all(parent)
            .map_err(|e| format!("Gagal menyiapkan folder unduhan: {e}"))?;
    }

    let part_path = destination.with_extension("part");
    let mut resume_url = initial_url;
    let mut downloaded: usize = 0;
    let mut total_size: Option<usize> = None;
    let mut accepts_ranges = false;
    let mut etag: Option<String> = None;
    let mut last_reported: f32 = -1.0;

    for attempt in 1..=MAX_DOWNLOAD_ATTEMPTS {
        let can_resume = attempt > 1 && accepts_ranges && downloaded > 0;
        let mut req = client.get(&resume_url);
        if can_resume {
            req = req.header(RANGE, format!("bytes={downloaded}-"));
            if let Some(tag) = etag.as_deref() {
                req = req.header(IF_RANGE, tag);
            }
        }

        let mut resp = match req.send().await {
            Ok(r) => r,
            Err(e) => {
                if attempt < MAX_DOWNLOAD_ATTEMPTS && (e.is_timeout() || e.is_connect() || e.is_request()) {
                    tokio::time::sleep(Duration::from_millis(400 * attempt as u64)).await;
                    continue;
                }
                let _ = std::fs::remove_file(&part_path);
                return Err(format!("Koneksi jaringan gagal: {}", format_reqwest_error(&e)));
            }
        };

        if resp.status().as_u16() == 503 && resp.url().as_str().contains("gutenberg.org") {
            let _ = std::fs::remove_file(&part_path);
            return Err("Server Project Gutenberg sedang maintenance (503). Silakan pilih buku Archive.org atau coba lagi nanti.".to_string());
        }

        if can_resume && resp.status() == StatusCode::RANGE_NOT_SATISFIABLE {
            if total_size.is_some_and(|t| t > 0 && downloaded >= t) {
                std::fs::rename(&part_path, destination)
                    .map_err(|e| format!("Gagal menyimpan berkas unduhan: {e}"))?;
                on_progress(1.0);
                return Ok(());
            }
            downloaded = 0;
            accepts_ranges = false;
            if attempt < MAX_DOWNLOAD_ATTEMPTS {
                continue;
            }
        }

        if !resp.status().is_success() {
            let _ = std::fs::remove_file(&part_path);
            return Err(format!("Unduhan gagal dengan status: {}", resp.status()));
        }

        if resp
            .headers()
            .get(CONTENT_TYPE)
            .and_then(|v| v.to_str().ok())
            .is_some_and(|ct| ct.to_ascii_lowercase().contains("text/html"))
        {
            let _ = std::fs::remove_file(&part_path);
            return Err("Server mengembalikan halaman HTML, bukan berkas buku".to_string());
        }

        resume_url = resp.url().to_string();
        let mut file = if can_resume && resp.status() == StatusCode::PARTIAL_CONTENT {
            let valid_offset = resp
                .headers()
                .get(CONTENT_RANGE)
                .and_then(|v| v.to_str().ok())
                .and_then(parse_content_range_start)
                == Some(downloaded);
            if !valid_offset {
                let _ = std::fs::remove_file(&part_path);
                return Err("Server mengembalikan rentang byte lanjutan tidak sesuai".to_string());
            }
            OpenOptions::new()
                .append(true)
                .open(&part_path)
                .map_err(|e| format!("Gagal membuka berkas lanjutan: {e}"))?
        } else {
            downloaded = 0;
            last_reported = -1.0;
            accepts_ranges = resp
                .headers()
                .get(ACCEPT_RANGES)
                .and_then(|v| v.to_str().ok())
                .is_some_and(|v| v.eq_ignore_ascii_case("bytes"));
            etag = resp
                .headers()
                .get(ETAG)
                .and_then(|v| v.to_str().ok())
                .map(str::to_string);
            let len = resp.content_length().unwrap_or(0) as usize;
            if len > MAX_DOWNLOAD_BYTES {
                return Err("Berkas unduhan terlalu besar".to_string());
            }
            total_size = resp.content_length().map(|n| n as usize);
            File::create(&part_path)
                .map_err(|e| format!("Gagal membuat berkas penyimpanan: {e}"))?
        };

        let mut stream_err: Option<reqwest::Error> = None;
        loop {
            match resp.chunk().await {
                Ok(Some(chunk)) => {
                    downloaded += chunk.len();
                    if downloaded > MAX_DOWNLOAD_BYTES {
                        drop(file);
                        let _ = std::fs::remove_file(&part_path);
                        return Err("Berkas unduhan melebihi batas ukuran".to_string());
                    }
                    file.write_all(&chunk)
                        .map_err(|e| format!("Gagal menulis data ke disk: {e}"))?;
                    let pct = match total_size {
                        Some(total) if total > 0 => (downloaded as f32 / total as f32).clamp(0.0, 1.0),
                        _ => ((downloaded as f32 / (downloaded as f32 + 500_000.0)) * 0.9).min(0.95),
                    };
                    if pct - last_reported >= 0.015 {
                        last_reported = pct;
                        on_progress(pct);
                    }
                }
                Ok(None) => break,
                Err(e) => {
                    stream_err = Some(e);
                    break;
                }
            }
        }

        file.flush()
            .map_err(|e| format!("Gagal memfinalisasi unduhan: {e}"))?;
        drop(file);

        if let Some(e) = stream_err {
            let truncated = total_size.is_some_and(|t| t > 0 && downloaded < t);
            let retryable = e.is_decode() || e.is_body() || e.is_timeout() || truncated;
            if attempt < MAX_DOWNLOAD_ATTEMPTS && retryable {
                tokio::time::sleep(Duration::from_millis(400 * attempt as u64)).await;
                continue;
            }
            let _ = std::fs::remove_file(&part_path);
            return Err(format!("Gagal membaca paket data: {}", format_reqwest_error(&e)));
        }

        if let Some(expected) = total_size {
            if expected > 0 && downloaded < expected {
                if attempt < MAX_DOWNLOAD_ATTEMPTS && accepts_ranges {
                    tokio::time::sleep(Duration::from_millis(400 * attempt as u64)).await;
                    continue;
                }
                let _ = std::fs::remove_file(&part_path);
                return Err(format!("Berkas unduhan terpotong ({downloaded} dari {expected} byte)"));
            }
        }

        std::fs::rename(&part_path, destination)
            .map_err(|e| format!("Gagal menyimpan berkas unduhan: {e}"))?;
        on_progress(1.0);
        return Ok(());
    }

    let _ = std::fs::remove_file(&part_path);
    Err("Unduhan gagal setelah beberapa percobaan ulang".to_string())
}

pub async fn download_archive_book(
    identifier: &str,
    filename: &str,
    destination: &Path,
) -> Result<(), String> {
    download_archive_book_with_progress(identifier, filename, destination, |_| {}).await
}

#[cfg(test)]
mod tests {
    use super::{build_download_url, parse_content_range_start, pick_best_archive_file, ArchiveFile};

    #[test]
    fn skips_private_and_lcp_files_when_resolving_format() {
        let files = vec![
            ArchiveFile {
                name: Some("book_encrypted_lcp.epub".into()),
                format: Some("LCP Encrypted EPUB".into()),
                private: None,
            },
            ArchiveFile {
                name: Some("book_private.epub".into()),
                format: Some("EPUB".into()),
                private: Some(serde_json::Value::Bool(true)),
            },
            ArchiveFile {
                name: Some("book_public.epub".into()),
                format: Some("EPUB".into()),
                private: None,
            },
            ArchiveFile {
                name: Some("scan_bw.pdf".into()),
                format: Some("Grayscale PDF".into()),
                private: None,
            },
            ArchiveFile {
                name: Some("clean_text.pdf".into()),
                format: Some("Text PDF".into()),
                private: None,
            },
        ];
        assert_eq!(pick_best_archive_file(&files, false).as_deref(), Some("book_public.epub"));
        assert_eq!(pick_best_archive_file(&files, true).as_deref(), Some("clean_text.pdf"));
    }

    #[test]
    fn parses_content_range_and_encodes_download_urls() {
        assert_eq!(parse_content_range_start("bytes 1024-2047/4096"), Some(1024));
        assert_eq!(parse_content_range_start("Bytes 0-99/100"), Some(0));
        assert_eq!(parse_content_range_start("bytes */100"), None);

        let encoded = build_download_url("dmg-test", "/sub dir/Master's Guide.pdf").unwrap();
        assert_eq!(
            encoded,
            "https://archive.org/download/dmg-test/sub%20dir/Master%27s%20Guide.pdf"
        );
        assert!(build_download_url("id", "https://evil.example.com/a.epub").is_err());
    }
}

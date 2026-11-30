use crate::engine::http::{build_api_client, build_download_client, is_allowed_download_host};
use serde::Deserialize;
use std::io::Write;
use std::path::Path;

const MAX_DOWNLOAD_BYTES: usize = 512 * 1024 * 1024;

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
    let resp = client
        .get(&url)
        .send()
        .await
        .map_err(|e| format!("Failed to fetch metadata: {e}"))?;

    if !resp.status().is_success() {
        return Err(format!("Metadata request failed: {}", resp.status()));
    }

    let meta: ArchiveMetadata = resp
        .json()
        .await
        .map_err(|e| format!("JSON parse error: {e}"))?;

    let files = meta.files.unwrap_or_default();
    Ok(pick_best_archive_file(&files, is_pdf))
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
    let file_url = if filename.starts_with("http://") || filename.starts_with("https://") {
        if !is_allowed_download_host(filename) {
            return Err("Sumber unduhan tidak diizinkan".to_string());
        }
        filename.to_string()
    } else {
        if !identifier.chars().all(|c| c.is_ascii_alphanumeric() || matches!(c, '.' | '_' | '-')) {
            return Err("Identifier buku tidak valid".to_string());
        }
        let encoded_path = filename
            .trim_start_matches('/')
            .split('/')
            .map(|seg| urlencoding::encode(seg).into_owned())
            .collect::<Vec<_>>()
            .join("/");
        format!("https://archive.org/download/{identifier}/{encoded_path}")
    };

    let mut resp = client
        .get(&file_url)
        .send()
        .await
        .map_err(|e| format!("Koneksi jaringan gagal: {e}"))?;

    if !resp.status().is_success() {
        if resp.status().as_u16() == 503 && file_url.contains("gutenberg.org") {
            return Err("Server Project Gutenberg sedang maintenance (503). Silakan pilih buku Archive.org atau coba lagi nanti.".to_string());
        }
        return Err(format!("Unduhan gagal dengan status: {}", resp.status()));
    }

    if let Some(parent) = destination.parent() {
        std::fs::create_dir_all(parent)
            .map_err(|e| format!("Gagal menyiapkan folder unduhan: {e}"))?;
    }

    let total_size = resp.content_length().unwrap_or(0);
    if total_size as usize > MAX_DOWNLOAD_BYTES {
        return Err("Berkas unduhan terlalu besar".to_string());
    }

    let part_path = destination.with_extension("part");
    let mut file = std::fs::File::create(&part_path)
        .map_err(|e| format!("Gagal membuat berkas penyimpanan: {e}"))?;

    let mut downloaded: usize = 0;
    let mut last_reported: f32 = -1.0;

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
                let pct = if total_size > 0 {
                    (downloaded as f32 / total_size as f32).clamp(0.0, 1.0)
                } else {
                    ((downloaded as f32 / (downloaded as f32 + 500_000.0)) * 0.9).min(0.95)
                };
                if pct - last_reported >= 0.015 {
                    last_reported = pct;
                    on_progress(pct);
                }
            }
            Ok(None) => break,
            Err(e) => {
                drop(file);
                let _ = std::fs::remove_file(&part_path);
                return Err(format!("Gagal membaca paket data: {e}"));
            }
        }
    }

    file.flush()
        .map_err(|e| format!("Gagal memfinalisasi unduhan: {e}"))?;
    drop(file);
    std::fs::rename(&part_path, destination)
        .map_err(|e| format!("Gagal menyimpan berkas unduhan: {e}"))?;
    on_progress(1.0);

    Ok(())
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
    use super::{pick_best_archive_file, ArchiveFile};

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
}

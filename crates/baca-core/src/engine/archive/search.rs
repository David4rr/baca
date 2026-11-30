use super::models::{detect_formats, extract_string, ArchiveBook};
use crate::engine::http::{build_api_client, format_reqwest_error};
use serde::Deserialize;
use std::collections::{HashMap, HashSet};
use std::sync::{Mutex, OnceLock};
use std::time::{Duration, Instant};

const CACHE_TTL: Duration = Duration::from_secs(300);
const HEALTH_TTL: Duration = Duration::from_secs(120);
const CACHE_CAPACITY: usize = 32;

#[derive(Clone)]
struct CachedSearch {
    books: Vec<ArchiveBook>,
    stored_at: Instant,
}

#[derive(Clone, Copy)]
struct HealthStatus {
    ok: bool,
    checked_at: Instant,
}

fn search_cache() -> &'static Mutex<HashMap<(String, u32), CachedSearch>> {
    static CACHE: OnceLock<Mutex<HashMap<(String, u32), CachedSearch>>> = OnceLock::new();
    CACHE.get_or_init(|| Mutex::new(HashMap::new()))
}

fn gutenberg_health_cache() -> &'static Mutex<Option<HealthStatus>> {
    static HEALTH: OnceLock<Mutex<Option<HealthStatus>>> = OnceLock::new();
    HEALTH.get_or_init(|| Mutex::new(None))
}

#[derive(Debug, Clone, Deserialize)]
struct GutendexResponse {
    results: Vec<GutendexBook>,
}

#[derive(Debug, Clone, Deserialize)]
struct GutendexBook {
    title: String,
    authors: Vec<GutendexAuthor>,
    formats: HashMap<String, String>,
    download_count: Option<u64>,
    summaries: Option<Vec<String>>,
    subjects: Option<Vec<String>>,
}

#[derive(Debug, Clone, Deserialize)]
struct GutendexAuthor {
    name: String,
}

#[derive(Debug, Clone, Deserialize)]
struct ArchiveSearchResponse {
    response: ArchiveSearchInner,
}

#[derive(Debug, Clone, Deserialize)]
struct ArchiveSearchInner {
    docs: Vec<ArchiveBookRaw>,
}

#[derive(Debug, Clone, Deserialize)]
struct ArchiveBookRaw {
    identifier: String,
    title: Option<serde_json::Value>,
    creator: Option<serde_json::Value>,
    downloads: Option<u64>,
    description: Option<serde_json::Value>,
    format: Option<serde_json::Value>,
}

pub async fn search_archive(query: &str, page: u32) -> Result<Vec<ArchiveBook>, String> {
    search_archive_with_cache(query, page, false).await
}

pub async fn search_archive_with_cache(
    query: &str,
    page: u32,
    force_refresh: bool,
) -> Result<Vec<ArchiveBook>, String> {
    let client = build_api_client()?;
    search_archive_with_client(&client, query, page, force_refresh).await
}

pub async fn search_archive_with_client(
    client: &reqwest::Client,
    query: &str,
    page: u32,
    force_refresh: bool,
) -> Result<Vec<ArchiveBook>, String> {
    let clean_query = query.trim();
    let page = page.max(1);
    let cache_key = (clean_query.to_lowercase(), page);

    if !force_refresh {
        if let Ok(mut guard) = search_cache().lock() {
            if let Some(entry) = guard.get(&cache_key) {
                if entry.stored_at.elapsed() < CACHE_TTL {
                    return Ok(entry.books.clone());
                }
            }
            guard.retain(|_, v| v.stored_at.elapsed() < CACHE_TTL);
        }
    }

    let (guten_ok, archive_res) = tokio::join!(
        is_gutenberg_healthy(client, force_refresh),
        fetch_archive_org_with_retry(client, clean_query, page, 20),
    );

    let mut books = Vec::new();
    let mut any_success = false;
    let mut errors = Vec::new();
    match archive_res {
        Ok(list) => {
            any_success = true;
            books.extend(list);
        }
        Err(e) => errors.push(format!("Archive: {e}")),
    }
    if guten_ok {
        let guten_query = if clean_query.is_empty() { "classics" } else { clean_query };
        match fetch_gutendex(client, guten_query, page).await {
            Ok(list) => {
                any_success = true;
                books.extend(list);
            }
            Err(e) => errors.push(format!("Gutendex: {e}")),
        }
    }

    if !any_success {
        return Err(format!(
            "Gagal terhubung ke layanan buku online ({})",
            errors.join("; ")
        ));
    }

    let deduped = deduplicate_books(books);
    if let Ok(mut guard) = search_cache().lock() {
        if guard.len() >= CACHE_CAPACITY {
            if let Some(oldest_key) = guard
                .iter()
                .min_by_key(|(_, v)| v.stored_at)
                .map(|(k, _)| k.clone())
            {
                guard.remove(&oldest_key);
            }
        }
        guard.insert(
            cache_key,
            CachedSearch {
                books: deduped.clone(),
                stored_at: Instant::now(),
            },
        );
    }

    Ok(deduped)
}

async fn is_gutenberg_healthy(client: &reqwest::Client, force_refresh: bool) -> bool {
    if !force_refresh {
        if let Ok(guard) = gutenberg_health_cache().lock() {
            if let Some(status) = *guard {
                if status.checked_at.elapsed() < HEALTH_TTL {
                    return status.ok;
                }
            }
        }
    }
    let ok = match client
        .head("https://www.gutenberg.org/robots.txt")
        .timeout(Duration::from_secs(3))
        .send()
        .await
    {
        Ok(resp) => resp.status().is_success(),
        Err(_) => false,
    };
    if let Ok(mut guard) = gutenberg_health_cache().lock() {
        *guard = Some(HealthStatus { ok, checked_at: Instant::now() });
    }
    ok
}

async fn fetch_gutendex(
    client: &reqwest::Client,
    query: &str,
    page: u32,
) -> Result<Vec<ArchiveBook>, String> {
    let url = format!(
        "https://gutendex.com/books/?search={}&page={}",
        urlencoding::encode(query),
        page
    );
    let resp = client
        .get(&url)
        .timeout(Duration::from_secs(5))
        .send()
        .await
        .map_err(|e| format_reqwest_error(&e))?;
    if !resp.status().is_success() {
        return Err(format!("Gutendex HTTP {}", resp.status()));
    }
    let parsed: GutendexResponse = resp.json().await.map_err(|e| format_reqwest_error(&e))?;
    let mut out = Vec::with_capacity(parsed.results.len());
    for b in parsed.results {
        let epub_url = b.formats.get("application/epub+zip").cloned();
        let pdf_url = b.formats.get("application/pdf").cloned();
        let has_epub = epub_url.is_some();
        let has_pdf = pdf_url.is_some();
        if !has_epub && !has_pdf {
            continue;
        }
        let cover_url = b.formats.get("image/jpeg").cloned();
        let author = b.authors.first().map(|a| a.name.clone());
        let desc = b.summaries.and_then(|s| s.into_iter().next()).or_else(|| {
            b.subjects
                .as_ref()
                .map(|s| s.iter().take(3).cloned().collect::<Vec<_>>().join(" • "))
        });
        let id = format!(
            "gutenberg:{}|{}",
            epub_url.as_deref().unwrap_or(""),
            pdf_url.as_deref().unwrap_or("")
        );
        out.push(ArchiveBook {
            identifier: id,
            title: b.title,
            creator: author,
            downloads: b.download_count,
            description: desc,
            cover_url,
            direct_epub_url: epub_url,
            direct_pdf_url: pdf_url,
            has_epub,
            has_pdf,
        });
    }
    Ok(out)
}

async fn fetch_archive_org_with_retry(
    client: &reqwest::Client,
    clean_query: &str,
    page: u32,
    rows: u32,
) -> Result<Vec<ArchiveBook>, String> {
    match fetch_archive_org(client, clean_query, page, rows).await {
        Ok(list) => Ok(list),
        Err(first_err) => {
            tokio::time::sleep(Duration::from_millis(250)).await;
            fetch_archive_org(client, clean_query, page, rows)
                .await
                .map_err(|e| format!("{first_err}; retry: {e}"))
        }
    }
}

async fn fetch_archive_org(
    client: &reqwest::Client,
    clean_query: &str,
    page: u32,
    rows: u32,
) -> Result<Vec<ArchiveBook>, String> {
    let safe_query = clean_query.replace(['"', '(', ')'], " ");
    let base_filter = "mediatype:(texts) AND -access-restricted-item:true AND (format:(EPUB) OR format:(PDF) OR format:(\"Text PDF\"))";
    let archive_query = if safe_query.trim().is_empty() {
        base_filter.to_string()
    } else {
        format!("({}) AND {}", safe_query.trim(), base_filter)
    };
    let url = format!(
        "https://archive.org/advancedsearch.php?q={}&fl[]=identifier,title,creator,downloads,description,format&sort[]=downloads+desc&rows={}&page={}&output=json",
        urlencoding::encode(&archive_query),
        rows,
        page
    );
    let resp = client
        .get(&url)
        .send()
        .await
        .map_err(|e| format_reqwest_error(&e))?;
    if !resp.status().is_success() {
        return Err(format!("Archive HTTP {}", resp.status()));
    }
    let parsed: ArchiveSearchResponse = resp
        .json()
        .await
        .map_err(|e| format_reqwest_error(&e))?;
    let mut out = Vec::with_capacity(parsed.response.docs.len());
    for raw in parsed.response.docs {
        let title = extract_string(raw.title).unwrap_or_else(|| raw.identifier.clone());
        let creator = extract_string(raw.creator);
        let description = extract_string(raw.description);
        let (has_epub, has_pdf) = detect_formats(raw.format.as_ref());
        if !has_epub && !has_pdf {
            continue;
        }
        let id = raw.identifier;
        out.push(ArchiveBook {
            cover_url: Some(format!("https://archive.org/services/img/{id}")),
            direct_epub_url: None,
            direct_pdf_url: None,
            identifier: id,
            title,
            creator,
            downloads: raw.downloads,
            description,
            has_epub,
            has_pdf,
        });
    }
    Ok(out)
}

fn deduplicate_books(books: Vec<ArchiveBook>) -> Vec<ArchiveBook> {
    let mut seen_ids = HashSet::with_capacity(books.len());
    let mut out = Vec::with_capacity(books.len());
    for book in books {
        if seen_ids.insert(book.identifier.clone()) {
            out.push(book);
        }
    }
    out
}

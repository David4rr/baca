use std::collections::HashMap;
use std::fs::File;
use std::io::Read;
use std::path::Path;
use zip::ZipArchive;

use super::images::{normalize_zip_path, read_zip_entry_as_base64};

const MAX_HTML_BYTES: u64 = 8 * 1024 * 1024;

pub struct ManifestItem {
    pub href: String,
    pub media_type: String,
    pub properties: String,
}

pub fn parent_dir(path: &str) -> String {
    Path::new(path)
        .parent()
        .and_then(|p| p.to_str())
        .unwrap_or("")
        .to_string()
}

pub fn get_opf_path(archive: &mut ZipArchive<File>) -> Result<String, String> {
    let container_xml = read_zip_entry_to_string(archive, "META-INF/container.xml")?;
    for tag in iter_xml_tags(&container_xml) {
        if tag.to_ascii_lowercase().starts_with("<rootfile") {
            if let Some(path) = extract_attr(tag, "full-path") {
                return Ok(path);
            }
        }
    }
    Err("Could not locate rootfile OPF path in container.xml".to_string())
}

pub fn parse_opf_metadata(opf: &str) -> (String, String, Option<String>) {
    let title = extract_tag_text(opf, &["dc:title", "title"]).unwrap_or_default();
    let author = extract_tag_text(opf, &["dc:creator", "creator"]).unwrap_or_default();
    let mut cover_id = None;

    for tag in iter_xml_tags(opf) {
        if tag.to_ascii_lowercase().starts_with("<meta")
            && extract_attr(tag, "name").as_deref() == Some("cover")
        {
            if let Some(content) = extract_attr(tag, "content") {
                cover_id = Some(content);
                break;
            }
        }
    }
    (title, author, cover_id)
}

pub fn parse_opf_manifest(opf: &str) -> HashMap<String, ManifestItem> {
    let mut manifest = HashMap::new();
    for tag in iter_xml_tags(opf) {
        let lower = tag.to_ascii_lowercase();
        if lower.starts_with("<item ") || lower.starts_with("<item\t") || lower.starts_with("<item\n") {
            if let (Some(id), Some(href), Some(media_type)) = (
                extract_attr(tag, "id"),
                extract_attr(tag, "href"),
                extract_attr(tag, "media-type"),
            ) {
                let properties = extract_attr(tag, "properties").unwrap_or_default();
                manifest.insert(id, ManifestItem { href, media_type, properties });
            }
        }
    }
    manifest
}

pub fn parse_opf_spine(opf: &str) -> Vec<String> {
    let mut spine = Vec::new();
    for tag in iter_xml_tags(opf) {
        let lower = tag.to_ascii_lowercase();
        if lower.starts_with("<itemref ") || lower.starts_with("<itemref\t") || lower.starts_with("<itemref\n") {
            if let Some(idref) = extract_attr(tag, "idref") {
                spine.push(idref);
            }
        }
    }
    spine
}

pub fn extract_cover_image(
    archive: &mut ZipArchive<File>,
    opf_dir: &str,
    manifest: &HashMap<String, ManifestItem>,
    cover_id: Option<&str>,
) -> Option<String> {
    if let Some(cid) = cover_id {
        if let Some(item) = manifest.get(cid) {
            let full_href = normalize_zip_path(opf_dir, &item.href);
            return read_zip_entry_as_base64(archive, &full_href, &item.media_type);
        }
    }
    for item in manifest.values() {
        if item.properties.split_whitespace().any(|p| p == "cover-image")
            && item.media_type.starts_with("image/")
        {
            let full_href = normalize_zip_path(opf_dir, &item.href);
            if let Some(img) = read_zip_entry_as_base64(archive, &full_href, &item.media_type) {
                return Some(img);
            }
        }
    }
    for (id, item) in manifest {
        if (id.to_lowercase().contains("cover") || item.href.to_lowercase().contains("cover"))
            && item.media_type.starts_with("image/")
        {
            let full_href = normalize_zip_path(opf_dir, &item.href);
            if let Some(img) = read_zip_entry_as_base64(archive, &full_href, &item.media_type) {
                return Some(img);
            }
        }
    }
    None
}

pub fn read_zip_entry_to_string(archive: &mut ZipArchive<File>, entry_name: &str) -> Result<String, String> {
    let entry = archive
        .by_name(entry_name)
        .map_err(|e| format!("Zip entry '{entry_name}' tidak ditemukan: {e}"))?;
    if entry.size() > MAX_HTML_BYTES {
        return Err(format!("Zip entry '{entry_name}' terlalu besar ({} byte)", entry.size()));
    }
    let mut buffer = Vec::new();
    entry
        .take(MAX_HTML_BYTES + 1)
        .read_to_end(&mut buffer)
        .map_err(|e| format!("Gagal membaca '{entry_name}': {e}"))?;
    if buffer.len() as u64 > MAX_HTML_BYTES {
        return Err(format!("Zip entry '{entry_name}' melebihi batas ukuran"));
    }
    Ok(String::from_utf8_lossy(&buffer).to_string())
}

pub fn extract_title_or_heading(html: &str, default_index: usize) -> String {
    extract_tag_text(html, &["h1", "h2", "h3", "title"])
        .unwrap_or_else(|| format!("Chapter {default_index}"))
}

fn iter_xml_tags(xml: &str) -> Vec<&str> {
    let mut tags = Vec::new();
    let mut pos = 0;
    while let Some(rel_start) = xml[pos..].find('<') {
        let start = pos + rel_start;
        if let Some(rel_end) = xml[start..].find('>') {
            let end = start + rel_end + 1;
            tags.push(&xml[start..end]);
            pos = end;
        } else {
            break;
        }
    }
    tags
}

fn extract_attr(tag: &str, attr_name: &str) -> Option<String> {
    let lower = tag.to_ascii_lowercase();
    let needle = attr_name.to_ascii_lowercase();
    let bytes = lower.as_bytes();
    let mut pos = 0;

    while let Some(rel) = lower[pos..].find(&needle) {
        let idx = pos + rel;
        let boundary_ok = idx > 0 && bytes[idx - 1].is_ascii_whitespace();
        let after_name = idx + needle.len();
        if boundary_ok && after_name < bytes.len() {
            let trimmed = tag[after_name..].trim_start();
            if let Some(after_eq) = trimmed.strip_prefix('=') {
                let val_part = after_eq.trim_start();
                if let Some(quote) = val_part.chars().next().filter(|&c| c == '"' || c == '\'') {
                    let inner = &val_part[quote.len_utf8()..];
                    if let Some(end) = inner.find(quote) {
                        return Some(inner[..end].to_string());
                    }
                }
            }
        }
        pos = idx + needle.len();
    }
    None
}

fn extract_tag_text(xml: &str, tag_names: &[&str]) -> Option<String> {
    let lower = xml.to_ascii_lowercase();
    for name in tag_names {
        let open_prefix = format!("<{}", name.to_ascii_lowercase());
        let close_tag = format!("</{}>", name.to_ascii_lowercase());
        let mut pos = 0;
        while let Some(rel_start) = lower[pos..].find(&open_prefix) {
            let start = pos + rel_start;
            let after_name = start + open_prefix.len();
            let next_byte = lower.as_bytes().get(after_name).copied().unwrap_or(b' ');
            if !matches!(next_byte, b'>' | b' ' | b'\t' | b'\r' | b'\n') {
                pos = after_name;
                continue;
            }
            if let Some(rel_gt) = lower[start..].find('>') {
                let inner_start = start + rel_gt + 1;
                if let Some(rel_close) = lower[inner_start..].find(&close_tag) {
                    let raw = &xml[inner_start..inner_start + rel_close];
                    let cleaned = strip_tags_simple(raw);
                    if !cleaned.is_empty() {
                        return Some(cleaned);
                    }
                }
            }
            break;
        }
    }
    None
}

fn strip_tags_simple(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len());
    let mut in_tag = false;
    for ch in raw.chars() {
        match ch {
            '<' => in_tag = true,
            '>' => in_tag = false,
            _ if !in_tag => out.push(ch),
            _ => {}
        }
    }
    out.split_whitespace().collect::<Vec<_>>().join(" ")
}

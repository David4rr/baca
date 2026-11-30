use std::fs::File;
use std::path::Path;
use zip::ZipArchive;

use super::images::{embed_images_into_html, normalize_zip_path};
use super::models::{Chapter, EpubBook, EpubMetadata, TocItem};
use super::opf::{
    extract_cover_image, extract_title_or_heading, get_opf_path, parent_dir, parse_opf_manifest,
    parse_opf_metadata, parse_opf_spine, read_zip_entry_to_string,
};
use crate::engine::sanitizer::sanitize_html;

pub fn parse_epub<P: AsRef<Path>>(path: P) -> Result<EpubBook, String> {
    parse_epub_internal(path.as_ref(), true)
}

/// Fast reader parser: extracts cover-less sanitized chapter HTML without
/// decoding & base64-inlining chapter images (since native blocks strip HTML tags).
pub fn parse_epub_for_reader<P: AsRef<Path>>(path: P) -> Result<EpubBook, String> {
    parse_epub_internal(path.as_ref(), false)
}

/// Fast import metadata parser: reads OPF metadata, cover image, and chapter count
/// without running HTML sanitization across every chapter body.
pub fn parse_epub_metadata<P: AsRef<Path>>(path: P) -> Result<EpubMetadata, String> {
    let file = File::open(path).map_err(|e| format!("Failed to open file: {e}"))?;
    let mut archive = ZipArchive::new(file).map_err(|e| format!("Invalid ZIP/EPUB: {e}"))?;

    let opf_path = get_opf_path(&mut archive)?;
    let opf_dir = parent_dir(&opf_path);
    let opf_content = read_zip_entry_to_string(&mut archive, &opf_path)?;
    let (title, author, cover_id) = parse_opf_metadata(&opf_content);
    let manifest = parse_opf_manifest(&opf_content);
    let spine = parse_opf_spine(&opf_content);
    let cover_image = extract_cover_image(&mut archive, &opf_dir, &manifest, cover_id.as_deref());

    let mut total_chapters = 0usize;
    for item_id in &spine {
        if let Some(item) = manifest.get(item_id) {
            let full_href = normalize_zip_path(&opf_dir, &item.href);
            if archive.by_name(&full_href).is_ok() {
                total_chapters += 1;
            }
        }
    }

    Ok(EpubMetadata {
        title,
        author,
        cover_image,
        total_chapters,
    })
}

fn parse_epub_internal(path: &Path, include_assets: bool) -> Result<EpubBook, String> {
    let file = File::open(path).map_err(|e| format!("Failed to open file: {e}"))?;
    let mut archive = ZipArchive::new(file).map_err(|e| format!("Invalid ZIP/EPUB: {e}"))?;

    let opf_path = get_opf_path(&mut archive)?;
    let opf_dir = parent_dir(&opf_path);
    let opf_content = read_zip_entry_to_string(&mut archive, &opf_path)?;
    let (title, author, cover_id) = parse_opf_metadata(&opf_content);
    let manifest = parse_opf_manifest(&opf_content);
    let spine = parse_opf_spine(&opf_content);

    let cover_image = if include_assets {
        extract_cover_image(&mut archive, &opf_dir, &manifest, cover_id.as_deref())
    } else {
        None
    };

    let mut chapters = Vec::new();
    let mut toc = Vec::new();

    for (idx, item_id) in spine.iter().enumerate() {
        if let Some(item) = manifest.get(item_id) {
            let full_href = normalize_zip_path(&opf_dir, &item.href);
            let chapter_dir = parent_dir(&full_href);

            if let Ok(raw_html) = read_zip_entry_to_string(&mut archive, &full_href) {
                let html_ready = if include_assets {
                    embed_images_into_html(&raw_html, &chapter_dir, &mut archive)
                } else {
                    raw_html.clone()
                };
                let sanitized = sanitize_html(&html_ready);
                let chapter_title = extract_title_or_heading(&raw_html, idx + 1);

                toc.push(TocItem {
                    title: chapter_title.clone(),
                    chapter_index: chapters.len(),
                });

                chapters.push(Chapter {
                    index: chapters.len(),
                    title: chapter_title,
                    html_content: sanitized,
                });
            }
        }
    }

    if chapters.is_empty() {
        return Err("EPUB tidak memiliki bab yang dapat dibaca".to_string());
    }

    Ok(EpubBook {
        title,
        author,
        cover_image,
        toc,
        chapters,
    })
}

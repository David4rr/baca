#[derive(Debug, Clone, PartialEq)]
pub struct TocItem {
    pub title: String,
    pub chapter_index: usize,
}

#[derive(Debug, Clone, PartialEq)]
pub struct Chapter {
    pub index: usize,
    pub title: String,
    pub html_content: String,
}

#[derive(Debug, Clone, PartialEq)]
pub struct EpubBook {
    pub title: String,
    pub author: String,
    pub cover_image: Option<String>,
    pub toc: Vec<TocItem>,
    pub chapters: Vec<Chapter>,
}

#[derive(Debug, Clone, PartialEq)]
pub struct EpubMetadata {
    pub title: String,
    pub author: String,
    pub cover_image: Option<String>,
    pub total_chapters: usize,
}

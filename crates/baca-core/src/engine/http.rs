use std::error::Error;
use std::sync::OnceLock;
use std::time::Duration;

const USER_AGENT: &str = "Mozilla/5.0 (Linux; Android 15; Baca/3.6.0) AppleWebKit/537.36";

pub struct SharedHttp {
    pub runtime: tokio::runtime::Runtime,
    pub api: reqwest::Client,
    pub download: reqwest::Client,
}

pub fn format_reqwest_error(err: &reqwest::Error) -> String {
    let mut msg = err.to_string();
    let mut current = err.source();
    let mut depth = 0usize;
    while let Some(src) = current {
        if depth >= 3 {
            break;
        }
        let detail = src.to_string();
        if !detail.is_empty() && !msg.contains(&detail) {
            msg.push_str(": ");
            msg.push_str(&detail);
        }
        current = src.source();
        depth += 1;
    }
    msg
}

pub fn shared_http() -> Result<&'static SharedHttp, String> {
    static HTTP: OnceLock<Result<SharedHttp, String>> = OnceLock::new();
    let res = HTTP.get_or_init(|| {
        let runtime = tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .enable_all()
            .build()
            .map_err(|e| format!("Gagal menginisialisasi runtime jaringan: {e}"))?;
        let _guard = runtime.enter();
        let api = build_api_client()?;
        let download = build_download_client()?;
        Ok(SharedHttp { runtime, api, download })
    });
    res.as_ref().map_err(Clone::clone)
}

pub fn build_api_client() -> Result<reqwest::Client, String> {
    reqwest::Client::builder()
        .user_agent(USER_AGENT)
        .connect_timeout(Duration::from_secs(12))
        .read_timeout(Duration::from_secs(20))
        .timeout(Duration::from_secs(35))
        .pool_max_idle_per_host(4)
        .redirect(reqwest::redirect::Policy::limited(5))
        .build()
        .map_err(|e| format!("Gagal membuat HTTP client: {e}"))
}

pub fn is_allowed_download_host(url: &str) -> bool {
    let trimmed = url.trim();
    if trimmed.chars().any(|c| c == '\\' || c.is_control() || c.is_whitespace()) {
        return false;
    }
    let Ok(parsed) = reqwest::Url::parse(trimmed) else {
        return false;
    };
    if !parsed.scheme().eq_ignore_ascii_case("https") {
        return false;
    }
    if !parsed.username().is_empty() || parsed.password().is_some() {
        return false;
    }
    let Some(host) = parsed.host_str().map(|h| h.to_ascii_lowercase()) else {
        return false;
    };
    host == "archive.org"
        || host.ends_with(".archive.org")
        || host == "gutenberg.org"
        || host.ends_with(".gutenberg.org")
}

pub fn build_download_client() -> Result<reqwest::Client, String> {
    reqwest::Client::builder()
        .user_agent(USER_AGENT)
        .connect_timeout(Duration::from_secs(10))
        .read_timeout(Duration::from_secs(30))
        .pool_max_idle_per_host(4)
        .redirect(reqwest::redirect::Policy::custom(|attempt| {
            if attempt.previous().len() >= 10 {
                attempt.stop()
            } else if is_allowed_download_host(attempt.url().as_str()) {
                attempt.follow()
            } else {
                attempt.stop()
            }
        }))
        .build()
        .map_err(|e| format!("Gagal membuat HTTP client unduhan: {e}"))
}

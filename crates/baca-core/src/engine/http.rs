use std::sync::OnceLock;
use std::time::Duration;

const USER_AGENT: &str = "Mozilla/5.0 (Linux; Android 15; Baca/3.6.0) AppleWebKit/537.36";

pub struct SharedHttp {
    pub runtime: tokio::runtime::Runtime,
    pub api: reqwest::Client,
    pub download: reqwest::Client,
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
        .timeout(Duration::from_secs(12))
        .connect_timeout(Duration::from_secs(6))
        .pool_max_idle_per_host(4)
        .redirect(reqwest::redirect::Policy::limited(5))
        .build()
        .map_err(|e| format!("Gagal membuat HTTP client: {e}"))
}

pub fn is_allowed_download_host(url: &str) -> bool {
    let Some(rest) = url.get(..8).filter(|p| p.eq_ignore_ascii_case("https://")).map(|_| &url[8..]) else {
        return false;
    };
    let host_port = rest.split(['/', '?', '#']).next().unwrap_or("");
    let host = host_port.split(':').next().unwrap_or("").to_ascii_lowercase();
    host == "archive.org"
        || host.ends_with(".archive.org")
        || host == "gutenberg.org"
        || host.ends_with(".gutenberg.org")
}

pub fn build_download_client() -> Result<reqwest::Client, String> {
    reqwest::Client::builder()
        .user_agent(USER_AGENT)
        .connect_timeout(Duration::from_secs(8))
        .timeout(Duration::from_secs(120))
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

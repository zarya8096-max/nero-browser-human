use std::collections::HashSet;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use url::Url;

const DEFAULT_RULES: &str = include_str!("../../shared/shield-rules.txt");

/// Lightweight cosmetic ad-slot & cookie-overlay cleanup script shared across Desktop & Android.
pub const COSMETIC_SHIELD_JS: &str = r#"(() => {
  if (window.__neroCosmetic) return;
  window.__neroCosmetic = true;
  const css = `
    ins.adsbygoogle, [id^="google_ads_"], [id^="div-gpt-ad"], .ad-container,
    .ad-banner, .ad-slot, .adsbygoogle, [data-ad-slot], .taboola-widget,
    #onetrust-consent-sdk, .fc-consent-root, .qc-cmp2-container {
      display: none !important; visibility: hidden !important; height: 0 !important;
    }
  `;
  const mount = () => {
    const st = document.createElement('style');
    st.textContent = css;
    (document.head || document.documentElement).appendChild(st);
  };
  if (document.head || document.documentElement) mount();
  else document.addEventListener('DOMContentLoaded', mount, { once: true });
})();"#;

/// Ultra-fast host-suffix Ad, Tracker, Telemetry & Crypto-Miner Shield shared by desktop.
pub struct ShieldEngine {
    blocked_hosts: HashSet<String>,
    enabled: AtomicBool,
    blocked_count: AtomicU64,
}

impl Default for ShieldEngine {
    fn default() -> Self {
        Self::new()
    }
}

impl ShieldEngine {
    pub fn new() -> Self {
        Self::from_rules(DEFAULT_RULES)
    }

    pub fn from_rules(rules: &str) -> Self {
        let mut blocked_hosts = HashSet::new();
        for raw in rules.lines() {
            let line = raw.trim();
            if line.is_empty() || line.starts_with('#') {
                continue;
            }
            let host = line.split('/').next().unwrap_or(line).to_ascii_lowercase();
            if !host.is_empty() {
                blocked_hosts.insert(host);
            }
        }
        Self {
            blocked_hosts,
            enabled: AtomicBool::new(true),
            blocked_count: AtomicU64::new(0),
        }
    }

    pub fn set_enabled(&self, enabled: bool) {
        self.enabled.store(enabled, Ordering::Relaxed);
    }

    pub fn is_enabled(&self) -> bool {
        self.enabled.load(Ordering::Relaxed)
    }

    pub fn rule_count(&self) -> usize {
        self.blocked_hosts.len()
    }

    pub fn blocked_total(&self) -> u64 {
        self.blocked_count.load(Ordering::Relaxed)
    }

    pub fn should_block(&self, raw_url: &str) -> bool {
        if !self.is_enabled() {
            return false;
        }
        let Ok(url) = Url::parse(raw_url) else {
            return false;
        };
        let Some(host) = url.host_str() else {
            return false;
        };
        let lower = host.to_ascii_lowercase();
        let mut candidate = lower.as_str();
        loop {
            if self.blocked_hosts.contains(candidate) {
                self.blocked_count.fetch_add(1, Ordering::Relaxed);
                return true;
            }
            match candidate.split_once('.') {
                Some((_, rest)) if rest.contains('.') => candidate = rest,
                _ => break,
            }
        }
        false
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn blocks_trackers_and_subdomains_without_breaking_games() {
        let shield = ShieldEngine::new();
        assert!(shield.rule_count() > 50);
        assert!(shield.should_block("https://pagead2.googlesyndication.com/pagead/js"));
        assert!(shield.should_block("https://sub.doubleclick.net/pixel"));
        assert!(shield.should_block("https://coinhive.com/lib/miner.js"));
        assert!(!shield.should_block("https://slowroads.io/"));
        assert!(!shield.should_block("https://github.com/zarya8096-max"));
        assert_eq!(shield.blocked_total(), 3);
        assert!(COSMETIC_SHIELD_JS.contains("adsbygoogle"));
    }
}

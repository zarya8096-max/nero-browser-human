/// Distraction-free Reader Mode script injected into the active WebView on both Desktop and Android.
pub const READER_MODE_JS: &str = r#"(() => {
  if (window.__neroReaderActive) { location.reload(); return; }
  window.__neroReaderActive = true;
  const pick = document.querySelector('article, main, [role="main"]') || document.body;
  const title = (pick.querySelector('h1') && pick.querySelector('h1').innerText) || document.title || '';
  const blocks = Array.from(pick.querySelectorAll('h2, h3, p, li, blockquote, pre'))
    .map(el => ({ tag: el.tagName.toLowerCase(), text: (el.innerText || '').trim() }))
    .filter(b => b.text.length > 0 && b.text.length < 4000);
  const isRtl = /[\u0600-\u06FF]/.test(title + (blocks[0] ? blocks[0].text : ''));
  const esc = s => s.replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');
  const html = blocks.map(b => `<${b.tag}>${esc(b.text)}</${b.tag}>`).join('\n');
  document.documentElement.innerHTML = `<head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
    <title>${esc(title)}</title>
    <style>
      body { margin:0; padding:42px 20px 80px; background:#0b1020; color:#e5e7eb;
        font: 18px/1.85 ui-sans-serif, -apple-system, "Vazirmatn", Georgia, serif; }
      article { max-width: 720px; margin: 0 auto; direction: ${isRtl ? 'rtl' : 'ltr'}; }
      h1 { font-size: 32px; line-height: 1.3; margin-bottom: 24px; color: #f8fafc; }
      h2 { font-size: 23px; margin-top: 32px; color: #38bdf8; }
      blockquote { border-${isRtl ? 'right' : 'left'}: 3px solid #818cf8; padding: 6px 16px; color: #cbd5e1; margin: 18px 0; }
      pre { background: #111827; padding: 14px; border-radius: 12px; overflow-x: auto; font-size: 14px; }
      .bar { max-width: 720px; margin: 0 auto 24px; display:flex; justify-content:space-between; align-items:center;
        font-size: 12px; color: #94a3b8; font-family: ui-sans-serif, sans-serif; }
      button { background:#1e293b; color:#f8fafc; border:1px solid #334155; border-radius:999px; padding:6px 14px; cursor:pointer; }
    </style></head>
    <body><div class="bar"><span>Nero Reader Mode</span><button onclick="location.reload()">Exit Reader</button></div>
    <article><h1>${esc(title)}</h1>${html}</article></body>`;
})();"#;

/// Pure-Rust quick text sanitizer helper for bookmark/snippet extraction.
pub fn extract_readable_text(html: &str) -> String {
    let mut out = String::with_capacity(html.len() / 2);
    let mut in_tag = false;
    for ch in html.chars() {
        match ch {
            '<' => in_tag = true,
            '>' => {
                in_tag = false;
                out.push(' ');
            }
            _ if !in_tag => out.push(ch),
            _ => {}
        }
    }
    out.split_whitespace().collect::<Vec<_>>().join(" ")
}

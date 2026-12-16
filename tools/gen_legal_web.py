#!/usr/bin/env python3
"""把 app/src/main/assets/legal/{zh,en}/*.md 生成为 docs/legal/index.html 网页版。

单一来源：应用内离线文本与网页版都来自这些 Markdown；以后改协议只改 Markdown，再重跑本脚本：

    python3 tools/gen_legal_web.py

生成的 docs/legal/index.html 为自包含静态页面（无外部依赖），可直接用 GitHub Pages 托管。
同时会把 Markdown 原文复制到 docs/legal/{zh,en}/ 方便在仓库里直接浏览。
"""

from __future__ import annotations

import pathlib
import shutil

import markdown

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/assets/legal"
OUT = ROOT / "docs/legal"

DOCS = [
    ("terms", "用户服务协议", "User Agreement"),
    ("privacy", "隐私政策", "Privacy Policy"),
    ("copyright", "版权声明", "Copyright Notice"),
    ("oss", "开源协议说明", "Open Source Licenses"),
]
LANGS = ("zh", "en")

REPO_URL = "https://github.com/Thinking114514/wandisk"

CSS = """
:root{
  --bg:#070b16; --lime:#d7ff3f; --text:#eef2ff; --muted:#9aa7c7;
  --card:rgba(16,22,42,.72); --line:rgba(255,255,255,.12); --soft:rgba(255,255,255,.06);
}
*{box-sizing:border-box}
html{scroll-behavior:smooth}
body{
  margin:0; color:var(--text); min-height:100vh; line-height:1.75;
  font-family:-apple-system,BlinkMacSystemFont,"Segoe UI","PingFang SC","Hiragino Sans GB","Microsoft YaHei",sans-serif;
  background:
    radial-gradient(900px 620px at 10% -10%, rgba(215,255,63,.16), transparent 62%),
    radial-gradient(820px 640px at 100% 0%, rgba(96,128,255,.30), transparent 60%),
    radial-gradient(760px 520px at 48% 112%, rgba(255,94,160,.18), transparent 62%),
    var(--bg);
  background-attachment:fixed;
}
a{color:var(--lime); text-decoration:none}
a:hover{text-decoration:underline}
.wrap{max-width:840px; margin:0 auto; padding:0 18px}
header.hero{padding:56px 0 18px; text-align:center}
.brand{display:inline-flex; align-items:center; gap:8px; font-size:13px; letter-spacing:.18em; color:var(--muted); text-transform:uppercase}
.brand b{color:var(--lime); letter-spacing:.05em}
h1#page-title{font-size:clamp(28px,5vw,40px); margin:14px 0 6px; font-weight:700; letter-spacing:.02em}
#page-sub{margin:0; color:var(--muted); font-size:14px}
.controls{
  position:sticky; top:10px; z-index:5; margin:26px auto 18px;
  display:flex; flex-wrap:wrap; gap:10px; align-items:center; justify-content:space-between;
  padding:10px 12px; border-radius:20px; border:1px solid var(--line);
  background:rgba(10,14,28,.74); backdrop-filter:blur(18px); -webkit-backdrop-filter:blur(18px);
  box-shadow:0 10px 40px rgba(0,0,0,.35), inset 0 1px 0 rgba(255,255,255,.08);
}
.tabs{display:flex; flex-wrap:wrap; gap:6px}
button{
  font:inherit; font-size:13px; color:var(--text); cursor:pointer;
  padding:8px 13px; border-radius:999px; border:1px solid var(--line);
  background:var(--soft); transition:all .18s ease;
}
button:hover{border-color:rgba(215,255,63,.55)}
button.active{background:var(--lime); color:#0a0d06; border-color:var(--lime); font-weight:700}
.lang{display:flex; gap:4px; padding:3px; border-radius:999px; background:rgba(255,255,255,.05); border:1px solid var(--line)}
.lang button{padding:6px 12px; border:none; background:transparent}
.lang button.active{background:rgba(215,255,63,.92); color:#0a0d06}
main{padding:6px 0 40px}
article.doc{
  padding:30px clamp(18px,4vw,40px); border-radius:24px; border:1px solid var(--line);
  background:var(--card); backdrop-filter:blur(20px); -webkit-backdrop-filter:blur(20px);
  box-shadow:0 20px 70px rgba(0,0,0,.42), inset 0 1px 0 rgba(255,255,255,.08);
}
article.doc h1{
  margin:0 0 18px; font-size:clamp(22px,3.6vw,30px); line-height:1.35; color:var(--lime);
  padding-bottom:14px; border-bottom:1px solid var(--line);
}
article.doc h2{font-size:17px; margin:28px 0 10px; color:var(--lime); letter-spacing:.01em}
article.doc h3{font-size:15px; margin:20px 0 8px; color:#dfe6ff}
article.doc p{margin:10px 0; color:#dfe6ff; font-size:14.5px; word-break:break-word}
article.doc ul{margin:8px 0 8px; padding-left:1.25em}
article.doc li{margin:6px 0; font-size:14.5px; color:#dfe6ff}
article.doc strong{color:#fff}
article.doc a{word-break:break-all}
footer{padding:10px 0 46px; color:var(--muted); font-size:12.5px; text-align:center}
footer .repo{color:var(--lime)}
@media (max-width:560px){
  header.hero{padding-top:38px}
  .controls{position:static}
  article.doc{padding:22px 16px; border-radius:18px}
}
@media print{
  body{background:#fff; color:#111}
  .controls,footer,header.hero .brand{display:none}
  article.doc{box-shadow:none; border:none; background:#fff; padding:0}
  article.doc h1,article.doc h2{color:#111}
  article.doc p,article.doc li{color:#111}
}
"""

JS = """
(function(){
  var DOCS = {docs_json};
  var state = {doc: 'terms', lang: 'zh'};

  function parseHash(){
    var h = (location.hash || '').replace('#', '');
    if (!h) return;
    var en = h.endsWith('-en');
    var id = en ? h.slice(0, -3) : h;
    if (DOCS.some(function(d){ return d.id === id; })) {
      state.doc = id;
      if (en) state.lang = 'en';
    }
    if (location.search.indexOf('lang=en') >= 0) state.lang = 'en';
  }

  function apply(){
    document.querySelectorAll('article.doc').forEach(function(a){
      var on = a.dataset.doc === state.doc && a.dataset.lang === state.lang;
      a.hidden = !on;
    });
    document.querySelectorAll('#tabs button').forEach(function(b){
      b.classList.toggle('active', b.dataset.doc === state.doc);
      b.setAttribute('aria-selected', b.dataset.doc === state.doc ? 'true' : 'false');
    });
    document.querySelectorAll('.lang button').forEach(function(b){
      b.classList.toggle('active', b.dataset.lang === state.lang);
    });
    var isZh = state.lang === 'zh';
    document.documentElement.lang = isZh ? 'zh-CN' : 'en';
    document.getElementById('page-title').textContent = isZh ? '法律与协议' : 'Legal & Agreements';
    document.getElementById('page-sub').textContent = isZh
      ? '用户服务协议 · 隐私政策 · 版权声明 · 开源协议说明'
      : 'User Agreement · Privacy Policy · Copyright Notice · Open Source Licenses';
    var cur = DOCS.filter(function(d){ return d.id === state.doc; })[0];
    document.title = '腕盘 · ' + (isZh ? cur.zh : cur.en) + ' | Wandisk';
    var hash = state.doc + (isZh ? '' : '-en');
    if (location.hash !== '#' + hash) history.replaceState(null, '', '#' + hash);
  }

  document.querySelectorAll('#tabs button').forEach(function(b){
    b.addEventListener('click', function(){ state.doc = b.dataset.doc; apply(); window.scrollTo({top: 0, behavior: 'smooth'}); });
  });
  document.querySelectorAll('.lang button').forEach(function(b){
    b.addEventListener('click', function(){ state.lang = b.dataset.lang; apply(); });
  });
  window.addEventListener('hashchange', function(){ parseHash(); apply(); });
  parseHash();
  apply();
})();
"""


def render() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    # 拷贝 Markdown 原文，方便仓库内直接浏览
    for lang in LANGS:
        dst = OUT / lang
        dst.mkdir(parents=True, exist_ok=True)
        for doc_id, _, _ in DOCS:
            src = SRC / lang / f"{doc_id}.md"
            if not src.exists():
                raise SystemExit(f"缺少协议源文件：{src}")
            shutil.copyfile(src, dst / f"{doc_id}.md")

    articles = []
    for doc_id, zh_label, en_label in DOCS:
        for lang in LANGS:
            md_text = (SRC / lang / f"{doc_id}.md").read_text(encoding="utf-8")
            body = markdown.markdown(md_text, extensions=["sane_lists", "nl2br"])
            hidden = "" if (doc_id == "terms" and lang == "zh") else " hidden"
            articles.append(
                f'<article class="doc" data-doc="{doc_id}" data-lang="{lang}"{hidden}>\n{body}\n</article>'
            )

    tabs = "\n".join(
        f'        <button type="button" role="tab" data-doc="{doc_id}" class="{"active" if doc_id == "terms" else ""}">'
        f'<span class="zh-only">{zh_label}</span></button>'
        for doc_id, zh_label, _ in DOCS
    )
    # 标签文案随语言切换：简单起见用两段 span + JS 更新
    tabs_en = {doc_id: en_label for doc_id, _, en_label in DOCS}
    docs_json = "[" + ",".join(
        '{"id":"%s","zh":"%s","en":"%s"}' % (doc_id, zh_label, en_label)
        for doc_id, zh_label, en_label in DOCS
    ) + "]"

    html_text = f"""<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="color-scheme" content="dark">
<title>腕盘 · 法律与协议 | Wandisk</title>
<meta name="description" content="腕盘（Wandisk）用户服务协议、隐私政策、版权声明与开源协议说明（中英双语）。">
<style>{CSS}</style>
</head>
<body>
<div class="wrap">
  <header class="hero">
    <div class="brand"><b>腕盘</b> · Wandisk</div>
    <h1 id="page-title">法律与协议</h1>
    <p id="page-sub">用户服务协议 · 隐私政策 · 版权声明 · 开源协议说明</p>
    <div class="controls" role="navigation" aria-label="协议导航">
      <nav class="tabs" id="tabs" role="tablist">
{tabs}
      </nav>
      <div class="lang" role="group" aria-label="语言 / Language">
        <button type="button" data-lang="zh" class="active">中文</button>
        <button type="button" data-lang="en">English</button>
      </div>
    </div>
  </header>
  <main>
{chr(10).join(articles)}
  </main>
  <footer>
    <p>腕盘（Wandisk）· 开源项目（MIT）· <a class="repo" href="{REPO_URL}" target="_blank" rel="noopener">github.com/Thinking114514/wandisk</a></p>
    <p>本页面由仓库内 Markdown 协议源文件生成；应用内「设置 → 关于 → 法律与协议」提供同一份离线全文。</p>
  </footer>
</div>
<script>
{JS.replace("{docs_json}", docs_json)}
</script>
</body>
</html>
"""
    # 标签按钮文案双语切换：初始中文，JS 里根据语言更新按钮文本
    html_text = html_text.replace(
        "    var cur = DOCS.filter(function(d){ return d.id === state.doc; })[0];",
        """    document.querySelectorAll('#tabs button').forEach(function(b){
      var d = DOCS.filter(function(x){ return x.id === b.dataset.doc; })[0];
      b.textContent = isZh ? d.zh : d.en;
    });
    var cur = DOCS.filter(function(d){ return d.id === state.doc; })[0];""",
    )

    out_file = OUT / "index.html"
    out_file.write_text(html_text, encoding="utf-8")
    print(f"生成完成：{out_file}（{len(html_text) // 1024} KB）")
    print(f"Markdown 副本：{OUT}/zh、{OUT}/en")


if __name__ == "__main__":
    render()

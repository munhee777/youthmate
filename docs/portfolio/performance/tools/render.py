"""성능 기록 폴더의 chart.png·measurements.png를 다시 그린다.

사용: python3 render.py <측정 폴더>
폴더의 chart.json(차트 정의)과 measurements.txt(측정 원문)를 읽어 source/*.html을 만들고
headless Chrome으로 PNG를 찍는다. 새 의존성 없이 macOS의 Chrome만 쓴다.
"""
import html
import json
import subprocess
import sys
import tempfile
from pathlib import Path

CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
BEFORE, AFTER = "#eb6834", "#2a78d6"  # dataviz 기본 팔레트 2·1번, 색각 검사 통과


def chart_html(spec):
    rows, maxv = spec["rows"], spec["max"]
    width, left, right, top, bar, gap, group = 880, 230, 70, 118, 18, 2, 64
    plot = width - left - right
    x = lambda v: v / maxv * plot
    marks = []
    for i, (name, before, after) in enumerate(rows):
        y = top + i * group
        marks.append(f'<text x="{left - 14}" y="{y + bar + 5}" class="cat">{html.escape(name)}</text>')
        for j, (v, cls) in enumerate([(before, "b"), (after, "a")]):
            yy, w = y + j * (bar + gap), max(x(v), 4)
            marks.append(f'<path class="{cls}" d="M{left},{yy} h{w - 4} a4,4 0 0 1 4,4 v{bar - 8} '
                         f'a4,4 0 0 1 -4,4 h-{w - 4} z"/>')
            marks.append(f'<text x="{left + w + 6}" y="{yy + bar - 4}" class="val">{v:g}{spec.get("unit", "ms")}</text>')
    bottom = top + len(rows) * group - 10
    grid = "".join(f'<line x1="{left + x(t)}" y1="{top - 8}" x2="{left + x(t)}" y2="{bottom}" class="grid"/>'
                   f'<text x="{left + x(t)}" y="{bottom + 16}" class="tick">{t:g}</text>' for t in spec["ticks"])
    svg_h = bottom - top + 60
    e = html.escape
    page = f'''<!doctype html><html lang="ko"><meta charset="utf-8"><style>
body{{margin:0;background:#fcfcfb;font-family:"Apple SD Gothic Neo",sans-serif;color:#0b0b0b}}
.wrap{{width:{width}px;padding:28px 0 0}} h1{{font-size:20px;margin:0 32px 4px}}
p.sub{{margin:0 32px;color:#52514e;font-size:13px}}
.legend{{margin:14px 32px 0;font-size:13px;color:#52514e;display:flex;gap:18px}}
.sw{{display:inline-block;width:12px;height:12px;border-radius:3px;vertical-align:-1px;margin-right:6px}}
svg text{{font-family:inherit}} .cat{{text-anchor:end;font-size:13px}} .val{{font-size:12px;fill:#52514e}}
.tick{{text-anchor:middle;font-size:11px;fill:#8a8984}} .grid{{stroke:#e8e7e3}}
.b{{fill:{BEFORE}}} .a{{fill:{AFTER}}} .foot{{margin:6px 32px 24px;font-size:12px;color:#8a8984}}
</style><div class="wrap"><h1>{e(spec["title"])}</h1><p class="sub">{e(spec["subtitle"])}</p>
<div class="legend"><span><i class="sw" style="background:{BEFORE}"></i>{e(spec["before"])}</span>
<span><i class="sw" style="background:{AFTER}"></i>{e(spec["after"])}</span></div>
<svg width="{width}" height="{svg_h}" viewBox="0 {top - 30} {width} {svg_h}" role="img" aria-label="{e(spec["title"])}">
{grid}{"".join(marks)}</svg><p class="foot">{e(spec["footer"])}</p></div></html>'''
    return page, svg_h + 150


def log_html(text, title):
    def line(raw):
        esc = html.escape(raw)
        if raw.startswith("=="):
            return f'<span class="h">{esc}</span>'
        return f'<span class="c">{esc}</span>' if raw.startswith("#") else esc
    body = "\n".join(line(l) for l in text.splitlines())
    page = f'''<!doctype html><html lang="ko"><meta charset="utf-8"><style>
body{{margin:0;background:#1a1a19}} .term{{width:960px;color:#e6e5e0;
font:13px/1.55 "SF Mono",Menlo,"Apple SD Gothic Neo",monospace;padding-bottom:18px}}
.bar{{background:#2b2b29;padding:9px 14px;color:#a8a79f;font:12px "Apple SD Gothic Neo",sans-serif}}
.dot{{display:inline-block;width:11px;height:11px;border-radius:50%;margin-right:6px;vertical-align:-1px}}
pre{{margin:0;padding:14px 18px}} .h{{color:#7fb2f0}} .c{{color:#8a8984}}
</style><div class="term"><div class="bar"><i class="dot" style="background:#e66767"></i>
<i class="dot" style="background:#c98500"></i><i class="dot" style="background:#0ca30c"></i>&nbsp; {html.escape(title)}</div>
<pre>{body}</pre></div></html>'''
    return page, len(text.splitlines()) * 20 + 80


def shoot(html_path, png_path, width, height, profile):
    subprocess.run([CHROME, "--headless=new", f"--user-data-dir={profile}", "--hide-scrollbars",
                    "--force-device-scale-factor=2", f"--window-size={width},{height}",
                    f"--screenshot={png_path}", html_path.as_uri()], check=True, capture_output=True)


def main(folder):
    folder = Path(folder).resolve()
    spec = json.loads((folder / "chart.json").read_text())
    (folder / "source").mkdir(exist_ok=True)
    chart, chart_h = chart_html(spec)
    log, log_h = log_html((folder / "measurements.txt").read_text(), spec["log_title"])
    with tempfile.TemporaryDirectory() as profile:
        for name, page, width, height, png in [("chart.html", chart, 880, chart_h, "chart.png"),
                                               ("log.html", log, 960, log_h, "measurements.png")]:
            path = folder / "source" / name
            path.write_text(page)
            shoot(path, folder / png, width, height, profile)
    print("그림:", folder / "chart.png", folder / "measurements.png")


if __name__ == "__main__":
    main(sys.argv[1])

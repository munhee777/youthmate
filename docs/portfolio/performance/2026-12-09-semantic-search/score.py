import json, sys
raw = json.load(open("raw.json", encoding="utf-8"))
J = json.load(open(sys.argv[1] if len(sys.argv) > 1 else "judgments.json", encoding="utf-8"))
def rel(qi, pid): return J.get(f"{qi}|{pid}") == "1"
rows = {}
KEEP = [0, 2, 3, 6, 8, 10, 11, 14, 16, 17, 18, 20]
N = 5
for qi, q in enumerate(raw["queries"]):
    if qi not in KEEP: continue
    q = {**q, "keyword": q["keyword"][:N], "ai": q["ai"][:N]}
    pool = set(q["keyword"]) | set(q["ai"])
    pool_rel = {p for p in pool if rel(qi, p)}
    for name in ("keyword", "ai"):
        top = q[name]
        hits = [rel(qi, p) for p in top]
        p10 = sum(hits) / N
        recall = (sum(hits) / len(pool_rel)) if pool_rel else None
        rr = next((1 / (i + 1) for i, h in enumerate(hits) if h), 0)
        rows.setdefault((q["group"], name), []).append((p10, recall, rr, len(top) == 0))
def avg(xs): xs = [x for x in xs if x is not None]; return sum(xs) / len(xs) if xs else float("nan")
print("그룹 방식 P@5 재현율 MRR 0건비율")
for (g, n), v in sorted(rows.items()):
    print(g, n, *(f"{avg([r[i] for r in v]):.2f}" for i in range(4)))
for n in ("keyword", "ai"):
    v = [r for (g, nn), rs in rows.items() if nn == n for r in rs]
    print("전체", n, *(f"{avg([r[i] for r in v]):.2f}" for i in range(4)))

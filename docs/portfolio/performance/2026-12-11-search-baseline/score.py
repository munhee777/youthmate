import json, os, sys
# 사용법: python3 score.py judgments.json [lenient]  (lenient: 애매를 관련 있음으로 센다)
raw = json.load(open("raw.json", encoding="utf-8"))
J = json.load(open(sys.argv[1], encoding="utf-8"))
OK = {"1", "2"} if len(sys.argv) > 2 and sys.argv[2] == "lenient" else {"1"}
NAMES = {"A": "A(현재 기본)", "B": "B(마감 제외)", "K": "키워드"}
# after.json(구현 후 새 기본 AI 검색)이 있으면 함께 채점한다
AFTER = json.load(open("after.json", encoding="utf-8")) if os.path.exists("after.json") else None
if AFTER:
    NAMES["after"] = "after(구현 후)"
    for q, a in zip(raw["queries"], AFTER["queries"]):
        assert q["i"] == a["i"] and q["q"] == a["q"]
        q["after"] = a["items"]
def rel(qi, pid): return J.get(f"{qi}|{pid}") in OK
def metrics(q, s):
    qi, top = q["i"], q[s]
    ids = [r["id"] for r in top]
    # 풀링 판정은 세 방식의 상위 5개뿐이라 6~10위는 판정이 없으면 정답이 아닌 것으로 센다(하한)
    h5 = [rel(qi, p) for p in ids[:5]]
    # after 상위 5개의 판정 풀 밖 정책은 오답으로 치지 않고 분모에서 뺀다
    judged5 = 5 - (sum(f"{qi}|{p}" not in J for p in ids[:5]) if s == "after" else 0)
    h10 = [rel(qi, p) for p in ids[:10]]
    pool = {p for t in "ABK" for p in (r["id"] for r in q[t][:5]) if rel(qi, p)}
    now5 = [rel(qi, r["id"]) and r["status"] == "OPEN" for r in top[:5]]
    closed5 = [r["status"] == "CLOSED" for r in top[:5]]
    empty = not top or (s in "AB" and q["noResult"][s])  # 서비스는 1위 거리가 0.75를 넘으면 AI 결과를 비운다
    return (sum(h5) / judged5 if judged5 else None, sum(h10) / 10, sum(h5) / len(pool) if pool else None,
            next((1 / (i + 1) for i, h in enumerate(h10) if h), 0), empty, sum(now5) / judged5 if judged5 else None,
            sum(closed5) / len(closed5) if closed5 else None)
def avg(xs):
    xs = [x for x in xs if x is not None]
    return sum(xs) / len(xs) if xs else float("nan")
HEAD = "구분 방식 P@5 P@10 재현율 MRR 0건비율 신청가능정답률 마감비율"
def table(title, qs):
    print(f"\n[{title}] 질의 {len(qs)}개\n{HEAD}")
    for s in NAMES:
        rows = [metrics(q, s) for q in qs]
        print(title, NAMES[s], *(f"{avg([r[i] for r in rows]):.2f}" for i in range(7)))
qs = raw["queries"]
for cat in dict.fromkeys(q["cat"] for q in qs):
    table(cat, [q for q in qs if q["cat"] == cat])
table("이전 12개", [q for q in qs if q["prevIdx"] is not None])
table("전체", qs)
if AFTER:
    unjudged = [(q, r) for q in qs for r in q["after"][:5] if f"{q['i']}|{r['id']}" not in J]
    print(f"\nafter 상위 5개 미판정: {len(unjudged)}건")
    for q, r in unjudged:
        print(f"  {q['i']}|{r['id']} [{q['q']}] {r['title']} ({r['status']})")
    top5 = [([r["id"] for r in q["B"][:5]], [r["id"] for r in q["after"][:5]]) for q in qs]
    print(f"B와 after 상위 5개 일치율: {sum(len(set(b) & set(a)) for b, a in top5)}/{sum(len(b) for b, _ in top5)}"
          f", 순서까지 같은 질의 {sum(a == b for b, a in top5)}/{len(qs)}")
    print(f"after 상위 10개 중 마감: {sum(r['status'] == 'CLOSED' for q in qs for r in q['after'])}건")

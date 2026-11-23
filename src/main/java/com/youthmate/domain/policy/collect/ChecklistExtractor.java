package com.youthmate.domain.policy.collect;

import com.youthmate.domain.policy.entity.PolicyChecklistItem.Spec;
import com.youthmate.domain.policy.enums.ChecklistItemType;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 제출 서류 원문은 한 층짜리 연번 목록일 때만 항목으로 나눈다. 애매하면 원문 그대로 한 항목에 담는다
final class ChecklistExtractor {

    private static final String CIRCLED = "①②③④⑤⑥⑦⑧⑨⑩⑪⑫⑬⑭⑮⑯⑰⑱⑲⑳";
    private static final String HANGUL = "가나다라마바사아자차카타파하";
    private static final Pattern NUMBERED = Pattern.compile("^(\\d{1,2})[.)]\\s*(.+)$");
    private static final Pattern CIRCLED_ITEM = Pattern.compile("^([" + CIRCLED + "])\\s*(.+)$");
    private static final Pattern HANGUL_ITEM = Pattern.compile("^([" + HANGUL + "])[.)]\\s*(.+)$");
    // 한 줄에 다음 번호가 이어 붙은 경우(예: "1. 신청서   2. 계획서")
    private static final Pattern INLINE_NEXT = Pattern.compile("\\s(\\d{1,2}[.)]|[" + CIRCLED + "]|[" + HANGUL + "][.)])\\s");

    private ChecklistExtractor() {
    }

    static List<Spec> extract(String applicationMethod, String applicationUrl, String documents) {
        return extract(applicationMethod, applicationUrl, documents, null);
    }

    // aiDocuments: 검증을 통과한 AI 서류 항목. 없으면 규칙으로 나눈다
    static List<Spec> extract(String applicationMethod, String applicationUrl, String documents,
                              List<Spec> aiDocuments) {
        List<Spec> items = new ArrayList<>();
        items.add(new Spec(ChecklistItemType.PROCEDURE, "자격 조건과 신청 방법 확인", applicationMethod));
        if (documents != null && aiDocuments != null && !aiDocuments.isEmpty()) {
            items.addAll(aiDocuments);
        } else if (documents != null) {
            List<String> split = splitCleanList(documents);
            if (split.isEmpty()) {
                items.add(new Spec(ChecklistItemType.DOCUMENT, "제출 서류 준비", documents));
            } else {
                split.forEach(title -> items.add(new Spec(ChecklistItemType.DOCUMENT, title, null)));
            }
        }
        items.add(new Spec(ChecklistItemType.PROCEDURE, "공식 신청처에서 신청",
                applicationUrl != null ? applicationUrl : applicationMethod));
        return items;
    }

    static List<String> splitCleanList(String text) {
        List<String> lines = text.lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
        if (lines.size() < 2) {
            return List.of();
        }
        List<String> titles = new ArrayList<>();
        for (Pattern pattern : List.of(NUMBERED, CIRCLED_ITEM, HANGUL_ITEM)) {
            titles.clear();
            for (int i = 0; i < lines.size(); i++) {
                Matcher m = pattern.matcher(lines.get(i));
                if (!m.matches() || ordinal(pattern, m.group(1)) != i + 1 || INLINE_NEXT.matcher(m.group(2)).find()) {
                    break;
                }
                String title = m.group(2).strip();
                titles.add(title.length() > 300 ? title.substring(0, 300) : title);
            }
            if (titles.size() == lines.size()) {
                return List.copyOf(titles);
            }
        }
        return List.of();
    }

    private static int ordinal(Pattern pattern, String marker) {
        if (pattern == NUMBERED) {
            return Integer.parseInt(marker);
        }
        return (pattern == CIRCLED_ITEM ? CIRCLED : HANGUL).indexOf(marker) + 1;
    }
}

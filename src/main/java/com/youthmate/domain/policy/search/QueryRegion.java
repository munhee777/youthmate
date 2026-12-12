package com.youthmate.domain.policy.search;

import com.youthmate.domain.region.dto.RegionName;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// 검색어에 적힌 지역을 읽는다. 엉뚱한 지역으로 좁히는 쪽이 더 나빠, 토큰 전체가 일치하고 한 곳으로 정해질 때만 인정한다
final class QueryRegion {

    private static final Map<String, String> SIDO_ALIASES = Map.ofEntries(
            Map.entry("서울", "서울특별시"), Map.entry("서울시", "서울특별시"),
            Map.entry("부산", "부산광역시"), Map.entry("부산시", "부산광역시"),
            Map.entry("대구", "대구광역시"), Map.entry("대구시", "대구광역시"),
            Map.entry("인천", "인천광역시"), Map.entry("인천시", "인천광역시"),
            Map.entry("대전", "대전광역시"), Map.entry("대전시", "대전광역시"),
            Map.entry("울산", "울산광역시"), Map.entry("울산시", "울산광역시"),
            Map.entry("세종", "세종특별자치시"), Map.entry("세종시", "세종특별자치시"),
            Map.entry("강원", "강원특별자치도"), Map.entry("강원도", "강원특별자치도"),
            Map.entry("충북", "충청북도"), Map.entry("충남", "충청남도"),
            Map.entry("전북", "전북특별자치도"), Map.entry("전남", "전남광주통합특별시"),
            Map.entry("경북", "경상북도"), Map.entry("경남", "경상남도"),
            Map.entry("제주", "제주특별자치도"), Map.entry("제주도", "제주특별자치도"));
    // 혼자서는 지역으로 보지 않고(경기 침체, 광주광역시와 경기 광주), 시·군·구 앞의 시·도로만 쓴다
    private static final Map<String, String> QUALIFIER_ONLY = Map.of("경기", "경기도", "광주", "전남광주통합특별시");
    // 옛 광주광역시도 "광주시"로 불려 시·도 없이는 정할 수 없다
    private static final Set<String> NEEDS_SIDO = Set.of("광주시");
    private static final List<String> PARTICLES = List.of("에서", "에", "의");

    // 아래는 필터를 끄는 데만 쓴다. 지역이 더 언급됐거나 빼 달라는 말이 있으면 한쪽으로 좁히지 않는다
    private static final Map<String, String> MENTION_ONLY =
            Map.of("광주광역시", "전남광주통합특별시", "전라남도", "전남광주통합특별시", "전라북도", "전북특별자치도");
    private static final Pattern WORD_BREAK = Pattern.compile("[^\\p{L}\\p{N}]+|ㆍ");
    private static final Pattern PARTICLE_TAIL = Pattern.compile(
            "(이랑|랑|과|와|하고|이나|나|으로|로|에서|에|의|은|는|이|가|을|를|도|만|까지|부터|보다|쪽)*");
    private static final List<String> NEGATIONS = List.of("말고", "빼고", "제외", "아닌");

    private QueryRegion() {
    }

    record Match(String code, String name) {
    }

    static Optional<Match> detect(String query, List<RegionName> regions) {
        Map<String, RegionName> sidoByName = regions.stream().filter(r -> r.parentName() == null)
                .collect(Collectors.toMap(RegionName::name, r -> r));
        // 세종처럼 시·도와 이름이 같은 시·군·구는 시·도로만 본다
        Map<String, List<RegionName>> sigunguByName = regions.stream()
                .filter(r -> r.parentName() != null && !r.name().equals(r.parentName()))
                .collect(Collectors.groupingBy(RegionName::name));
        List<String> tokens = Arrays.stream(query.strip().split("\\s+")).map(QueryRegion::dropParticle).toList();

        Set<String> sidos = tokens.stream()
                .map(t -> sidoByName.containsKey(t) ? t : SIDO_ALIASES.get(t))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<String> sigungus = tokens.stream().filter(sigunguByName::containsKey).distinct().toList();
        List<String> words = WORD_BREAK.splitAsStream(query).toList();
        Set<String> mentionedSidos = Stream.of(
                        sidoByName.keySet().stream().map(name -> Map.entry(name, name)),
                        SIDO_ALIASES.entrySet().stream(),
                        QUALIFIER_ONLY.entrySet().stream(),
                        MENTION_ONLY.entrySet().stream())
                .flatMap(entries -> entries)
                .filter(e -> mentions(words, e.getKey()))
                .map(Map.Entry::getValue)
                .collect(Collectors.toSet());
        long mentionedSigungus = sigunguByName.keySet().stream().filter(name -> mentions(words, name)).count();
        if (mentionedSidos.size() > 1 || mentionedSigungus > 1 || NEGATIONS.stream().anyMatch(query::contains)) {
            return Optional.empty();
        }
        if (sigungus.isEmpty()) {
            return sidos.stream().findFirst().map(sidoByName::get).map(r -> new Match(r.code(), r.name()));
        }
        Set<String> parents = sidos.isEmpty()
                ? tokens.stream().map(QUALIFIER_ONLY::get).filter(Objects::nonNull).collect(Collectors.toSet())
                : sidos;
        String sigungu = sigungus.getFirst();
        List<RegionName> found = sigunguByName.get(sigungu).stream()
                .filter(r -> parents.isEmpty() ? !NEEDS_SIDO.contains(sigungu) : parents.contains(r.parentName()))
                .toList();
        return found.size() == 1 && (mentionedSidos.isEmpty() || mentionedSidos.contains(found.getFirst().parentName()))
                ? Optional.of(new Match(found.getFirst().code(), found.getFirst().parentName() + " " + sigungu))
                : Optional.empty();
    }

    private static boolean mentions(List<String> words, String name) {
        return words.stream().anyMatch(w -> w.startsWith(name) && PARTICLE_TAIL.matcher(w.substring(name.length())).matches());
    }

    private static String dropParticle(String token) {
        return PARTICLES.stream()
                .filter(p -> token.length() > p.length() && token.endsWith(p))
                .findFirst()
                .map(p -> token.substring(0, token.length() - p.length()))
                .orElse(token);
    }
}

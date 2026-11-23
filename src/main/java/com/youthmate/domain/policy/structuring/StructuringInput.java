package com.youthmate.domain.policy.structuring;

import com.youthmate.domain.policy.collect.YouthCenterPolicy;
import com.youthmate.domain.policy.collect.YouthCenterPolicyMapper;

public record StructuringInput(
        String externalId,
        String title,
        String additionalQualification,
        String excludedTargets,
        String incomeText,
        String documents) {

    public static StructuringInput from(YouthCenterPolicy p) {
        return new StructuringInput(
                p.plcyNo().strip(),
                YouthCenterPolicyMapper.text(p.plcyNm()).orElse(""),
                YouthCenterPolicyMapper.text(p.addAplyQlfcCndCn()).orElse(null),
                YouthCenterPolicyMapper.text(p.ptcpPrpTrgtCn()).orElse(null),
                YouthCenterPolicyMapper.text(p.earnEtcCn()).orElse(null),
                YouthCenterPolicyMapper.text(p.sbmsnDcmntCn()).orElse(null));
    }

    public boolean hasFreeText() {
        return conditionText().length() > 0 || documents != null;
    }

    public String conditionText() {
        StringBuilder sb = new StringBuilder();
        for (String t : new String[] {additionalQualification, excludedTargets, incomeText}) {
            if (t != null) {
                sb.append(t).append('\n');
            }
        }
        return sb.toString();
    }

    public String toPrompt() {
        StringBuilder sb = new StringBuilder("[정책명] ").append(title).append('\n');
        section(sb, "추가 자격", additionalQualification);
        section(sb, "참여 제외 대상", excludedTargets);
        section(sb, "소득 조건", incomeText);
        section(sb, "제출 서류", documents);
        return sb.toString();
    }

    private static void section(StringBuilder sb, String name, String body) {
        if (body != null) {
            sb.append("\n[").append(name).append("]\n").append(body).append('\n');
        }
    }
}

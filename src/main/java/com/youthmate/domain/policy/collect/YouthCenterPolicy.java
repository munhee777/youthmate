package com.youthmate.domain.policy.collect;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// 온통청년 청년정책 API 응답 한 건. 모든 값이 문자열로 온다
@JsonIgnoreProperties(ignoreUnknown = true)
public record YouthCenterPolicy(
        String plcyNo,
        String pvsnInstGroupCd,
        String plcyNm,
        String plcyExplnCn,
        String plcySprtCn,
        String sprvsnInstCd,
        String sprvsnInstCdNm,
        String operInstCdNm,
        String aplyPrdSeCd,
        String aplyYmd,
        String plcyAplyMthdCn,
        String aplyUrlAddr,
        String sbmsnDcmntCn,
        String bizPrdEndYmd,
        String zipCd,
        String sprtTrgtMinAge,
        String sprtTrgtMaxAge,
        String jobCd,
        String earnCndSeCd,
        String earnMinAmt,
        String earnMaxAmt,
        String earnEtcCn,
        String schoolCd,
        String mrgSttsCd,
        String plcyMajorCd,
        String sbizCd,
        String addAplyQlfcCndCn,
        String ptcpPrpTrgtCn,
        String lastMdfcnDt,
        String lclsfNm) {
}

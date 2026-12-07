-- AI 초안을 쓸 때 개인정보가 OpenAI(국외)로 전송되는 것에 대한 별도 동의를 동의 이력에 저장한다
ALTER TABLE user_consents DROP CONSTRAINT ck_user_consents_type;
ALTER TABLE user_consents ADD CONSTRAINT ck_user_consents_type
    CHECK (consent_type IN ('TERMS_OF_SERVICE', 'PRIVACY_COLLECTION', 'AI_TRANSFER'));

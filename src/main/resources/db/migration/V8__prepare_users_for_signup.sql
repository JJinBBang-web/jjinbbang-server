ALTER TABLE users
    MODIFY COLUMN university_id BIGINT NULL COMMENT '대학교 ID. 학교 인증 전에는 NULL',
    ADD COLUMN email VARCHAR(255) NULL COMMENT '카카오 계정 이메일' AFTER provider_id,
    ADD COLUMN university_email_hmac CHAR(64) NULL COMMENT '학교 웹메일 HMAC. 원문은 저장하지 않는다' AFTER university_email,
    ADD CONSTRAINT uk_users_university_email_hmac UNIQUE (university_email_hmac);

CREATE TABLE user_agreements (
    user_id BIGINT NOT NULL COMMENT '사용자 ID',
    type VARCHAR(20) NOT NULL COMMENT 'AGE_14, TERMS_OF_SERVICE, PRIVACY_POLICY, MARKETING',
    agreed BIT(1) NOT NULL COMMENT '동의 여부',
    agreed_at DATETIME(6) NOT NULL COMMENT '마지막으로 동의 또는 철회한 일시',
    CONSTRAINT pk_user_agreements PRIMARY KEY (user_id, type),
    CONSTRAINT fk_user_agreements_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

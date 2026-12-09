-- 배포용 초기 데이터. 앱이 켜질 때마다 실행된다.
-- 카테고리는 표가 비어 있을 때(첫 배포)만 넣는다. 관리자가 지운 기본 카테고리가 다시 생기지 않게 한다.
-- 가이드는 관리자 화면에서 실제 해지 방법을 확인해 올린다.
INSERT INTO category (name, slug)
SELECT name, slug FROM (
    SELECT 1 AS ord, 'OTT' AS name, 'ott' AS slug
    UNION ALL SELECT 2, '음악', 'music'
    UNION ALL SELECT 3, '쇼핑 멤버십', 'shopping'
    UNION ALL SELECT 4, 'AI·생산성', 'ai'
    UNION ALL SELECT 5, '배달·생활', 'life'
    UNION ALL SELECT 6, '기타', 'etc'
) AS defaults
WHERE NOT EXISTS (SELECT 1 FROM category)
ORDER BY ord;

-- 첫 서비스 가이드 (2026-12-07 공식 고객센터 확인). 서비스 표가 비어 있을 때만 한 번 넣어 관리자 수정·삭제를 덮어쓰지 않는다.
-- 출처: 넷플릭스 help.netflix.com/ko/node/407 · 25097 · 124418, 티빙 www.tving.com/qna/f390.do,
--       멜론 faqs2.melon.com FAQ QUES20140619000019 · 000020 · 000023
INSERT INTO subscription (category_id, name, slug, brand_color, refund_info, verified_at, source, channels, difficulty, official_cancel_url, estimated_minutes, caution)
SELECT c.id, s.name, s.slug, s.brand_color, s.refund_info, '2026-12-07', 'ADMIN', s.channels, s.difficulty, s.official_cancel_url, s.estimated_minutes, s.caution
FROM (
    SELECT 'ott' AS category_slug, '넷플릭스' AS name, 'netflix' AS slug, '#E50914' AS brand_color,
           '해지해도 현재 결제 주기가 끝날 때까지 이용할 수 있고, 그 뒤로는 요금이 청구되지 않아요.' AS refund_info,
           'WEB' AS channels, 'EASY' AS difficulty, 'https://www.netflix.com/cancelplan' AS official_cancel_url, 3 AS estimated_minutes,
           'Apple 등 넷플릭스가 아닌 곳에서 결제했다면 결제한 곳의 구독 관리에서 해지해야 해요.' AS caution
    UNION ALL SELECT 'ott', '티빙', 'tving', '#FF153C',
           '구매 후 7일 이내이고 시청·다운로드 이력이 없으면 고객센터에서 철회할 수 있어요. 7일이 지났거나 이용했다면 이용 일수와 수수료를 뺀 금액만 환불돼요.',
           'APP,WEB', 'NORMAL', NULL, 5,
           '결제 예정일 24시간 전까지 해지해야 다음 결제를 막을 수 있어요. 휴대폰 결제 취소는 결제한 달 말일까지만 가능해요.'
    UNION ALL SELECT 'music', '멜론', 'melon', '#00CD3C',
           '정기결제해지는 결제예정일까지 이용하고 끝나요. 중도해지는 즉시 이용이 중단되고 이용한 요금을 뺀 금액을 환불받아요.',
           'APP,WEB', 'NORMAL', NULL, 5,
           '무제한 다운로드가 포함된 이용권은 중도해지가 되지 않아요. 해지·변경은 PC 웹과 안드로이드 앱에서 할 수 있어요.'
) AS s
JOIN category c ON c.slug = s.category_slug
WHERE NOT EXISTS (SELECT 1 FROM subscription);

-- 위 가이드의 해지 단계. 단계 표가 비어 있을 때만 넣는다. 화면 속 버튼 위치는 확인되지 않아 middle로 둔다.
INSERT INTO guide_step (subscription_id, step_order, screen_name, target_label, position, description)
SELECT sub.id, st.step_order, st.screen_name, st.target_label, 'middle', st.description
FROM (
    SELECT 'netflix' AS slug, 1 AS step_order, '멤버십 관리' AS screen_name, '해지' AS target_label,
           'netflix.com/cancelplan에 로그인한 뒤 해지를 눌러요.' AS description
    UNION ALL SELECT 'netflix', 2, '해지', '해지 완료', '해지 완료를 누르면 등록된 이메일로 확인 메일이 와요.'
    UNION ALL SELECT 'tving', 1, '홈', 'MY', 'MY 화면으로 이동해요.'
    UNION ALL SELECT 'tving', 2, 'MY', '이용권', '구독 중인 이용권을 확인해요.'
    UNION ALL SELECT 'tving', 3, '이용권', '정기결제 해지', '정기결제 해지를 누르고 안내에 따라 완료해요.'
    UNION ALL SELECT 'melon', 1, '홈', '내정보', '내정보로 이동해요.'
    UNION ALL SELECT 'melon', 2, '내정보', '이용권/쿠폰/캐시', '이용권/쿠폰/캐시를 눌러요.'
    UNION ALL SELECT 'melon', 3, '이용권/쿠폰/캐시', '변경/해지', '변경/해지에서 정기결제해지나 중도해지를 골라요. PC 웹은 이용권 해지신청 메뉴예요.'
) AS st
JOIN subscription sub ON sub.slug = st.slug
WHERE NOT EXISTS (SELECT 1 FROM guide_step);

-- 검색 별칭 종류 칸을 문자 칸으로 맞춘다 (이슈 #79). MySQL에서 Hibernate가 enum 칸을 enum('SERVICE_NAME',…)으로 만들었다면
-- 새 종류(COMPANY 운영사)를 저장할 수 없으므로 VARCHAR로 바꾼다. 이미 VARCHAR면 바뀌는 것이 없다.
ALTER TABLE service_search_alias MODIFY COLUMN type VARCHAR(20) NOT NULL;

-- AI 단계 JSON에 단계마다 그림 명세가 붙어 5000자를 넘을 수 있으므로 큰 글 칸으로 바꾼다 (이슈 #93). 이미 바꿨으면 바뀌는 것이 없다.
ALTER TABLE submission MODIFY COLUMN ai_steps_json MEDIUMTEXT;
ALTER TABLE payment_guide MODIFY COLUMN illustration_json MEDIUMTEXT;

-- 제보 캡처 개인정보 자동 가리기 (이슈 #99). 칸은 Hibernate가 더하고, 기존 캡처의 빈 상태는 "가리기 전"으로 채운다.
-- 채운 뒤에는 바뀌는 것이 없다.
UPDATE submission_screenshot SET mask_status = 'PENDING' WHERE mask_status IS NULL;

-- 제보 캡처 개인정보 자동 가리기 (이슈 #99). 칸은 Hibernate가 더하고, 기존 캡처의 빈 상태는 "가리기 전"으로 채운다.
-- 채운 뒤에는 바뀌는 것이 없다.
UPDATE submission_screenshot SET mask_status = 'PENDING' WHERE mask_status IS NULL;

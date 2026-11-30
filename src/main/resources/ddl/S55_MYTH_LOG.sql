-- [2026-12-01] "이번 맵에 본인이 캔 별빛석/달빛석 위치, 각종 신화 아이템도 -- 맵 초기화 때 같이 초기화" (📜 최근 기록 창 맨 아래)
-- 별빛석/달빛석 자리는 캔 칸 기록(TBOT_S5_MINE_DUG, ORE_GRADE 6 / 20)에서 읽고, 신화 장비는 이 표에 한 줄씩 넣는다.
-- 맵 리셋(S55MineServiceImpl.startMineReset) 때 캔 칸 기록과 함께 모두 지운다. 신화 장비만이라 줄 수는 아주 적다.
CREATE TABLE TBOT_S55_MYTH_LOG (
    USER_NAME   VARCHAR2(100)   NOT NULL,
    AT_MS       NUMBER(15)      NOT NULL,
    ITEM_NAME   NVARCHAR2(100)  NOT NULL,
    SRC         NVARCHAR2(100),
    CREATED_AT  DATE            DEFAULT SYSDATE NOT NULL
);
CREATE INDEX IX_S55_MYTH_LOG_USER ON TBOT_S55_MYTH_LOG (USER_NAME, AT_MS);

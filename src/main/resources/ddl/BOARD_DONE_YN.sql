-- [2026-12-24] Free board (TCOMMENT) / share board (TSHAREBOARD): "done" mark by a logged-in user.
-- Done posts show a green check before the title in the list. DONE_ID = who marked it, DONE_DATE = when.
ALTER TABLE TCOMMENT ADD (DONE_YN CHAR(1) DEFAULT 'N', DONE_ID VARCHAR2(100), DONE_DATE DATE);
ALTER TABLE TSHAREBOARD ADD (DONE_YN CHAR(1) DEFAULT 'N', DONE_ID VARCHAR2(100), DONE_DATE DATE);

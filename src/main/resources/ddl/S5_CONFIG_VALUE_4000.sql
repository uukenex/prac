-- [2026-12-24] ORA-12899: TBOT_S5_CONFIG.CONFIG_VALUE (VARCHAR2(200 BYTE)) overflow.
-- MINE_RUIN_SP (special desert ruins: id,map,x,y,until,finder,entrants) holds Korean user names
-- (2 bytes each in KO16MSWIN949) and grew past 200 bytes (actual 285) as people entered.
-- Widen the column; existing values are kept. Applied to live DB on 2026-12-24.
ALTER TABLE TBOT_S5_CONFIG MODIFY (CONFIG_VALUE VARCHAR2(4000));

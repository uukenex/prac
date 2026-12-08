package my.prac.core.prjbot.dao;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

@Repository("core.prjbot.BotS5DAO")
public interface BotS5DAO {

    // ── 유저 진행 상태 ──
    HashMap<String, Object> selectUserProgress(@Param("userName") String userName);
    int insertUserProgress(HashMap<String, Object> map);
    int updateUserProgress(HashMap<String, Object> map);
    int deleteJunkZeroFloorUsers();
    /** [2026-09-22] /tower-battle-log 페이지 유저 콤보박스용(전체 S5 유저 목록). */
    List<String> selectAllS5UserNames();
    /** [2026-09-30] 밸런스 통계 페이지용 전투 결과 로그. */
    int insertBattleStat(HashMap<String, Object> map);
    /** [2026-09-30] 시즌5 전용 카카오 로그인 회원(키값+닉네임만) upsert. */
    int upsertKakaoMember(HashMap<String, Object> map);
    /** [2026-10-28] 카카오 로그인 오래 기억하기(쿠키 해시 -> 카카오 회원). */
    int insertKakaoRemember(@Param("tokenHash") String tokenHash, @Param("kakaoId") String kakaoId, @Param("days") int days);
    HashMap<String, Object> selectKakaoRemember(@Param("tokenHash") String tokenHash);

    /** [2026-11-03] 시즌 5.5 웹앱 -- 카카오 계정에 연결된 게임 캐릭터(없으면 null). */
    String selectS55Link(@Param("kakaoId") String kakaoId);

    int upsertS55Link(@Param("kakaoId") String kakaoId, @Param("userName") String userName);

    /** 이 이름에 연결된 카카오 계정(없으면 null). */
    String selectS55LinkByUser(@Param("userName") String userName);

    /** [2026-11-04] 관리자 폰 푸시 구독(S55AdminPush). */
    int upsertS55PushSub(@Param("endpoint") String endpoint, @Param("kakaoId") String kakaoId, @Param("userName") String userName);

    java.util.List<String> selectS55PushSubs();

    int deleteS55PushSub(@Param("endpoint") String endpoint);
    int touchKakaoRemember(@Param("tokenHash") String tokenHash, @Param("days") int days);
    int deleteKakaoRemember(@Param("tokenHash") String tokenHash);
    int deleteExpiredKakaoRemember();

    // ── 층 보드 ──
    HashMap<String, Object> selectFloorInfo(@Param("floor") int floor);
    List<HashMap<String, Object>> selectTileMaster(@Param("floor") int floor);

    // ── 유저별 보드(마을 갔다오면 재생성) ──
    List<HashMap<String, Object>> selectUserTileMaster(@Param("userName") String userName, @Param("floor") int floor);
    int insertUserTileMasterBatch(Map<String, Object> params);
    int deleteUserTileMaster(@Param("userName") String userName, @Param("floor") int floor);

    HashMap<String, Object> selectUserFloorProgress(@Param("userName") String userName, @Param("floor") int floor);
    int upsertUserFloorProgress(HashMap<String, Object> map);
    int deleteUserFloorProgress(@Param("userName") String userName, @Param("floor") int floor);
    // [2026-09-15 신설] 81층+ 계단 게이트 -- 이 층의 중간보스를 처치했다는 기록.
    int markFloorMidbossKilled(@Param("userName") String userName, @Param("floor") int floor);

    // ── 칸 발견(방문) 기록 ──
    int insertTileVisit(@Param("userName") String userName, @Param("floor") int floor, @Param("tileNo") int tileNo);
    int countTileVisits(@Param("userName") String userName, @Param("floor") int floor);
    int selectTileVisitCount(@Param("userName") String userName, @Param("floor") int floor, @Param("tileNo") int tileNo);
    int deleteTileVisits(@Param("userName") String userName, @Param("floor") int floor);
    List<HashMap<String, Object>> selectVisitedTileNos(@Param("userName") String userName, @Param("floor") int floor);
    int upsertUserFloorBest(HashMap<String, Object> map);
    HashMap<String, Object> selectUserFloorBest(@Param("userName") String userName, @Param("floor") int floor);
    // "51층부터 워프포인트(특수칸)" 요청 -- 마을 복귀로 보드가 리셋돼도 이 값만큼은 탐사 칸수를
    // 되살려준다(TBOT_S5_USER_FLOOR_BEST에 컬럼 추가, 최고치만 갱신되도록 GREATEST).
    int upsertFloorCheckpoint(HashMap<String, Object> map);
    // 웹 SPA 층이동 탑 그림에서 "탐사완료" 표시용 -- 한 구간(10개 층) 전체를 한 번에 조회
    List<HashMap<String, Object>> selectUserFloorBestRange(@Param("userName") String userName,
            @Param("floorFrom") int floorFrom, @Param("floorTo") int floorTo);
    int countFullyExploredFloors(@Param("userName") String userName);

    // ── /탑현황 닉네임 검색 (시즌2~4의 selectS4UserSearch와 동일 패턴: 앞부분 일치 LIKE) ──
    List<String> selectS5UserSearch(@Param("param1") String param1);

    // ── 웹 UI: 유저별 지난 메시지(채팅 명령어 요청/응답) 이력 -- 기존 TBOT_WORD_HIS 재사용 ──
    List<HashMap<String, Object>> selectUserRecentMessages(@Param("userName") String userName, @Param("limit") int limit);
    /** [2026-09-30] 시즌5 전용 로그 테이블(TBOT_S5_WORD_HIS) 보관기간 초과분 배치 삭제(삭제 건수 반환). */
    int deleteOldS5WordHis(@Param("keepDays") int keepDays, @Param("batch") int batch);
    /** [2026-09-30] 기존 로그 테이블(TBOT_WORD_HIS) 보관기간 초과분 배치 삭제. */
    int deleteOldWordHis(@Param("keepDays") int keepDays, @Param("batch") int batch);
    /** [2026-09-30] 경매장 시세(T_MARKET_ITEM_PRICE): keepDays일이 지난 날짜의 아이템별 최소가 행/최대가 행만 남기고 삭제. */
    int compactOldMarketPrice(@Param("keepDays") int keepDays);

    // ── 몬스터 ──
    HashMap<String, Object> selectMonster(@Param("blockNo") int blockNo, @Param("bossYn") String bossYn);

    // ── 동료 ──
    List<HashMap<String, Object>> selectUserCompanions(@Param("userName") String userName);
    int countUserCompanions(@Param("userName") String userName);
    int insertCompanion(HashMap<String, Object> map);
    int updateCompanionHp(HashMap<String, Object> map);
    int updateCompanionPartySlot(HashMap<String, Object> map);
    int updateCompanionHidden(HashMap<String, Object> map);

    /** [2026-09-14] 한계돌파(중복 동료를 또 뽑으면 그 동료 개체에 붙는 강화, 최대 6단계) 갱신. */
    int updateCompanionLimitBreak(HashMap<String, Object> map);
    /** [2026-10-20] 성장형 동료 이름/직업 변경, 공통 초상화. */
    int updateCompanionName(@Param("companionId") int companionId, @Param("userName") String userName, @Param("name") String name);
    /** [2026-10-21] 동료 이미지 교체 -- 이 동료만의 이미지(IMAGE_OVERRIDE, 등급 규칙보다 우선). */
    int updateCompanionImageOverride(@Param("companionId") int companionId, @Param("userName") String userName, @Param("imageUrl") String imageUrl);
    int updateCompanionClass(@Param("companionId") int companionId, @Param("userName") String userName, @Param("job") String job);
    /** [2026-10-20] ★7 방출. */
    int deleteCompanion(@Param("companionId") int companionId, @Param("userName") String userName);
    /** [2026-10-20] 직업별 고정 ★7 초상화. */
    String selectStar7Portrait(@Param("job") String job);
    int insertStar7Portrait(@Param("job") String job, @Param("imageUrl") String imageUrl);

    // ── /이미지갱신: IMAGE_URL이 없는 동료를 서버 커맨드로 나중에 채워넣기 ──
    List<HashMap<String, Object>> selectCompanionsMissingImage(@Param("limit") int limit);
    int updateCompanionImage(HashMap<String, Object> map);
    int countCompanionsMissingImage();

    /** [2026-09-14] 동료 초상화 축소판 캐싱 프록시(/api/tower-avatar)용. */
    String selectCompanionImageUrl(@Param("companionId") int companionId);

    // ── 업적 ──
    List<HashMap<String, Object>> selectAchievementList();
    List<HashMap<String, Object>> selectUserAchievements(@Param("userName") String userName);
    int insertUserAch(HashMap<String, Object> map);

    // ── 특수칸 ──
    HashMap<String, Object> selectUserSpecialVisit(@Param("userName") String userName);
    int upsertSpecialVisitIncrement(@Param("userName") String userName);

    // ── 가챠 마스터 ──
    HashMap<String, Object> selectGacha(@Param("gachaId") int gachaId);
    List<HashMap<String, Object>> selectGachaList(@Param("gachaType") String gachaType, @Param("maxUnlockFloor") int maxUnlockFloor);

    // ── 장비 ──
    List<HashMap<String, Object>> selectUserEquip(@Param("userName") String userName);
    List<HashMap<String, Object>> selectEquipByCompanion(@Param("companionId") int companionId);
    int countUserEquip(@Param("userName") String userName);
    int insertEquip(HashMap<String, Object> map);
    int deleteEquip(@Param("equipId") int equipId);
    /** [2026-10-22] 장비 수량(QTY) -- 같은 종류 미착용 일반 장비 스택에 qty만큼 더한다(excludeId 행 제외). 스택이 없으면 0 반환(호출자가 insertEquip). */
    int addEquipStack(HashMap<String, Object> map);
    /** 미착용 행 equipId에서 n개 뺀다(남는 게 있을 때만, 아니면 0). */
    int decrementEquipQty(@Param("equipId") int equipId, @Param("n") int n);
    /** 미착용 행 equipId의 수량이 정확히 n이면 행을 지운다. */
    int deleteEquipIfQty(@Param("equipId") int equipId, @Param("n") int n);
    /** [2026-10-22] 강화권 */
    int insertEnhanceTicket(@Param("userName") String userName, @Param("level") int level, @Param("legendaryId") Integer legendaryId);
    List<HashMap<String, Object>> selectEnhanceTickets(@Param("userName") String userName);
    int deleteEnhanceTicket(@Param("ticketId") int ticketId, @Param("userName") String userName);
    /** [2026-10-23] 웹 광산 -- 스태미너/캐릭터 위치(맵)/광산상점 PP 보너스(TBOT_S5_MINE_USER), 캔 칸(TBOT_S5_MINE_DUG), 광석 보유(TBOT_S5_USER_ORE). */
    HashMap<String, Object> selectMineUser(@Param("userName") String userName);
    HashMap<String, Object> selectMineUserForUpdate(@Param("userName") String userName);
    /** [2026-10-25] 관리자 광산 캐릭터 현황 -- 광산 유저 전체(최근 활동 순). */
    List<HashMap<String, Object>> selectAllMineUsers();
    int insertMineUserIfAbsent(@Param("userName") String userName, @Param("stamina") int stamina, @Param("atMs") long atMs);
    int updateMineUser(HashMap<String, Object> map);
    int updateMinePos(@Param("userName") String userName, @Param("mapId") String mapId, @Param("x") int x, @Param("y") int y, @Param("atMs") long atMs);
    /** [2026-10-28] 모아 둔 위치 저장 쓰기(S5MinePosBuffer) -- 저장된 위치가 더 오래됐을 때만. */
    int updateMinePosIfNewer(@Param("userName") String userName, @Param("mapId") String mapId, @Param("x") int x, @Param("y") int y, @Param("atMs") long atMs);
    /** [2026-10-24] 광산 전투 레벨/경험치/체력 저장(kills = 이번에 더할 처치 수). */
    int updateMineCombat(@Param("userName") String userName, @Param("lv") int lv, @Param("exp") long exp, @Param("hp") int hp,
            @Param("hpAt") long hpAt, @Param("kills") int kills);
    /** [2026-11-20] 채광/낚시 경험치 -- 레벨/경험치만(체력은 그대로). */
    int updateMineLvExp(@Param("userName") String userName, @Param("lv") int lv, @Param("exp") long exp);
    int addMinePpBonus(@Param("userName") String userName, @Param("add") double add);
    int countMineDug(@Param("userName") String userName, @Param("mapId") String mapId, @Param("cell") int cell);
    int insertMineDug(@Param("userName") String userName, @Param("mapId") String mapId, @Param("cell") int cell, @Param("grade") int grade, @Param("atMs") long atMs);
    List<HashMap<String, Object>> selectMineDugCells(@Param("userName") String userName, @Param("mapId") String mapId);
    List<HashMap<String, Object>> selectMineDugRecent(@Param("userName") String userName, @Param("limit") int limit);
    int takeUserOre(@Param("userName") String userName, @Param("oreCode") String oreCode, @Param("qty") int qty);
    /** [2026-10-23] 광산 아이템(광부 투구 단계, 용왕반지 등) -- TBOT_S5_MINE_ITEM. */
    // [2026-10-23] 곡괭이 강화(최대/현재 내구도 함께 증가), 2일 주기 맵 리셋(캔 칸 전부 삭제, 모든 유저 위치를 평원 마을로), 설정값 읽기/쓰기
    int addMinePickMax(@Param("userName") String userName, @Param("gain") int gain);
    /** [2026-10-24] 매일 0시 모든 유저 곡괭이 내구도 가득. */
    int refillAllMinePick();
    /** [2026-10-28] 다운스케일 1회 -- 레벨 안 경험치를 1.12^(L-1) / 1.32^(L-1) 비율로. */
    int rescaleMineExp();
    int migrateMineRebirth(); // [2026-11-27] 환생 축약 1회 변환
    /** [2026-10-28] 곡괭이 현재 내구도만(구리 납품 보상). */
    int setMinePickDur(@Param("userName") String userName, @Param("dur") int dur);
    /** [2026-10-28] 광산 소식(TBOT_S5_NOTICE NOTICE_ID 2) -- APP_VERSION = 소식 번호, NOTICE_TEXT = 글(NCLOB). */
    HashMap<String, Object> selectMineNotice();
    int upsertMineNotice(HashMap<String, Object> map);
    int deleteAllMineDug();
    int resetAllMinePos();
    String selectConfigValue(@Param("key") String key);
    int upsertConfigValue(@Param("key") String key, @Param("value") String value, @Param("memo") String memo);
    List<HashMap<String, Object>> selectMineItems(@Param("userName") String userName);
    /** [2026-11-18] 전투 턴 -- 유저 행을 잠근 뒤 용병 기록(MERC*, 후보 MERCOF 제외)만 캐시 없이 다시 읽는다. */
    List<HashMap<String, Object>> selectMineMercRows(@Param("userName") String userName);
    /** [2026-11-17] 월드보스 게시판 -- 여러 유저의 특정 아이템 줄(USER_NAME, ITEM_CODE, ITEM_LEVEL). */
    List<HashMap<String, Object>> selectMineItemsByCodes(@Param("codes") List<String> codes);
    int upsertMineItem(@Param("userName") String userName, @Param("itemCode") String itemCode, @Param("level") int level);
    /** [2026-11-18] 아이템 값에 더하기(용병 경험치 -- 메모리에 모은 만큼, 겹쳐 써도 덮어쓰지 않게). */
    int addMineItemLevel(@Param("userName") String userName, @Param("itemCode") String itemCode, @Param("delta") int delta);
    List<HashMap<String, Object>> selectUserOres(@Param("userName") String userName);
    int addUserOre(@Param("userName") String userName, @Param("oreCode") String oreCode, @Param("qty") int qty);
    /** [2026-10-08] 전설장비 강화 수치/연속 실패 횟수 저장. */
    int updateEquipEnhance(@Param("equipId") int equipId, @Param("level") int level, @Param("pity") int pity);
    int updateEquipEquippedCompanion(HashMap<String, Object> map);
    List<HashMap<String, Object>> selectSameEquipForSynthesis(@Param("userName") String userName,
            @Param("clazz") String clazz, @Param("part") String part, @Param("grade") int grade);

    // ── 전설장비(★7) ──
    List<HashMap<String, Object>> selectLegendaryMasterList();
    HashMap<String, Object> selectLegendaryMaster(@Param("legendaryId") int legendaryId);
    /** [2026-10-08] 도감(아이템) -- 전설장비 목록과 보유 인원/개수/최고 강화. */
    List<HashMap<String, Object>> selectLegendaryCodex();
    /** [2026-10-08] 학자의 토시(SKILL_RATE_MULT)를 착용한 동료(CID)와 배율(MULT_PCT, 150 = 1.5배). */
    List<HashMap<String, Object>> selectSkillRateMults(@Param("userName") String userName);

    // ── 스탯 구매 ──
    HashMap<String, Object> selectUserStat(@Param("userName") String userName);
    int upsertUserStat(HashMap<String, Object> map);

    // ── 자동사냥 ──
    HashMap<String, Object> selectAutoHuntLog(@Param("userName") String userName);
    int upsertAutoHuntLog(HashMap<String, Object> map);

    // ── 서버 설정값(config) ──
    List<HashMap<String, Object>> selectAllConfig();

    // ── 밸런스 V2(2026-09-21 선형 재설계, TBOT_S5_MONSTER_INFO 등 구 테이블 대체용 오버레이 데이터) ──
    List<HashMap<String, Object>> selectMonsterInfoV2List();
    List<HashMap<String, Object>> selectGradeBaseV2List();
    List<HashMap<String, Object>> selectEquipBonusV2List();
    List<HashMap<String, Object>> selectLimitBreakV2List();

    // ── 웹 SPA 업데이트 공지/새로고침 유도 ──
    HashMap<String, Object> selectNotice();
    void updateNotice(HashMap<String, Object> map);

    // ── 유저별 공지 "다시 보지 않기"(2026-09-08) ──
    String selectNoticeSeenVersion(@Param("userName") String userName);
    void updateNoticeSeenVersion(HashMap<String, Object> map);

    // ── /이벤트지급(관리자 전용): 전체 유저에게 등급별 동료뽑기권 일괄 지급, 영향받은 행 수 반환 ──
    int bulkGrantTierCompanionVoucher(@Param("tier") int tier, @Param("qty") int qty, @Param("days") int days);

    // ── /이벤트지급(관리자 전용): 전체 유저에게 범용 장비뽑기권 일괄 지급(레거시, 등급 지정 없을 때 폴백용) ──
    int bulkGrantEquipVoucher(@Param("qty") int qty);

    // ── /이벤트지급(관리자 전용): 전체 유저에게 특정 등급(1~4) 장비뽑기권만 일괄 지급 ──
    int bulkGrantTierEquipVoucher(@Param("tier") int tier, @Param("qty") int qty, @Param("days") int days);

    // [2026-09-15] /이벤트지급(관리자 전용): 전체 유저에게 특정 등급(1~4) 악세서리뽑기권만 일괄 지급
    int bulkGrantTierAccessoryVoucher(@Param("tier") int tier, @Param("qty") int qty, @Param("days") int days);

    // ── /탑랭킹: 서버 전체 최고기록(익명 집계) — 누가 세운 기록인지는 노출하지 않고 수치만 조회 ──
    int selectMaxFloorReached(@Param("excluded") List<String> excluded);
    int selectMaxTotalKillCount(@Param("excluded") List<String> excluded);
    int selectMaxAchievementCount(@Param("excluded") List<String> excluded);
    int selectMaxFullyExploredCount(@Param("excluded") List<String> excluded);
    int selectMaxCompanionCount(@Param("excluded") List<String> excluded);
    int selectMaxCompanionGrade(@Param("excluded") List<String> excluded);
    int selectMaxCompanionGradeCount(@Param("excluded") List<String> excluded);
    int selectMaxEquipCount(@Param("excluded") List<String> excluded);
    int selectMaxEquipGrade(@Param("excluded") List<String> excluded);
    int selectMaxEquipGradeCount(@Param("excluded") List<String> excluded);
    // [2026-09-15] 악세서리(목걸이/반지/팔찌) 전용 랭킹 통계.
    int selectMaxAccessoryCount(@Param("excluded") List<String> excluded);
    int selectMaxAccessoryGrade(@Param("excluded") List<String> excluded);
    int selectMaxAccessoryGradeCount(@Param("excluded") List<String> excluded);
    int countUserAccessory(@Param("userName") String userName);
    List<HashMap<String, Object>> selectAllUserPp(@Param("excluded") List<String> excluded);
    HashMap<String, Object> selectChannelUsageStats();

    /** countColumn/usedFlagColumn은 BotS5ServiceImpl.bumpActivityStat()의 고정 화이트리스트에서만 온다. */
    void bumpActivityStat(@Param("userName") String userName, @Param("countColumn") String countColumn,
            @Param("usedFlagColumn") String usedFlagColumn);

    /** 주사위 눈(1~20) 전역 통계 1증가. face는 항상 서버에서 RND로 만든 값이라 안전. */
    void bumpDiceFaceStat(@Param("face") int face);
    /** [2026-10-21 성능] 위 +1 통계 쓰기들의 +N 버전 -- 메모리에 모았다가 한꺼번에 반영(BotS5Service.flushStatBuffers). */
    void bumpDiceFaceStatBy(@Param("face") int face, @Param("n") int n);
    void bumpActivityStatBy(@Param("userName") String userName, @Param("countColumn") String countColumn,
                            @Param("usedFlagColumn") String usedFlagColumn, @Param("n") int n);
    void bumpActivityHourlyBy(@Param("statType") String statType, @Param("channel") String channel, @Param("n") int n);

    /** /탑통계 시간대별(1시간/24시간/오늘) 집계용 현재 시(hour) 버킷 1증가. statType/channel은
     *  BotS5ServiceImpl.bumpActivityStat()의 고정 화이트리스트에서만 온다. */
    void bumpActivityHourly(@Param("statType") String statType, @Param("channel") String channel);

    /** [{STAT_TYPE, CHANNEL, HOUR1, HOUR24, TODAY}, ...] -- /탑통계 시간대별 집계. */
    List<HashMap<String, Object>> selectActivityHourly();

    /** [{FACE_VALUE, ROLL_COUNT}, ...] FACE_VALUE 오름차순. */
    List<HashMap<String, Object>> selectDiceFaceStats();

    // [2026-11-18] 광산 바다 낚시(TBOT_S55_FISH_* -- 시즌4 낚시 테이블을 CTAS로 복사해 따로 쓴다, ddl/S55_FISH.sql)
    HashMap<String, Object> selectS55FishEquip(@Param("userName") String userName);
    List<HashMap<String, Object>> selectS55FishByGrade(@Param("grade") int grade);
    /** [2026-11-19] 인벤토리 낚시 탭 -- 물고기 도감 전부 / 내가 낚은 물고기(수) */
    List<HashMap<String, Object>> selectS55FishAll();
    List<HashMap<String, Object>> selectS55FishInvOf(@Param("userName") String userName);
    int upsertS55FishInv(@Param("userName") String userName, @Param("fishId") int fishId);
    int takeS55FishInv(@Param("userName") String userName, @Param("fishId") int fishId, @Param("qty") int qty); // [2026-12-08] 물고기 요리 -- 모자라면 0
    /** [2026-11-23] 윤슬항 낚시 용품 상인 -- 낚싯대/찌 등급(줄이 없으면 만든다). */
    int mergeS55FishEquip(@Param("userName") String userName, @Param("rod") int rod, @Param("bob") int bob);
    // [2026-11-18] 워프 포인트 내구도(TBOT_S55_WP_DUR, ddl/S55_WP_DUR.sql)
    List<HashMap<String, Object>> selectS55WpDur();
    /** [2026-11-20] DB 우편(TBOT_S55_MAIL) -- 배포 없이 우편을 보낸다. */
    List<HashMap<String, Object>> selectS55Mails();
    int insertS55Mail(@Param("mailId") String mailId, @Param("title") String title, @Param("body") String body, @Param("items") String items, @Param("recipient") String recipient); // [2026-11-27] 월드보스 보상 우편
    int deleteS55Mail(@Param("mailId") String mailId, @Param("recipient") String recipient); // [2026-11-27] 받으면 지운다(한 번만)
    int deleteS55MailExpired(); // [2026-12-08] 3일 지난 우편
    int mergeS55WpDur(@Param("wpId") String wpId, @Param("dur") int dur);
    int deleteOldS55FishLog(@Param("keepDays") int keepDays, @Param("batch") int batch); // [2026-11-18] DB 점검 5번
    /** [2026-12-01] 이번 맵 귀한 기록 -- 내가 캔 별빛석/달빛석 자리, 얻은 신화 장비(맵 리셋 때 비움). */
    List<HashMap<String, Object>> selectMineDugRare(@Param("userName") String userName);
    int insertS55MythLog(@Param("userName") String userName, @Param("atMs") long atMs, @Param("itemName") String itemName, @Param("src") String src);
    List<HashMap<String, Object>> selectS55MythLog(@Param("userName") String userName);
    int deleteAllS55MythLog();
    int insertS55FishLog(@Param("userName") String userName, @Param("fishId") int fishId, @Param("mapId") String mapId);
}

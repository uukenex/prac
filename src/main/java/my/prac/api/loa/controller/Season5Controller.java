package my.prac.api.loa.controller;

import java.util.HashMap;
import java.util.Objects;

import javax.annotation.Resource;

import org.springframework.stereotype.Controller;

import my.prac.core.prjbot.service.BotS5Service;

/**
 * [시즌5] 탑 등반 컨트롤러
 *
 * 명령어:
 *   /주사위, /ㅈㅅㅇ  — 이동(비전투) 또는 공격(전투 중)
 *   /층변경 N         — 같은 10층 구간 내 이동 (예: 33층에서 /층변경 9 → 39층)
 *   /계단내려가기      — 100층 이하는 마을에서만, 바로 아래 10층 구간 마을로 이동 (예: 20층 마을 → 10층 마을) / 101층+는 계단 구역 어디서든 그 구간 100층 마을로 이동 (별칭: /탑내려가기, /계단다운, /탑다운)
 *   /탑올라가기        — 마을에서만 사용, 이 구간 보스를 이미 처치했으면 바로 위 10층 구간 마을로 이동 (예: 10층 마을 → 20층 마을) (별칭: /탑업)
 *   /층내려가기        — 같은 구간 안에서 바로 아래 한 층으로 이동 (예: 28층 → 27층) (별칭: /층다운)
 *   /파티편성 [N]     — 동료 목록 조회 / N번째 동료 파티 편성·해제 (별칭: /탑편성, /탑동료, /탑파티, /ㅌㅍㅅ, /ㅌㄷㄹ, /ㅌㅍㅌ)
 *   /탑현황 [닉네임]   — 현재 층/PP/상태 조회. 닉네임을 붙이면 다른 유저 조회(부분 입력 시 앞부분 일치 검색) (별칭: /탑정보, /ㅌㅎㅎ, /ㅌㅈㅂ)
 *   /탑도움말, /탑명령어 — 웹(SPA) 탭 기능을 포함한 전체 명령어 안내
 *   /탑업적 [닉네임]   — 달성한 업적 이름만 조회. 닉네임을 붙이면 다른 유저 조회(부분 입력 시 앞부분 일치 검색) (별칭: /ㅌㅇㅂ, /ㅌㅇㅈ)
 *   /동료뽑기N [10]   — N번 계약서로 동료 뽑기(뒤에 10을 붙이면 10연속), 번호는 SPA 상점 탭에서 확인. /동료뽑기(번호 생략)는 1번
 *   /장비뽑기N [10]   — N번 보물상자로 장비 뽑기(뒤에 10을 붙이면 10연속). /장비뽑기(번호 생략)는 1번
 *   /주사위구매 [N]   — 주사위 등급 확인 / 장착
 *   /주사위강화 [구매] — 30/50/60/70/80/90층 마을 도착 보상(최소 눈금 +N, 최대 6단계) 현황/구매
 *   /마이너스주사위 [구매] — 위와 동일 상점, 반대 방향(최소 눈금 -N, 탐사 정밀 이동용) 현황/구매
 *   /스탯구매 [종류]  — 스탯 구매 현황 / 강화(공격력 | 최소공격력 | 체력)
 *   /장비목록         — 보유 장비 조회
 *   /장비장착 N [M]   — N번째 미착용 장비를 M번째(생략 시 자동) 파티원에 장착
 *   /장비합성 N       — N번째 장비 포함 동일 장비 3개를 상위 등급으로 합성
 *   /장비해제 M       — M번째 파티원이 착용 중인 장비 전부 해제 (별칭: /탑해제, /ㅈㅂㅎㅈ, /ㅌㅎㅈ)
 *   /탑랭킹           — 서버 전체 최고기록(익명 집계, 누가 세웠는지는 비공개) (별칭: /ㅌㄹㅋ)
 *   /탑통계 (관리자 전용, 미공개) — 웹/카톡 채널별 이용자 수(대략치)
 *   /로그 (관리자 전용, 미공개) — 유저별 전투/웹 로그 뷰어 페이지 링크(/loa/tower-battle-log)
 *
 * 설계서: src/main/resources/ddl/S5_TOWER_DESIGN.md
 */
@Controller
public class Season5Controller {

    @Resource(name = "core.prjbot.BotS5Service")
    BotS5Service s5Service;

    private String userNameOf(HashMap<String, Object> map) {
        return map.get("userName").toString();
    }

    private String param1Of(HashMap<String, Object> map) {
        return Objects.toString(map.get("param1"), "").trim();
    }

    private String param2Of(HashMap<String, Object> map) {
        return Objects.toString(map.get("param2"), "").trim();
    }

    public String rollDice(HashMap<String, Object> map) {
        String userName = userNameOf(map);
        // [2026-10-22] 연타 대응 -- 쿨타임이면 DB/트랜잭션 없이 바로 거절(메모리 판정)
        String fastCooldown = s5Service.diceCooldownFast(userName);
        String result = fastCooldown != null ? fastCooldown : s5Service.rollDice(userName, "CHAT");
        // /탑통계용 활동 카운터(웹 쪽은 Season5ViewController.apiTowerAction에서 동일하게 적재)
        s5Service.bumpActivityStat(userName, "DICE_CHAT");
        if (result != null && result.contains("파티 전멸")) {
            s5Service.bumpActivityStat(userName, "WIPE_CHAT");
        }
        return result;
    }

    public String changeFloor(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) {
            return "사용법: /층변경 0~9 (예: /층변경 9 → 같은 구간 보스층으로 이동)";
        }
        try {
            return s5Service.changeFloor(userNameOf(map), Integer.parseInt(param1));
        } catch (NumberFormatException e) {
            return "층변경 값은 0~9 사이의 숫자여야 합니다.";
        }
    }

    public String descendVillage(HashMap<String, Object> map) {
        return s5Service.descendVillage(userNameOf(map));
    }

    public String ascendVillage(HashMap<String, Object> map) {
        return s5Service.ascendVillage(userNameOf(map));
    }

    public String descendFloor(HashMap<String, Object> map) {
        return s5Service.descendFloor(userNameOf(map));
    }

    public String party(HashMap<String, Object> map) {
        String userName = userNameOf(map);
        String param1 = param1Of(map);
        if (param1.isEmpty()) return s5Service.partyList(userName);
        try {
            return s5Service.partyToggle(userName, Integer.parseInt(param1));
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요. 예: /파티편성 1";
        }
    }

    public String hideCompanion(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) return "사용법: /동료가리기 N (N은 /파티편성 목록 번호)";
        try {
            return s5Service.toggleCompanionHidden(userNameOf(map), Integer.parseInt(param1));
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    public String towerStatus(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        return param1.isEmpty() ? s5Service.towerStatus(userNameOf(map)) : s5Service.towerStatus(userNameOf(map), param1);
    }

    public String help(HashMap<String, Object> map) {
        return s5Service.help(userNameOf(map));
    }

    /** [2026-09-22] "/tower-battle-log 페이지에 /로그 입력하면 해당페이지 랜딩하게 해줘" 요청 --
     *  별도 페이지(SPA 밖)라 다른 명령어들처럼 s5Service를 거칠 필요 없이 링크 안내만 하면 됨.
     *  절대경로 고정 이유는 BotS5ServiceImpl.TOWER_VIEW_URL과 동일(채팅앱 링크 인식). */
    public String battleLogLink(HashMap<String, Object> map) {
        return s5Service.battleLogLink(userNameOf(map)); // 관리자 권한 체크는 서비스에서
    }

    /** [2026-10-28] /광산 -- 광산 게임 바로 들어가기 링크(계정이 없으면 지금 이름으로 만든다). */
    public String mineLink(HashMap<String, Object> map) {
        return s5Service.mineLink(userNameOf(map));
    }

    /** [2026-12-07] /광산현황 -- 지금 누가 어디서 무엇과 싸우는지(서버 메모리만 읽는다). */
    public String mineStatus(HashMap<String, Object> map) {
        return s5Service.mineStatusChat();
    }

    /** [2026-12-08] /광산랭킹 -- 접속하지 않은 사람도 포함해 항목별(종합점수 · 레벨 · 공격력 · 체력 · 기술 · 용병 · 처치) 5위까지. */
    public String mineRank(HashMap<String, Object> map) {
        return s5Service.mineRankTopChat();
    }

    /** [2026-11-28] /용병 -- 내 광산 용병 정보. */
    public String mineMerc(HashMap<String, Object> map) {
        return s5Service.mineMercChat(userNameOf(map), param1Of(map)); // [2026-11-28] /용병 이름 -- 다른 사람 것도
    }

    /** /갱신 — 다른 시즌들의 /갱신과 같이 눌리는 공용 명령어에 얹어서 호출됨(LoaChatController 참고) */
    public String refreshConfig() {
        return s5Service.refreshConfig();
    }

    /** /이미지갱신 */
    public String refreshImages() {
        return s5Service.refreshCompanionImages();
    }

    public String achievements(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        return param1.isEmpty() ? s5Service.achievements(userNameOf(map)) : s5Service.achievements(userNameOf(map), param1);
    }

    public String gachaCompanion(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        String userName = userNameOf(map);
        // [정책 변경] 번호를 안 붙이면(bare) 더 이상 대신 뽑아주지 않는다 -- 등급별 안내와
        // 사용법만 보여주고 끝(요청: "번호가 붙어야만 뽑기 가능하도록").
        if (param1.isEmpty()) {
            return s5Service.gachaTierGuide(userName, "COMPANION")
                    + "👉 번호를 붙여써야 뽑기가 진행됩니다. (예: /동료뽑기1)";
        }
        try {
            String result = s5Service.gachaCompanion(userName, Integer.parseInt(param1));
            s5Service.bumpActivityStat(userName, "GACHA_CHAT");
            return result;
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    public String gachaCompanionTen(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) return "사용법: /동료뽑기N 10 (N은 SPA 상점 탭에서 확인)";
        try {
            String userName = userNameOf(map);
            String result = s5Service.gachaCompanionTen(userName, Integer.parseInt(param1));
            s5Service.bumpActivityStat(userName, "GACHA_CHAT");
            return result;
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    public String gachaEquip(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        String userName = userNameOf(map);
        // [정책 변경] 번호를 안 붙이면(bare) 더 이상 대신 뽑아주지 않는다.
        if (param1.isEmpty()) {
            return s5Service.gachaTierGuide(userName, "EQUIP")
                    + "👉 번호를 붙여써야 뽑기가 진행됩니다. (예: /장비뽑기1)";
        }
        try {
            String result = s5Service.gachaEquip(userName, Integer.parseInt(param1));
            s5Service.bumpActivityStat(userName, "GACHA_CHAT");
            return result;
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    public String gachaEquipTen(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) return "사용법: /장비뽑기N 10 (N은 SPA 상점 탭에서 확인)";
        try {
            String userName = userNameOf(map);
            String result = s5Service.gachaEquipTen(userName, Integer.parseInt(param1));
            s5Service.bumpActivityStat(userName, "GACHA_CHAT");
            return result;
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    /** [2026-09-15] /악세뽑기 N — 목걸이/반지/팔찌 전용 뽑기(gachaEquip과 동일 패턴). */
    public String gachaAccessory(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        String userName = userNameOf(map);
        if (param1.isEmpty()) {
            return s5Service.gachaTierGuide(userName, "ACCESSORY")
                    + "👉 번호를 붙여써야 뽑기가 진행됩니다. (예: /악세뽑기1)";
        }
        try {
            String result = s5Service.gachaAccessory(userName, Integer.parseInt(param1));
            s5Service.bumpActivityStat(userName, "GACHA_CHAT");
            return result;
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    public String gachaAccessoryTen(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) return "사용법: /악세뽑기N 10 (N은 SPA 상점 탭에서 확인)";
        try {
            String userName = userNameOf(map);
            String result = s5Service.gachaAccessoryTen(userName, Integer.parseInt(param1));
            s5Service.bumpActivityStat(userName, "GACHA_CHAT");
            return result;
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    public String diceShop(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        String userName = userNameOf(map);
        if (param1.isEmpty()) return s5Service.diceShop(userName, null);
        try {
            return s5Service.diceShop(userName, Integer.parseInt(param1));
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    /** /주사위강화 [구매] — 인자 없으면 현재 단계/다음 비용 안내, 아무 인자나 있으면 다음 단계 구매 시도. */
    public String diceBonusShop(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        String userName = userNameOf(map);
        return param1.isEmpty() ? s5Service.diceEnhanceStatus(userName) : s5Service.buyDiceBonus(userName);
    }

    /** /마이너스주사위 [구매] — diceBonusShop과 동일 패턴, 반대 방향(최소치 하강) 단계 구매. */
    public String diceMalusShop(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        String userName = userNameOf(map);
        return param1.isEmpty() ? s5Service.diceEnhanceStatus(userName) : s5Service.buyDiceMalus(userName);
    }

    public String statShop(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        return s5Service.statShop(userNameOf(map), param1.isEmpty() ? null : param1);
    }

    public String equipList(HashMap<String, Object> map) {
        return s5Service.equipList(userNameOf(map));
    }

    public String equipWear(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        String param2 = param2Of(map);
        if (param1.isEmpty()) return s5Service.equipWearUsage(userNameOf(map));
        try {
            int equipIdx = Integer.parseInt(param1);
            Integer companionIdx = param2.isEmpty() ? null : Integer.parseInt(param2);
            return s5Service.equipWear(userNameOf(map), equipIdx, companionIdx);
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    public String equipSynthesis(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) return "사용법: /장비합성 N (N=미착용 장비 번호)";
        try {
            return s5Service.equipSynthesis(userNameOf(map), Integer.parseInt(param1));
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    /** [2026-09-12] /장비일괄합성 -- 인자 없이, 합성 가능한 조합을 한 번에 전부 처리. */
    public String equipSynthesisAll(HashMap<String, Object> map) {
        return s5Service.equipSynthesisAll(userNameOf(map));
    }

    /** [2026-09-18] /전설제작 N -- 전설의조각 10개 소모, N번 전설장비 제작 시도(성공률 30%).
     *  [2026-09-21] 결과 랜덤에서 "대상 지정, 성공확률만 랜덤"으로 변경되며 N(legendaryId) 필수. */
    public String craftLegendary(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) return "사용법: /전설제작 N (N=전설장비 번호, 상점 탭에서 확인)";
        try {
            return s5Service.craftLegendary(userNameOf(map), Integer.parseInt(param1));
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    /** [2026-09-21] /전설분해 N -- 미착용 ★7 전설장비 N번을 분해해서 조각 9개로 환급. */
    public String disenchantLegendary(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) return "사용법: /전설분해 N (N=미착용 장비 번호)";
        try {
            return s5Service.disenchantLegendary(userNameOf(map), Integer.parseInt(param1));
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    /** [2026-10-08] /전설강화 [N] -- 인자 없으면 내 전설장비 목록, 번호를 주면 그 장비 강화 시도(성공 시 +1, 실패해도 수치 유지). */
    public String enhanceLegendary(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) return s5Service.enhanceLegendaryList(userNameOf(map));
        try {
            return s5Service.enhanceLegendaryByNo(userNameOf(map), Integer.parseInt(param1));
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    /** [2026-10-23] /장비분해 N [개수] -- ★1~★6 일반 장비/악세 분해(확률로 전설의조각). */
    public String dismantleEquip(HashMap<String, Object> map) {
        String p1 = param1Of(map);
        String p2 = param2Of(map);
        if (p1.isEmpty()) return "사용법: /장비분해 N [개수] (N=/장비목록 [미착용] 번호, 개수 생략 시 1개, ★6 이하만, 개당 확률로 전설의조각: ★6 10% · ★5 1% · ★4 0.3% · 그 이하 0.1%)";
        try {
            return s5Service.dismantleEquipByIdx(userNameOf(map), Integer.parseInt(p1), p2.isEmpty() ? 1 : Integer.parseInt(p2));
        } catch (NumberFormatException e) {
            return "번호/개수는 숫자로 입력해주세요. (예: /장비분해 3 10)";
        }
    }

    /** [2026-10-22] /패치확인 -- 전투 영향 패치 내용을 확인해야 다시 주사위를 굴릴 수 있다. */
    public String patchAck(HashMap<String, Object> map) {
        return s5Service.ackPatch(userNameOf(map));
    }

    /** [2026-10-22] /강화권 [권번호 장비번호] -- 인자 없으면 목록, 두 번호를 주면 그 전설장비에 강화권 사용. */
    public String enhanceTicket(HashMap<String, Object> map) {
        String p1 = param1Of(map);
        String p2 = String.valueOf(map.get("param2") == null ? "" : map.get("param2")).trim();
        if (p1.isEmpty() || p2.isEmpty()) return s5Service.enhanceTicketText(userNameOf(map));
        try {
            return s5Service.useEnhanceTicketByNo(userNameOf(map), Integer.parseInt(p1), Integer.parseInt(p2));
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요. (예: /강화권 1 2)";
        }
    }

    /** [2026-10-20] /성장 -- 성장형 동료 현황. */
    public String growth(HashMap<String, Object> map) {
        return s5Service.growthInfoText(userNameOf(map));
    }

    /** [2026-10-20] /성장이름 새이름 -- 이름에 공백이 있어도 되도록 param1, param2를 이어 붙인다. */
    public String growthRename(HashMap<String, Object> map) {
        String n1 = param1Of(map);
        String n2 = String.valueOf(map.get("param2") == null ? "" : map.get("param2")).trim();
        return s5Service.growthRename(userNameOf(map), (n1 + " " + n2).trim());
    }

    /** [2026-10-20] /성장직업 직업 -- 성장형 동료 직업 변경. */
    public String growthJob(HashMap<String, Object> map) {
        return s5Service.growthChangeJob(userNameOf(map), param1Of(map));
    }

    /** [2026-10-20] /7성소환 [직업] -- 인자 없으면 조건 안내, 직업을 주면 ★7 동료 소환. */
    public String star7(HashMap<String, Object> map) {
        return s5Service.star7Command(userNameOf(map), param1Of(map));
    }

    /** [2026-10-20] /7성방출 확인 -- ★7 동료 방출(장비 해제). */
    public String star7Release(HashMap<String, Object> map) {
        return s5Service.star7ReleaseCommand(userNameOf(map), param1Of(map));
    }

    /** [2026-09-21] /전투화면 v1|v2 -- 전투화면 UI 버전 선호 저장. */
    public String setBattleScreenVersion(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) return "사용법: /전투화면 v1 또는 /전투화면 v2";
        return s5Service.setBattleScreenVersion(userNameOf(map), param1);
    }

    /** /탑랭킹 — 서버 전체 익명 기록판을 보여주되, 요청한 본인 기록엔 (me)를 붙여준다. */
    public String ranking(HashMap<String, Object> map) {
        return s5Service.ranking(userNameOf(map));
    }

    // /이벤트지급 인자 3개(등급/동료권수량/장비권수량)를 담기엔 param1·param2 2칸으로 부족해서
    // fulltxt(전체 입력 원문)를 직접 토큰화해서 쓴다. 등급 키워드는 초급(=하급 계약서와 동일 취급)
    // /중급/상급/최상급 4개.
    private static final java.util.Map<String, Integer> EVENT_TIER_KEYWORDS = new java.util.HashMap<String, Integer>() {{
        put("초급", 1); put("하급", 1);
        put("중급", 2);
        put("상급", 3);
        put("최상급", 4);
    }};

    /**
     * /이벤트지급(관리자 전용, 미공개) — "/이벤트지급 [등급] [동료뽑기권수량] [장비뽑기권수량] [악세뽑기권수량]".
     * 등급 토큰(초급/중급/상급/최상급)이 없으면 초급 취급, 뒤 세 수량은 생략하면 각각 0.
     * 예: "/이벤트지급 중급 3 2 1" -> 전체 유저에게 중급 동료뽑기권 3장 + 장비뽑기권 2장 +
     * 악세뽑기권 1장. [2026-09-15] "/이벤트지급 초급 0 0 1 => 악세뽑기권초급 1개" 요청으로
     * 4번째 인자(악세뽑기권수량) 추가 -- 생략해도(기존처럼 3개만 입력) 0으로 처리되니 하위호환.
     */
    public String grantEventVouchers(HashMap<String, Object> map) {
        String fulltxt = Objects.toString(map.get("fulltxt"), "").trim();
        String[] tokens = fulltxt.isEmpty() ? new String[0] : fulltxt.split("\\s+");
        // tokens[0]은 명령어 자체("/이벤트지급") -- 그 뒤부터가 실제 인자
        java.util.List<String> args = tokens.length > 1
                ? java.util.Arrays.asList(tokens).subList(1, tokens.length)
                : java.util.Collections.<String>emptyList();
        int tier = 1; // 등급 생략 시 기본값: 초급
        int argIdx = 0;
        if (!args.isEmpty() && EVENT_TIER_KEYWORDS.containsKey(args.get(0))) {
            tier = EVENT_TIER_KEYWORDS.get(args.get(0));
            argIdx = 1;
        }
        try {
            int companionQty = args.size() > argIdx ? Integer.parseInt(args.get(argIdx)) : 0;
            int equipQty = args.size() > argIdx + 1 ? Integer.parseInt(args.get(argIdx + 1)) : 0;
            int accessoryQty = args.size() > argIdx + 2 ? Integer.parseInt(args.get(argIdx + 2)) : 0;
            return s5Service.grantEventVouchers(userNameOf(map), tier, companionQty, equipQty, accessoryQty);
        } catch (NumberFormatException e) {
            return "수량은 숫자로 입력해주세요.";
        }
    }

    /**
     * /공지등록 [내용] (관리자 전용) -- fulltxt에서 명령어 부분("/공지등록 ")만 잘라내고
     * 뒤 전체를 그대로 공지 내용으로 쓴다(grantEventVouchers처럼 공백으로 토큰화하면 안 됨 --
     * 공지문에는 당연히 띄어쓰기가 들어감).
     */
    public String setNotice(HashMap<String, Object> map) {
        String fulltxt = Objects.toString(map.get("fulltxt"), "");
        int sp = fulltxt.indexOf(' ');
        String text = sp >= 0 ? fulltxt.substring(sp + 1).trim() : "";
        return s5Service.setNotice(userNameOf(map), text);
    }

    /** [2026-10-28] /광산공지 [내용] (관리자 전용) -- 뒤 전체가 내용(/공지등록과 같은 방식). 줄바꿈은 " / "로 구분. 내용 없이 쓰면 지금 공지를 보여 준다. */
    public String setMineNotice(HashMap<String, Object> map) {
        String fulltxt = Objects.toString(map.get("fulltxt"), "");
        int sp = fulltxt.indexOf(' ');
        String text = sp >= 0 ? fulltxt.substring(sp + 1).trim() : "";
        return s5Service.setMineNotice(userNameOf(map), text);
    }

    /** [2026-10-28] /패치 [내용] (관리자 전용) -- 광산 화면 맨 위 띠 공지(뒤 전체가 내용, 없으면 "곧 패치가 시작됩니다.", " / "로 줄바꿈, "끄기"로 내림). */
    public String setMinePatchNotice(HashMap<String, Object> map) {
        String fulltxt = Objects.toString(map.get("fulltxt"), "");
        int sp = fulltxt.indexOf(' ');
        String text = sp >= 0 ? fulltxt.substring(sp + 1).trim() : "";
        return s5Service.setMinePatchNotice(userNameOf(map), text);
    }

    public String equipUnwearAll(HashMap<String, Object> map) {
        String param1 = param1Of(map);
        if (param1.isEmpty()) return "사용법: /장비해제 M (M=파티원 번호, /파티편성에서 확인)";
        try {
            return s5Service.equipUnwearAll(userNameOf(map), Integer.parseInt(param1));
        } catch (NumberFormatException e) {
            return "번호는 숫자로 입력해주세요.";
        }
    }

    /** /탑통계 (관리자 전용) — 웹/카톡 채널별 이용자 수 */
    public String towerStats(HashMap<String, Object> map) {
        return s5Service.towerStats(userNameOf(map));
    }
}

package my.prac.core.prjbot.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * [2026-10-24] 웹 광산 몬스터 -- "현재 맵에도 몬스터, 첫 맵은 구역을 나눠 마을 근처는 약한 몬스터부터, 바람의나라처럼 전투, 몬스터 선공 없음" 요청.
 * 종류 표(TYPES)와 맵별 배치(spawn)만 여기 둔다. 전투/체력/보상은 BotS5ServiceImpl.mineAttack.
 *
 * 위치: 몬스터는 집 칸 주변 2칸 안(cells)을 돌아다니는데, 칸은 시각으로 정해진다 -- cellAt(mob, ms) = cells[mix(id, ms / SLOT_MS) % cells.length].
 *   서버와 화면(tower_view.jsp TowerMine.mobPos)이 같은 식을 써서 위치를 주고받지 않는다. 맞은 몬스터는 그 자리에 잠깐 멈춘다(서버 메모리, 화면은 주기 조회).
 * 단계(tier): 체력 18 x 1.457^(t-1), 공격 4 x 1.413^(t-1), 경험치 6 x 1.40^(t-1)([2026-10-28] 다운스케일, 예전 2 / 1.94 / 2.7).
 * 광산 레벨(1 + 4(t-1))의 공격력으로 3번쯤 때리면 쓰러진다.
 */
public final class S5MineMobs {
    private S5MineMobs() { }

    public static final long SLOT_MS = 3000L;
    /** [2026-11-05] 왕도 서쪽길 무리 몬스터 -- 인식 범위(보통 선공 6칸), 다시 나타나기까지. */
    static final int HERD_AGGRO = 7;
    static final long HERD_RESPAWN_MS = 8_000L; // [2026-11-06] "왕도 서쪽 젠 타임 조금만 늦춰줘" -- 6초 -> 8초

    public static final class Type {
        public final String name, kind, color;
        public final int tier;
        public final String[] maps;
        /** [2026-10-24] 보스: 먼저 공격(가까이 가면), 체력 x12 / 공격 x1.4 / 경험치 x15, 맵 리셋 때만 나타나고 잡히면 다음 리셋까지 없다. */
        public boolean boss;
        /** [2026-10-28] 성당 옛터: minion = 대주교의 수하(평소엔 없고 보스가 불러낼 때만, 쓰러지면 다시 부를 때까지 없음), fast = 플레이어보다 3배쯤 빨리 쫓아옴,
         *  stay = 제자리(쫓아오지 않음 -- 대주교). */
        public boolean minion, fast, stay, tower; // [2026-11-15] tower = 탑 보드 몬스터
        /** [2026-10-28] 설산 봉우리 -- "80레벨 몬스터인데 더 강하게": 체력/공격 배수(경험치는 체력 배수만큼), 화면 레벨 표시(0 = 1 + 4(단계-1)),
         *  보스 선공 거리(0 = 대주교 4칸 / 그 밖 보스 2칸). */
        public double hpMul = 1, atkMul = 1;
        /** [2026-11-05] 경험치만 따로 곱하는 배수(마물의 숲 무리 -- 체력은 많고 경험치는 적게). */
        public double expMul = 1;
        /** [2026-11-05] 검기에 받는 피해 배수(마물의 숲 무리 3배 -- 체력 많은 무리를 검기로 쓸어 담게). */
        public double auraTaken = 1;
        /** [2026-10-28] "다도해 몬스터 체력 소폭 낮춰줘" -> "체력 30%, 공격력 30% 너프" -- 체력/공격만 곱한다(경험치는 그대로, hpMul과 달리). */
        public double hpCut = 1, atkCut = 1;
        public int lvShow, aggro;
        /** [2026-10-28] 다도해 신궁: ninja = 싸우는 중 가끔 은신(공격을 피하고 다음 한 방이 2배 -- BotS5ServiceImpl.mineAttack/mineCombatTick),
         *  clone = 닌자 두목의 분신(평소엔 없고 분신술 때만 나타남, 한 대 맞으면 사라짐 -- minion처럼 다룬다, 쫓아오지 않음). */
        public boolean ninja, clone;
        /** [2026-10-28] 용암섬 보스 -- "원거리 공격을 가끔씩": 인식 중 떨어져 있어도 6~10초마다 불덩이를 던진다(BotS5ServiceImpl.mineCombatTick). */
        public boolean ranged;
        public double armor = 1.0; // [2026-11-23] 받는 피해 배율(탑 수문장이 체력 상한을 넘을 때 -- 상한 / 원래 체력)
        /** [2026-10-28] 설산 동굴 박쥐 -- 레벨 차이와 상관없이 선공(MINE_PREEMPT_RANGE칸 안). */
        public boolean firstStrike;
        /** [2026-10-28] 여왕개미 -- 원거리(ranged) 독산: 맞으면 슬로우 + 독(BotS5ServiceImpl.mineCombatTick). */
        public boolean venom;
        /** [2026-10-28] 여왕개미 -- 처치 보상(광석/보석) 없음, 다시 나타나기까지 respawnOverride(0 = 단계로). */
        public boolean noReward;
        public long respawnOverride;
        /** [2026-10-29] 속성(S5MineMobs.EL_*, -1 = 아직 안 정함 -- elem()이 이름/맵으로 정한다), dummy = 왕도 훈련장 허수아비(맞아도 안 줄고 반격/인식 없음). */
        int elem = -1;
        public boolean dummy;
        // [2026-11-07] "왕도 1시 방향 허수아비를 보스 시뮬레이션으로" -- sim = 그 보스와 같은 체력/속성, 공격·인식 없음, 5초 안 맞으면 다 참, 0이 되면 잠깐 못 때림.
        public boolean sim;
        String simName;
        private Type simOf;
        public Type simOf() { if (simOf == null && simName != null) simOf = TYPES.get(indexOf(simName)); return simOf; }
        public int simIndex() { return simName == null ? -1 : indexOf(simName); }
        Type asSim(String boss) { simName = boss; sim = true; return asDummy(); }
        public int elem() { if (simName != null) return simOf().elem(); if (elem < 0) elem = S5MineMobs.elemOf(this); return elem; }
        Type asDummy() { dummy = true; stay = true; noReward = true; return this; }
        Type asDummy(int el) { elem = el; return asDummy(); } // [2026-10-30] 속성별 허수아비
        Type el(int e) { elem = e; return this; } // [2026-11-04] 속성을 이름/맵 대신 직접
        Type(String name, int tier, String kind, String color, String... maps) {
            this.name = name; this.tier = tier; this.kind = kind; this.color = color; this.maps = maps;
        }
        Type asNinja() { ninja = true; return this; }
        Type asRanged() { ranged = true; return this; }
        Type asFirstStrike() { firstStrike = true; return this; }
        /** [2026-11-18] 바다 몬스터 -- sea = 바다 위 몬스터(배를 깎는다, 선인식이면 눈/이름이 빨갛게), dive = 바다 속으로 숨었다 나왔다(diving). */
        public boolean sea, dive;
        Type asSea() { sea = true; dive = true; return this; }
        Type asVenom() { ranged = true; venom = true; return this; }
        /** [2026-10-28] "여왕개미 세 군데, 처치 보상은 따로 없음" -- 보스가 아니라 보스만큼 센 몬스터(체력 x12 / 공격 x1.4, 경험치는 단계 그대로), 늘 선공, 보상 없음, 10분 뒤 다시. */
        Type asQueen() { hpCut = 12; atkCut = 1.4; firstStrike = true; noReward = true; respawnOverride = 600_000L; return this; }
        Type asClone() { minion = true; clone = true; ninja = true; return this; }
        Type asBoss() { boss = true; return this; }
        Type weakLightDark() { weakLD = true; return this; }
        Type minionOnly() { minion = true; firstStrike = true; return this; } // [2026-11-17] 보로네오의 소환 악마
        Type asMinion() { minion = true; fast = true; return this; }
        Type asStay() { stay = true; return this; }
        public boolean demon; // [2026-11-16] 악마(악마의 들판) -- 순간이동/지옥불, 늘 선공
        public boolean weakLD; // [2026-11-17] 심판자 보로네오 -- 빛·어둠 둘 다에 상성 피해(x1.5)를 받는다
        public int demonTier; // [2026-11-17] 들판 1/2/3/방어선 = 0/1/2/3(기술 피해가 단계마다 세진다)
        /** [2026-11-17] 혼돈스러운 마계의 악마화된 몬스터(평소엔 없음 -- 들어올 때 하나가 깨어난다), src = 원래 몬스터 이름(화면 그림), chaosBoss = 원래 보스였음(보상). */
        public boolean chaos, chaosBoss;
        public String src;
        Type asDemon() { demon = true; firstStrike = true; return this; }
        public boolean champ; // [2026-11-16] 챔피언(보스 그림/크기/보상은 그대로, 이름표만 "챔피언" -- 소환 없이 정해진 시간마다 다시 나타난다)
        Type asChamp() { champ = true; return this; }
        Type strong(double hm, double am) { hpMul = hm; atkMul = am; return this; }
        Type showLv(int lv) { lvShow = lv; return this; }
        /** [2026-11-30] 최강다람쥐 -- 레벨이 S5MineMobs.SQ_LV를 따라 오르내린다(능력치는 S55MineServiceImpl.mineSqMul). */
        public boolean sqDyn;
        Type sqDyn() { sqDyn = true; return this; }
        /** [2026-12-01] 신규 보스 묶음 -- 1 몰락한 용병왕 / 2 언데드 용병 / 3 호수 대왕 메기 / 4 새끼 메기(S55MineServiceImpl.mineDk* / mineCat*). */
        public int nb;
        Type nb(int k) { nb = k; return this; }
        Type expx(double m) { expMul = m; return this; } // [2026-11-15]
        /** [2026-11-15] 탑 -- 단계 식 대신 체력/공격을 직접(레벨 90 + 용병 90 + ★2 장비 기준으로 맞춘 값). 경험치는 단계 식 x expMul 그대로. */
        int hpFix, atkFix;
        Type fix(int h, int a) { hpFix = h; atkFix = a; return this; }
        /** [2026-11-15] "드래곤은 3x3으로" -- 차지하는 칸 한 변(보스 2, 거룡 3, 그 밖 1). 왼쪽 위 칸이 자리(fx, fy). */
        int footN;
        Type foot(int n) { footN = n; return this; }
        public int foot() { return footN > 0 ? footN : boss ? 2 : 1; }
        Type asTower() { minion = true; tower = true; return this; } // [2026-11-15] 탑 몬스터(수하처럼 평소엔 없음, 빠르지 않음)
        Type respawn(long ms) { respawnOverride = ms; return this; }
        Type hpCut(double c) { hpCut = c; return this; }
        Type archiNerf() { hpCut = S5MineMobs.ARCHI_HP_CUT; atkCut = S5MineMobs.ARCHI_ATK_CUT; return this; }
        Type aggroRange(int r) { aggro = r; return this; }
        /** [2026-11-05] 왕도 서쪽길 무리 -- "체력은 많고 공격력은 적당하게, 한 전투가 오래", "인식 범위가 넓고 리젠이 빠르게": 체력 x3(경험치도 x3) / 공격 x0.6,
         *  늘 선공(HERD_AGGRO칸 안), 쓰러지면 HERD_RESPAWN_MS 뒤 다시. */
        // [2026-11-05] "경험치를 많이 줄이고(기존 대비 20%), 몬스터가 더 강하게, 체력은 많게" -- 체력 x3 -> x4.5, 공격 x0.6 -> x0.9, 경험치는 x3 -> x0.6(expMul로 따로)
        // [2026-11-05] 같은 날 "몬스터 공격력을 지금 대비 1.1배"(1.8배는 취소) -- 0.9 -> 0.99
        // [2026-11-05] 같은 날 "검기에 피해 3배로, 체력은 지금 대비 1.2배" -- 체력 x4.5 -> x5.4(경험치는 그대로 x0.6), 검기 피해 x3
        Type herd() { hpMul = 5.4; atkMul = 0.99; expMul = 0.6 / 5.4; auraTaken = 3.0; firstStrike = true; aggro = HERD_AGGRO; respawnOverride = HERD_RESPAWN_MS; return this; }
        /** 화면/안내에 보이는 레벨. */
        public int lv() { if (sqDyn) return SQ_LV; return lvShow > 0 ? lvShow : 1 + 4 * (tier - 1); }
        // [2026-10-28] "전체적 다운스케일링" -- 단계마다 체력 x2 -> x1.457, 공격 x1.94 -> x1.413, 경험치 x2.7 -> x1.40.
        //  플레이어(BotS5ServiceImpl: 레벨마다 체력/공격 x1.09, 필요 경험치 x1.12)와 같은 비율로 줄여 적정 레벨에서 3번쯤 때리면 쓰러지는 것과
        //  레벨당 처치 수 흐름은 그대로, 숫자만 작아졌다(예: 21단계 보스 체력 2억 -> 40만).
        // [2026-11-07] "고레벨 사냥터 체력을 바뀐 공격력 곡선에 맞추자" -- 플레이어 공격력이 80레벨부터 직선(99레벨 10,000)으로 완만해진 만큼, 적정 레벨(1 + 4 x (단계 - 1))이 80을 넘는
        //  몬스터(보스 포함) 체력도 같은 비율(새 곡선 / 예전 9% 곡선, 둘 다 계단식 너프 포함)로 줄인다. 80 이하 그대로.
        public int hp() { if (simName != null) return simOf().hp(); if (hpFix > 0) return hpFix; return (int) Math.round(18 * Math.pow(1.457, tier - 1) * (boss ? 24 : 1) * hpMul * hpCut * hpCurve(1 + 4 * (tier - 1))); } // [2026-10-30] "보스 최대 체력 +100%" -- 보스 x12 -> x24
        public int atk() { if (atkFix > 0) return atkFix; return (int) Math.round(4 * Math.pow(1.413, tier - 1) * (boss ? 1.4 : 1) * atkMul * atkCut); }
        public long exp() { return Math.round(6 * Math.pow(1.40, tier - 1) * (boss ? 15 : 1) * hpMul * expMul); }
        /** 쓰러진 뒤 다시 나타날 때까지(ms). 보스는 따로 -- [2026-10-28] "보스 공통 맵 초기화 때 1번만" (BotS5ServiceImpl). */
        public long respawnMs() { return respawnOverride > 0 ? respawnOverride : 20_000L + tier * 4_000L; }
    }

    /** kind(화면 도트 모양): small 작은 짐승, quad 네발짐승, human 사람형, flyer 날짐승/유령, crab 게/전갈, blob 물컹이, snake 뱀. */
    public static final List<Type> TYPES = Collections.unmodifiableList(withSunken(withTowerFloors(java.util.Arrays.asList(
        new Type("다람쥐", 1, "small", "#b5651d", S5MineMap.FIELD),
        new Type("토끼", 1, "small", "#eeeeee", S5MineMap.FIELD),
        new Type("여우", 2, "quad", "#e07a2a", S5MineMap.FIELD),
        new Type("너구리", 2, "quad", "#8a8580", S5MineMap.FIELD),
        new Type("늑대", 3, "quad", "#8f969e", S5MineMap.FIELD),
        new Type("멧돼지", 3, "quad", "#6b4a30", S5MineMap.FIELD),
        new Type("곰", 4, "quad", "#3b2a1e", S5MineMap.FIELD),
        new Type("산적", 4, "human", "#7a3a2a", S5MineMap.FIELD),
        new Type("게", 3, "crab", "#d8432c", S5MineMap.BEACH),
        new Type("해파리", 3, "blob", "#7fc8ff", S5MineMap.BEACH),
        new Type("해적", 4, "human", "#2b2b3a", S5MineMap.BEACH),
        new Type("전갈", 4, "crab", "#c9962e", S5MineMap.DESERT),
        new Type("모래뱀", 5, "snake", "#b9a24a", S5MineMap.DESERT),
        new Type("사막 도적", 6, "human", "#c08a4a", S5MineMap.DESERT),
        new Type("박쥐", 2, "flyer", "#4a3a5a", S5MineMap.DUNGEON),
        new Type("동굴 박쥐", 4, "flyer", "#5a3a6a", S5MineMap.CAVE1),
        new Type("두더지", 5, "small", "#6a5040", S5MineMap.CAVE1),
        new Type("돌 골렘", 6, "human", "#8a8580", S5MineMap.CAVE1),
        new Type("원숭이", 5, "small", "#9a6a3a", S5MineMap.ISLAND),
        new Type("독두꺼비", 5, "blob", "#4aa040", S5MineMap.ISLAND),
        new Type("해적 선장", 6, "human", "#a02828", S5MineMap.ISLAND),
        new Type("해골 병사", 6, "human", "#e8e0d0", S5MineMap.CASTLE),
        new Type("유령", 7, "flyer", "#d8e8ff", S5MineMap.CASTLE),
        new Type("흑기사", 8, "human", "#2a2a3a", S5MineMap.CASTLE),
        new Type("눈늑대", 7, "quad", "#f0f4ff", S5MineMap.NORTH),
        new Type("설인", 8, "human", "#e8f0ff", S5MineMap.NORTH),
        new Type("얼음 정령", 9, "flyer", "#8fe8ff", S5MineMap.NORTH),
        // [2026-10-24] 모래폭풍 너머 초원(왕도 가는 길) -- 목록 끝에만 덧붙인다(앞 번호는 화면 그림 번호라 그대로)
        new Type("들소", 6, "quad", "#5a3a26", S5MineMap.STEPPE),
        new Type("오크 전사", 7, "human", "#5a7a3a", S5MineMap.STEPPE),
        new Type("하피", 7, "flyer", "#c08a8a", S5MineMap.STEPPE),
        // [2026-10-24] 광산 동굴 2층/3층, 바닷길(용궁), 3층 보스
        new Type("어둠 거미", 6, "crab", "#3a2a4a", S5MineMap.CAVE2),
        new Type("망령 광부", 7, "human", "#8a9a8a", S5MineMap.CAVE2),
        new Type("수정 골렘", 8, "human", "#8fd8ff", S5MineMap.CAVE3),
        new Type("심연 박쥐", 9, "flyer", "#3a1a5a", S5MineMap.CAVE3),
        new Type("꽃게", 4, "crab", "#e0603a", S5MineMap.SEAROAD),
        new Type("해마", 4, "small", "#f0b030", S5MineMap.SEAROAD),
        new Type("문어", 5, "blob", "#c0508a", S5MineMap.SEAROAD),
        new Type("바다뱀", 5, "snake", "#2f7ab0", S5MineMap.SEAROAD),
        new Type("고대 광석 골렘", 9, "human", "#5a4a6a").asBoss().asChamp().respawn(30 * 60_000L), // [2026-11-16] "동굴 3층 보스가 안 보인다 -- 30분마다 등장하는 챔피언 몬스터로": 소환 없이 늘 있고 쓰러지면 30분 뒤 다시
        // [2026-10-26] 설산 1~3층 -- "레벨 40대가 많아져 설산부터 강한 몬스터". 10~13단계(적정 Lv.37~49). 보스 뒤에 덧붙이고 보스 번호는 찾아서 쓴다.
        new Type("설산 늑대", 10, "quad", "#dce6f2", S5MineMap.SNOW1),
        new Type("서리 설인", 10, "human", "#cfe0f5", S5MineMap.SNOW1),
        new Type("얼음 박쥐", 11, "flyer", "#9fd0ff", S5MineMap.SNOW1, S5MineMap.SNOW2),
        new Type("빙결 트롤", 11, "human", "#a8c8e0", S5MineMap.SNOW2),
        new Type("서리 뱀", 12, "snake", "#8fb8e0", S5MineMap.SNOW2, S5MineMap.SNOW3),
        new Type("눈보라 정령", 12, "flyer", "#e8f4ff", S5MineMap.SNOW2, S5MineMap.SNOW3),
        new Type("서리 거인", 13, "human", "#7fa8d0", S5MineMap.SNOW3),
        new Type("얼음 골렘", 13, "human", "#bfe6ff", S5MineMap.SNOW3),
        // [2026-10-27] "사막 횡단 후 왕도까지 이어지는 곳 더 강하게"(초원 9~11단계) + 왕도 가는 길(11~13단계, 설산 쪽일수록 강함)
        new Type("켄타우로스", 9, "quad", "#a07a4a", S5MineMap.STEPPE),
        new Type("오크 족장", 10, "human", "#4a6a2a", S5MineMap.STEPPE),
        // [2026-10-28] "왕도 북쪽 샛길은 더 강하게(성당 옛터보다 살짝 약한 정도)" -- 샛길 몬스터 11~13단계 -> 17~19단계(그리폰은 초원 11단계 그대로)
        new Type("그리폰", 11, "flyer", "#c8a060", S5MineMap.STEPPE),
        new Type("몰락한 기사", 17, "human", "#6a6a7a", S5MineMap.ROYALROAD),
        new Type("산악 오우거", 18, "human", "#8a7a5a", S5MineMap.ROYALROAD),
        new Type("와이번", 18, "flyer", "#5a8a5a", S5MineMap.ROYALROAD),
        new Type("서리 와이번", 19, "flyer", "#9fc8e8", S5MineMap.ROYALROAD),
        new Type("바위 거인", 19, "human", "#7a7268", S5MineMap.ROYALROAD),
        // [2026-10-28] 성당 옛터 -- 일반 몬스터 없이 대주교(21단계 보스, 제자리, 수하 소환 + 불벼락/어둠가스)와 그 수하(20단계, 3배 빠름)만
        new Type("타락한 대주교", 21, "human", "#3a1a4a").asBoss().asStay(),
        new Type("타락한 성기사", 20, "human", "#8a7a9a").asMinion(),
        // [2026-10-28] 다도해(운영자만) -- 본섬 16~17, 신궁 내부 닌자 18~19, 섬은 뒤로 갈수록 16 -> 20단계(S5MineMap.ISLE_IDS 순서)
        new Type("야자게", 20, "crab", "#c86a3a", S5MineMap.ARCHI).archiNerf(),
        new Type("해적 원숭이", 20, "small", "#8a5a2a", S5MineMap.ARCHI).archiNerf(),
        new Type("바다 도적", 21, "human", "#3a4a6a", S5MineMap.ARCHI).archiNerf(),
        // [2026-10-28] 닌자는 은신(asNinja), 도트도 닌자 모양(kind ninja -- 복면/목도리). 상급 닌자는 신궁 2층에도.
        new Type("닌자", 22, "ninja", "#22222e", S5MineMap.SHRINE).asNinja().archiNerf(),
        new Type("상급 닌자", 23, "ninja", "#4a1a2a", S5MineMap.SHRINE, S5MineMap.SHRINE2).asNinja().archiNerf(),
        new Type("동백 정령", 20, "blob", "#d4104f", S5MineMap.ISLE1).archiNerf(),
        new Type("들고양이", 20, "quad", "#c8a070", S5MineMap.ISLE1).archiNerf(),
        new Type("괭이갈매기", 20, "flyer", "#e8e8f0", S5MineMap.ISLE2).archiNerf(),
        new Type("바위게", 21, "crab", "#8a7a6a", S5MineMap.ISLE2).archiNerf(),
        new Type("늙은 바다거북", 21, "quad", "#5a7a4a", S5MineMap.ISLE3).archiNerf(),
        new Type("소라게", 21, "crab", "#e0a0a0", S5MineMap.ISLE3).archiNerf(),
        new Type("안개 유령", 21, "flyer", "#c8d0e0", S5MineMap.ISLE4).archiNerf(),
        new Type("늪 뱀", 22, "snake", "#4a6a3a", S5MineMap.ISLE4).archiNerf(),
        new Type("산호 골렘", 22, "human", "#ff7a8a", S5MineMap.ISLE5).archiNerf(),
        new Type("독해파리", 22, "blob", "#b07cff", S5MineMap.ISLE5).archiNerf(),
        new Type("달토끼", 23, "small", "#f4f0e0", S5MineMap.ISLE6).archiNerf(),
        new Type("달빛 늑대", 23, "quad", "#b8c8e8", S5MineMap.ISLE6).archiNerf(),
        new Type("용암 도마뱀", 24, "snake", "#e84a1a", S5MineMap.ISLE7).archiNerf(),
        new Type("화염 정령", 24, "blob", "#ff6a2a", S5MineMap.ISLE7).archiNerf(),
        // [2026-10-28] 설산 봉우리 가는 길 -- 20~21단계(Lv.77~81)를 체력 x1.5 / 공격 x1.3으로 더 세게("80레벨 몬스터, 더 강하게"). 봉우리 쪽(북쪽)일수록 21단계.
        new Type("빙하 늑대", 20, "quad", "#cfe8ff", S5MineMap.SNOWROAD).strong(1.5, 1.3),
        new Type("눈보라 하피", 20, "flyer", "#e0f0ff", S5MineMap.SNOWROAD).strong(1.5, 1.3),
        new Type("설원 맘모스", 21, "quad", "#8a7a6a", S5MineMap.SNOWROAD).strong(1.5, 1.3),
        new Type("빙하 거인", 21, "human", "#9fc8f0", S5MineMap.SNOWROAD).strong(1.5, 1.3),
        new Type("얼음 망령", 21, "flyer", "#bfe8ff", S5MineMap.SNOWROAD).strong(1.5, 1.3),
        // [2026-10-28] 설산 봉우리 보스 -- 24단계(1 + 4(단계-1) = 93)라 화면엔 Lv.95로, 체력 x1.5 / 공격 x1.1, 4칸 안에서 선공. 주기적으로 한 명씩 얼린다(BotS5ServiceImpl)
        new Type("얼음 여왕", 24, "human", "#bfefff").asBoss().strong(1.5, 1.1).showLv(95).aggroRange(4),
        // [2026-10-28] 신궁 3층 그림자 닌자(20단계), 닌자 두목의 방 -- 닌자 두목(21단계 보스, 은신 + 분신술)과 그 분신(분신술 때만, 두목과 똑같이 그린다)
        new Type("그림자 닌자", 24, "ninja", "#14141c", S5MineMap.SHRINE3).asNinja().archiNerf(),
        new Type("닌자 두목", 25, "ninja", "#2a0f1a").asBoss().asNinja().archiNerf(),
        new Type("닌자 두목의 분신", 25, "ninja", "#2a0f1a").asClone().archiNerf(),
        // [2026-10-28] "마지막 섬엔 보스, 원거리 공격을 가끔씩" -- 용암섬 남쪽 끝 화구의 용암 거신(26단계 보스, Lv.101)
        new Type("용암 거신", 26, "human", "#ff5a1a").asBoss().asRanged().archiNerf(),
        // [2026-10-28] 개미굴(11~13단계, Lv.41~49) / 여왕개미(14단계 보스, Lv.53, 가장 먼 방)
        new Type("독개미", 11, "crab", "#5a8a2a", S5MineMap.ANTNEST),
        new Type("흰개미 떼", 11, "blob", "#e8dcc0", S5MineMap.ANTNEST),
        new Type("근위개미", 12, "crab", "#8a1a1a", S5MineMap.ANTNEST),
        new Type("산성개미", 12, "crab", "#b0c020", S5MineMap.ANTNEST),
        new Type("거대 병정개미", 13, "crab", "#2a0a0a", S5MineMap.ANTNEST),
        new Type("여왕개미", 21, "crab", "#c03a6a").asQueen().showLv(80).asVenom(), // [2026-10-28] "여왕개미 레벨 80, 원거리 공격으로 슬로우와 독" -- 14 -> 21단계(화면 Lv.80), 세 마리(보스 아님)
        // [2026-10-28] 설산 동굴 박쥐 -- "40레벨대 강하지만 체력이 적은 박쥐류가 선공": 11~12단계(Lv.41~45), 체력 x0.4 / 공격 x1.3, 레벨 차이와 상관없이 선공
        new Type("얼음 박쥐", 11, "flyer", "#9fd0f0", S5MineMap.SNOWCAVE).strong(0.4, 1.3).asFirstStrike(),
        new Type("흡혈 박쥐", 11, "flyer", "#6a2a4a", S5MineMap.SNOWCAVE).strong(0.4, 1.3).asFirstStrike(),
        new Type("서리 박쥐", 12, "flyer", "#d8f0ff", S5MineMap.SNOWCAVE).strong(0.4, 1.3).asFirstStrike(),
        new Type("동굴 큰박쥐", 12, "flyer", "#3a3a4a", S5MineMap.SNOWCAVE).strong(0.4, 1.3).asFirstStrike(),
        // [2026-10-28] 광산 동굴 4층 -- 14단계(Lv.53) / 15단계(Lv.57)
        new Type("동굴 트롤", 14, "human", "#5a6a4a", S5MineMap.CAVE4),
        new Type("수정 전갈", 14, "crab", "#9a7ad8", S5MineMap.CAVE4),
        new Type("어둠 거미", 15, "crab", "#2a1a2a", S5MineMap.CAVE4),
        new Type("심층 골렘", 15, "human", "#4a3a5a", S5MineMap.CAVE4),
        new Type("마그마 슬라임", 15, "blob", "#e8602a", S5MineMap.CAVE4),
        // [2026-10-28] 설산 동굴 2층 -- 광맥 둘레를 지키는 얼음 골렘(13단계 Lv.49, 체력 x1.6 / 공격 x1.2, 늘 선공)
        new Type("얼음 골렘", 13, "human", "#a8d8f0", S5MineMap.SNOWCAVE2).strong(1.6, 1.2).asFirstStrike(),
        // [2026-10-29] 왕도 1시 방향 훈련장 허수아비(죽지 않음, 데미지 시험 -- 맵 목록 없이 S5MineMap.dummySpots 자리에만)
        new Type("허수아비", 1, "human", "#c8a050").asDummy(),
        // [2026-10-30] "허수아비 속성별로" -- 불러 쓰는 순서는 DUMMY_TYPES
        new Type("불 허수아비", 1, "human", "#e8603a").asDummy(6),
        new Type("물 허수아비", 1, "human", "#3a8ae8").asDummy(3),
        new Type("얼음 허수아비", 1, "human", "#9fe0f4").asDummy(4),
        new Type("바람 허수아비", 1, "human", "#8ad8a0").asDummy(5),
        new Type("땅 허수아비", 1, "human", "#9a7a4a").asDummy(1),
        new Type("번개 허수아비", 1, "human", "#f0d83a").asDummy(2),
        new Type("어둠 허수아비", 1, "human", "#5a3a7a").asDummy(7),
        new Type("빛 허수아비", 1, "human", "#fff0c0").asDummy(8),
        // [2026-11-04] 피라미드 지하 보스 -- 파라오 왕관을 쓴 미라, 어둠 속성, 붕대 감기(원거리, 스턴). 세기는 얼음 여왕과 같게.
        new Type("파라오 미라", 24, "human", "#d8c8a0").asBoss().strong(1.5, 1.1).showLv(95).aggroRange(4).asRanged().el(7), // 7 = EL_DARK(아래에 선언돼 앞에서는 숫자로)
        // [2026-11-05] 왕도 서쪽길 -- 매머드류 무리(14~23단계, Lv.53~89), 왕도에서 멀수록 강하다. 단계마다 매머드 하나 + 다른 짐승 하나.
        new Type("초원 매머드", 14, "mammoth", "#8a6a4a", S5MineMap.WESTROAD).herd(),
        new Type("엄니 멧돼지", 14, "quad", "#6a4a3a", S5MineMap.WESTROAD).herd(),
        new Type("털매머드", 15, "mammoth", "#7a5230", S5MineMap.WESTROAD).herd(),
        new Type("갑옷 코뿔소", 15, "quad", "#8a8a90", S5MineMap.WESTROAD).herd(),
        new Type("바위 매머드", 16, "mammoth", "#7a7268", S5MineMap.WESTROAD).herd(),
        new Type("거대 들소", 16, "quad", "#4a3020", S5MineMap.WESTROAD).herd(),
        new Type("늪 매머드", 17, "mammoth", "#4a5a3a", S5MineMap.WESTROAD).herd(),
        new Type("강철 코뿔소", 17, "quad", "#6a7078", S5MineMap.WESTROAD).herd(),
        new Type("고대 매머드", 18, "mammoth", "#6a4a2a", S5MineMap.WESTROAD).herd(),
        new Type("매머드 사냥꾼 오우거", 18, "human", "#7a6a4a", S5MineMap.WESTROAD).herd(),
        new Type("천둥 매머드", 19, "mammoth", "#5a5a7a", S5MineMap.WESTROAD).herd(),
        new Type("전쟁 코뿔소", 19, "quad", "#5a4a4a", S5MineMap.WESTROAD).herd(),
        new Type("화석 매머드", 20, "mammoth", "#c8b898", S5MineMap.WESTROAD).herd(),
        new Type("산맥 거수", 20, "quad", "#6a5a4a", S5MineMap.WESTROAD).herd(),
        new Type("용암 매머드", 21, "mammoth", "#a84a2a", S5MineMap.WESTROAD).herd(),
        new Type("흑철 코뿔소", 21, "quad", "#2a2a30", S5MineMap.WESTROAD).herd(),
        new Type("빙하기 매머드", 22, "mammoth", "#c8dcef", S5MineMap.WESTROAD).herd(),
        new Type("매머드 족장", 22, "mammoth", "#8a3a2a", S5MineMap.WESTROAD).herd(),
        new Type("태고의 매머드 왕", 23, "mammoth", "#5a2a1a", S5MineMap.WESTROAD).herd(),
        new Type("거신 코뿔소", 23, "quad", "#4a4040", S5MineMap.WESTROAD).herd(),
        // [2026-11-05] 마물의 숲 입구 보스 -- 밤에 마물 200마리(처음 500)를 쓰러뜨리면 맵 가운데에. 번개 속성, 지금까지 보스 중 체력/공격 으뜸(26단계 x1.5 / x1.1 = 체력 약 790만, 공격 약 3.5만).
        new Type("천둥 황소", 26, "human", "#3a4a8a").asBoss().strong(1.5, 1.1).showLv(105).asRanged().el(2), // 2 = EL_THUNDER
        // [2026-11-07] 왕도 1시 방향 보스 허수아비(보스 시뮬레이션) -- 목록 맨 끝에 덧붙인다(앞 번호가 바뀌지 않게). 그림/체력/속성은 그 보스 것.
        new Type("고대 광석 골렘 허수아비", 1, "human", "#c8a050").asSim("고대 광석 골렘"),
        new Type("타락한 대주교 허수아비", 1, "human", "#c8a050").asSim("타락한 대주교"),
        new Type("얼음 여왕 허수아비", 1, "human", "#c8a050").asSim("얼음 여왕"),
        new Type("닌자 두목 허수아비", 1, "human", "#c8a050").asSim("닌자 두목"),
        new Type("용암 거신 허수아비", 1, "human", "#c8a050").asSim("용암 거신"),
        new Type("파라오 미라 허수아비", 1, "human", "#c8a050").asSim("파라오 미라"),
        new Type("천둥 황소 허수아비", 1, "human", "#c8a050").asSim("천둥 황소"),
        // [2026-11-08] 하피의 둥지 보스 -- 바람 속성, 체력은 천둥 황소의 2배(26단계 x3.0), 나무 사이를 옮겨 다니고(asStay -- 쫓아오지 않음, 자리는 서버 mineHarpyNow), 옮기는 중에 원거리
        new Type("하피 여왕", 26, "human", "#5ab89a").asBoss().strong(3.0, 1.1).showLv(110).asRanged().asStay().el(5), // 5 = EL_WIND
        // [2026-11-11] 마물의 숲 미궁(두고개식) -- "방마다 다른 몬스터": 방 하나에 한 종류(24단계 Lv.93), 방 네 귀퉁이에 한 마리씩(spawnForestRoom). 목록 맨 끝(앞 번호가 안 바뀌게).
        new Type("숲 늑대", 24, "quad", "#5a6a5a", S5MineMap.FOREST),
        new Type("독버섯 정령", 24, "blob", "#b84ad8", S5MineMap.FOREST + "1"),
        new Type("가시덩굴 괴물", 24, "blob", "#3a7a2a", S5MineMap.FOREST + "2"),
        new Type("숲 트롤", 24, "human", "#6a8a4a", S5MineMap.FOREST + "3"),
        new Type("고목 정령", 24, "human", "#7a5a3a", S5MineMap.FOREST + "4"),
        new Type("마물 사슴", 24, "quad", "#9a6a3a", S5MineMap.FOREST + "5"),
        new Type("올빼미 마수", 24, "flyer", "#8a7a5a", S5MineMap.FOREST + "6"),
        new Type("독나방", 24, "flyer", "#c8c84a", S5MineMap.FOREST + "7"),
        new Type("숲 거미", 24, "crab", "#3a3a2a", S5MineMap.FOREST + "8"),
        new Type("숲 도깨비", 24, "human", "#4a6aa8", S5MineMap.FOREST + "9"),
        new Type("이끼 골렘", 24, "human", "#5a7a5a", S5MineMap.FOREST + "10"),
        new Type("덩굴 뱀", 24, "snake", "#4a8a3a", S5MineMap.FOREST + "11"),
        new Type("멧돼지 마수", 24, "quad", "#5a3a2a", S5MineMap.FOREST + "12"),
        new Type("까마귀 마수", 24, "flyer", "#2a2a3a", S5MineMap.FOREST + "13"),
        new Type("숲 요정", 24, "small", "#8ae8a0", S5MineMap.FOREST + "14"),
        // [2026-11-15] 월드보스 -- 매일 21시 월드보스 전장. 체력은 하피 여왕의 20배(모두가 함께), 움직이지 않고 원거리(공격은 플레이어 최대 체력 % -- S55MineServiceImpl.mineWb*),
        //  경험치는 하피 여왕과 같게(expMul). 그림은 시안 승인 전까지 보스 기본 그림.
        // [2026-11-15] 탑 몬스터 -- 보드의 전투 칸 안쪽에서 잠들어 있다가(asTower = 수하처럼 평소엔 없음) 그 칸을 밟으면 깨어나 덤빈다. 구역(10층)마다 셋 + 9층마다 수문장.
        // [2026-11-15] 같은 날 "보스는 시즌5 패턴·이름을, 난이도는 레벨 90 + 용병 90 + ★2 장비로 무난하게 이길 정도" -- 수문장 = 시즌5 구역 보스(9층 라텔 / 19층 검은 갱도왕 /
        //  29층 히드라), 수치는 fix(체력, 공격)로 직접. 기준 = 레벨 90(체력 약 10.8만, 무기 없이 한 방 약 7,300 x 초당 2번) + 전사 용병 90 ★2(평타 초당 약 1만 +
        //  20초마다 이기어검 약 50만). 몬스터는 내가 때릴 때마다 반격하므로(초당 2번) 공격 수치는 작게 잡는다. 시뮬레이션(scratch T2Check sim): 수문장 20 / 28 / 32초쯤(용병 속성이 상성이면 절반),
        //  잃는 체력이 최대 체력의 40 / 50 / 60%쯤(무기·재생의 장갑이 있으면 더 여유).
        //  같은 날 "탑은 1인 인스턴스 던전 형태고, 일반 몬스터도 어려운 느낌이어야" -- 잡몹도 한 마리가 싸움이 되게(용병 이기어검 한 번에 안 쓰러지게): 체력 65만 / 70만 / 76만(골렘 84만),
        //  공격 1,000 / 1,050 / 1,100. 시뮬레이션: 한 마리에 14 / 17 / 20초쯤, 잃는 체력이 최대 체력의 21 / 27 / 32%쯤 -- 두세 마리를 연달아 싸우면 쓰러지니 쉬어 가야 한다. 경험치는 다섯 배(expx).
        //  수문장(마지막 값): 체력 120만 / 140만 / 160만, 공격 900 / 950 / 1,000 -- 21~27초쯤, 잃는 체력 30~40%쯤(용병 속성이 상성이 아니면 29층은 60%쯤까지).
        //  예전(단계 식): 잡몹 공격 1.1만~2.9만, 수문장 체력 720만~1190만 / 공격 2.5만~4.1만 -- 90레벨은 몇 초 만에 쓰러졌다.
        // [2026-11-17] "요새 도시 근처 악마들, 탑 내 몬스터 너무 약하다 -- 용암섬보다 공격력 3배 이상, 체력 2배 이상(보스도 추가 상향), 경험치도 더" --
        //  공격 = 용암섬 몬스터(7,951)의 3배 이상(갑옷의 받는 피해 고정 감소를 뚫게), 체력 x2, 경험치 x3.
        new Type("탑 수호병", 24, "human", "#8a8a9a").asTower().fix(1_300_000, 24_000).expx(15).showLv(85),
        new Type("돌 가고일", 24, "flyer", "#7a7a7a").asTower().fix(1_300_000, 24_000).expx(15).showLv(86),
        new Type("마력 인형", 24, "human", "#b07ad8").asTower().fix(1_300_000, 24_000).expx(15).showLv(87),
        new Type("하수구의 지배자 라텔", 24, "quad", "#4a4a52").asBoss().fix(12_000_000, 30_000).expx(1.8).showLv(88).respawn(60_000L).el(7),
        new Type("탑 기사", 24, "human", "#a8b8c8").asTower().fix(1_400_000, 26_000).strong(1.3, 1).expx(15).showLv(87),
        new Type("그림자 마법사", 24, "human", "#4a3a6a").asTower().fix(1_400_000, 26_000).strong(1.3, 1).expx(15).showLv(88),
        new Type("강철 늑대", 24, "quad", "#9aa8b8").asTower().fix(1_400_000, 26_000).strong(1.3, 1).expx(15).showLv(89),
        new Type("폐광의 검은 갱도왕", 24, "human", "#2a2a30").asBoss().fix(14_000_000, 34_000).expx(2.7).showLv(90).respawn(60_000L).el(1),
        new Type("타락 천사", 25, "flyer", "#f0e0a0").asTower().fix(1_520_000, 28_000).strong(1.2, 1).expx(15).showLv(89),
        new Type("심연 마도사", 25, "human", "#5a2a8a").asTower().fix(1_520_000, 28_000).strong(1.2, 1).expx(15).showLv(90),
        new Type("흑요석 골렘", 25, "human", "#2a2a3a").asTower().fix(1_680_000, 28_000).strong(1.35, 1).expx(15).showLv(91),
        new Type("늪지 여왕 히드라", 25, "snake", "#3a8a5a").asBoss().fix(16_000_000, 38_000).expx(2.55).showLv(92).respawn(60_000L).el(3),
        new Type("심연의 거룡", 26, "human", "#6a2a9a").asBoss().strong(200.0, 1.0).showLv(120).asRanged().asStay().el(7).expx(3.0 / 200.0).foot(3), // 7 = EL_DARK
        // [2026-11-16] 악마의 들판(요새 도시 동문/서문 밖) -- "한 마리 한 마리가 보스급, 스킬 사용, 순간이동, 바닥 불길". 체력/공격은 정해진 값(fix), 늘 선공.
        //  떨어져 있으면 내 곁으로 순간이동하고 발밑에 지옥불을 일으킨다(S55MineServiceImpl.mineDemonSkills). 임프·마도사는 원거리도, 발록은 큰 불길 + 지면 강타(기절).
        // [2026-11-17] "악마 더 세게" -- 체력/공격/경험치 x1.5, 기술도 더 자주/더 아프게(S55MineServiceImpl.mineDemonSkills)
        new Type("지옥불 임프", 26, "demon", "#d8502a").asDemon().fix(2_400_000, 39_000).expx(27).showLv(100).asRanged().el(6).respawn(180_000L),
        new Type("악마 검사", 26, "demon", "#8a1a2a").asDemon().fix(3_900_000, 45_000).expx(45).showLv(104).el(7).respawn(180_000L),
        new Type("심연의 마도사", 26, "demon", "#6a2aa8").asDemon().fix(3_000_000, 40_000).expx(36).showLv(107).asRanged().el(7).respawn(180_000L),
        new Type("발록", 26, "demon", "#4a1010").asDemon().fix(7_800_000, 54_000).expx(90).showLv(115).el(6).respawn(600_000L),
        // [2026-11-17] "하피 왕도에 허수아비 세워줘" -- 왕도 훈련장 여덟째 보스 허수아비(목록 맨 끝 -- 앞 번호가 바뀌지 않게)
        new Type("하피 여왕 허수아비", 1, "human", "#c8a050").asSim("하피 여왕"),
        // [2026-11-17] "최후의 방어선 마계 입구 방향에 보스 -- 심판자 보로네오, 중갑옷을 입고 날개가 달린 빛 속성 타락천사, 빛과 어둠에 추가 피해, 2x2, Lv.125,
        //  패턴은 골고루, 천사들이 나와 공격하고 사라지는 패턴, 검과 망치를 번갈아 들고, 빛의 심장 + 심판의 검·심판의 갑옷 확률 드랍" --
        //  체력 3억 / 공격 38만(방어선 마왕군 악마 사이), 경험치 약 3천만. 쓰러지면 1시간 뒤 다시. 패턴 = S55MineServiceImpl.mineBoroPattern.
        // [2026-11-17] 같은 날 "보로네오는 악마도 소환(2마리씩 일정 주기마다)" -- 보로네오 둘레 잠든 자리 둘(minion, 쓰러지면 다시 부를 때까지 없음). 기술 없는 악마 병사.
        new Type("심판의 악마 병사", 26, "demon", "#7a1a2a").fix(15_000_000, 200_000).expx(4).showLv(125).minionOnly(),
        new Type("심판자 보로네오", 26, "human", "#e8d8a0").asBoss().fix(300_000_000, 380_000).expx(75).showLv(125).el(8).respawn(60 * 60_000L).weakLightDark(),
        // [2026-11-18] 바다 위(Lv.110 사냥터) -- "바다 몬스터는 바다 속으로 숨었다 나왔다, 선인식 몬스터와 인식 몬스터를 따로(선인식은 이름/눈이 빨갛게), 떼로 다니는 몬스터도 일부".
        //  문어/고래 = 인식(맞아야 덤빈다), 가오리/상어 = 선인식 + 떼(spawnSea). 물속에 있는 동안(diving)은 못 때리고 안 때린다. 맞으면 캐릭터와 함께 배도 깎인다.
        new Type("바다 문어", 26, "octo", "#d8603a").fix(3_400_000, 42_000).expx(38).showLv(110).el(3).respawn(120_000L).asSea(),
        new Type("가오리", 26, "ray", "#3a5a7a").fix(2_600_000, 40_000).expx(30).showLv(109).el(3).respawn(120_000L).asSea().asFirstStrike(),
        new Type("상어", 26, "shark", "#5a6a7a").fix(3_000_000, 48_000).expx(36).showLv(111).el(3).respawn(120_000L).asSea().asFirstStrike(),
        new Type("고래", 26, "whale", "#3a5070").fix(9_000_000, 50_000).expx(100).showLv(112).el(3).respawn(300_000L).asSea(),
        // [2026-11-18] 심해의 크라켄 -- Lv.115 바다 보스("보로네오보다 약하게" -- 보로네오 Lv.125 체력 3억/공격 38만), 5x5칸, 제자리, 45초마다 잠수.
        //  기믹(바위 기절 / 신호 부표 지원 함선 / 화약통) = S55MineServiceImpl.mineKrakenPattern. 맨 끝(앞 번호가 바뀌지 않게).
        new Type("심해의 크라켄", 26, "human", "#7a1e3a").asBoss().fix(150_000_000, 250_000).expx(37).showLv(115).el(3).respawn(60 * 60_000L).foot(5).asStay().asSea(),
        // [2026-12-07] 각성 대주교의 환영 -- 시간 안에 못 부순 어둠의 기둥이 바뀐다(평소엔 없음, 수하처럼 자리만). 체력/공격/레벨은 각성 대주교 기준(S55MineServiceImpl.mineAwkCloneT).
        //  맨 끝(앞 번호가 바뀌지 않게).
        new Type("타락한 대주교의 환영", 21, "human", "#3a1a4a").fix(787_080, 5_637).minionOnly().asStay().asRanged().showLv(150)
    ))));
    /** [2026-11-07] 왕도 훈련장 보스 허수아비 순서(S5MineMap.dummySpots 자리 순서). */
    public static final int[] SIM_TYPES = { indexOf("고대 광석 골렘 허수아비"), indexOf("타락한 대주교 허수아비"), indexOf("얼음 여왕 허수아비"), indexOf("닌자 두목 허수아비"), indexOf("용암 거신 허수아비"), indexOf("파라오 미라 허수아비"), indexOf("천둥 황소 허수아비"), indexOf("하피 여왕 허수아비") }; // [2026-11-17] + 하피 여왕
    public static final int DUMMY_TYPE = indexOf("허수아비");
    /** 왕도 훈련장 자리 순서: 무/불/물 · 얼음/바람/땅 · 번개/어둠/빛. */
    public static final int[] DUMMY_TYPES = { DUMMY_TYPE, indexOf("불 허수아비"), indexOf("물 허수아비"), indexOf("얼음 허수아비"), indexOf("바람 허수아비"), indexOf("땅 허수아비"), indexOf("번개 허수아비"), indexOf("어둠 허수아비"), indexOf("빛 허수아비") };

    // [2026-10-29] "같은 이름의 몬스터라도 개체마다 체력·레벨이 다르게, 3단계, 보상 pool도 다르게, 상위 단계는 높은 등급 확률이 조금 더"
    //  -- 하급 30% / 보통 50% / 상급 20%(보스·수하·분신·여왕개미·허수아비는 늘 보통). 맵 시드와 개체 번호로 정해서(배치 난수와 따로) 서버/화면이 같다.
    public static final String[] RANK_NAMES = { "하급", "보통", "상급" };
    public static final double[] RANK_HP = { 0.75, 1.0, 1.4 }, RANK_ATK = { 0.85, 1.0, 1.2 };
    public static final int[] RANK_LV = { -2, 0, 3 };
    static int rankOf(long seed, int id, Type t) {
        if (t.boss || t.minion || t.clone || t.noReward || t.dummy) return 1;
        int v = new Random(seed * 1_000_003L + id * 7919L).nextInt(100);
        return v < 30 ? 0 : v < 80 ? 1 : 2;
    }
    /** [2026-11-07] 적정 레벨 lv 몬스터의 체력 배수(80 이하 1, 넘으면 플레이어 공격력 새 곡선 / 예전 곡선). */
    static double hpCurve(int lv) { return lv <= 80 ? 1.0 : S55MineServiceImpl.mineAtk(lv) / S55MineServiceImpl.mineAtkExp(lv); }
    public static int hp(Type t, int rank) { return Math.max(1, (int) Math.round(t.hp() * RANK_HP[rank])); }
    public static int atk(Type t, int rank) { return Math.max(1, (int) Math.round(t.atk() * RANK_ATK[rank])); }
    public static long exp(Type t, int rank) { return Math.max(1, Math.round(t.exp() * RANK_HP[rank])); }
    public static int lv(Type t, int rank) { return Math.max(1, t.lv() + RANK_LV[rank]); }

    // [2026-10-29] 속성 -- 기본 6(땅/번개/물/얼음/바람/불) + 특수 3(무/어둠/빛). 몬스터는 하나씩(elemOf: 이름 -> 종류 -> 맵 순).
    //  상성은 곱연산 x1.5: 어둠<>빛, 물·얼음<>불, 땅·바람<>번개. 플레이어는 무기에 부여한 속성으로 때린다(BotS5ServiceImpl.mineElemMul).
    public static final int EL_NONE = 0, EL_EARTH = 1, EL_THUNDER = 2, EL_WATER = 3, EL_ICE = 4, EL_WIND = 5, EL_FIRE = 6, EL_DARK = 7, EL_LIGHT = 8;
    public static final String[] ELEM_NAMES = { "무", "땅", "번개", "물", "얼음", "바람", "불", "어둠", "빛" };
    public static boolean elemBeats(int w, int m) {
        switch (w) {
            case EL_LIGHT: return m == EL_DARK;
            case EL_DARK: return m == EL_LIGHT;
            case EL_FIRE: return m == EL_WATER || m == EL_ICE;
            case EL_WATER: case EL_ICE: return m == EL_FIRE;
            case EL_THUNDER: return m == EL_EARTH || m == EL_WIND;
            case EL_EARTH: case EL_WIND: return m == EL_THUNDER;
            default: return false;
        }
    }
    private static boolean has(String n, String... ks) { for (String k : ks) if (n.contains(k)) return true; return false; }
    static int elemOf(Type t) {
        String n = t.name;
        if (t.dummy) return EL_NONE;
        if (has(n, "용암", "화염", "불", "마그마", "화산")) return EL_FIRE;
        if (has(n, "얼음", "눈", "서리", "빙", "설")) return EL_ICE;
        if (has(n, "번개", "천둥", "전기")) return EL_THUNDER;
        if (has(n, "닌자", "유령", "그림자", "해골", "망령", "대주교", "타락", "어둠", "흡혈", "저주", "박쥐")) return EL_DARK;
        if (has(n, "달", "천사", "빛", "정령")) return EL_LIGHT;
        if (has(n, "게", "거북", "해파리", "산호", "바다", "늪", "해적", "상어", "문어")) return EL_WATER;
        if (has(n, "갈매기", "새", "독수리", "나비")) return EL_WIND;
        if (has(n, "개미", "골렘", "전갈", "거미", "트롤", "두더지", "바위", "모래", "수정")) return EL_EARTH;
        if ("flyer".equals(t.kind)) return EL_WIND;
        String m = t.maps.length > 0 ? t.maps[0] : "";
        if (m.startsWith("isle") || has(m, S5MineMap.ARCHI, S5MineMap.BEACH, S5MineMap.ISLAND, S5MineMap.SEAROAD)) return EL_WATER;
        if (m.startsWith("snow") || m.equals(S5MineMap.NORTH) || m.equals(S5MineMap.PEAK)) return EL_ICE;
        if (m.startsWith("cave") || m.equals(S5MineMap.DESERT) || m.equals(S5MineMap.ANTNEST) || m.equals(S5MineMap.PYRAMID)) return EL_EARTH;
        if (m.equals(S5MineMap.CASTLE) || m.equals(S5MineMap.ROYALROAD)) return EL_THUNDER;
        if (m.equals(S5MineMap.WESTROAD)) return EL_EARTH; // [2026-11-05] 왕도 서쪽길(용암/빙하기/천둥/늪/바위 매머드는 이름으로 먼저)
        if (m.equals(S5MineMap.STEPPE)) return EL_WIND;
        if (m.equals(S5MineMap.RUINS) || m.startsWith("shrine")) return EL_DARK;
        return EL_NONE;
    }

    /** 보스 종류 번호(TYPES 안) -- [2026-10-26] 보스 뒤에 설산 몬스터를 덧붙여서 "맨 끝"이 아니라 찾아서. 동굴 3층 보스(맵 리셋 때만). */
    public static final int BOSS_TYPE = indexOf("고대 광석 골렘");
    /** [2026-10-28] 성당 옛터 대주교와 그 수하. */
    public static final int RAID_BOSS_TYPE = indexOf("타락한 대주교");
    public static final int MINION_TYPE = indexOf("타락한 성기사");
    /** [2026-10-28] 설산 봉우리 보스. */
    public static final int ICE_BOSS_TYPE = indexOf("얼음 여왕");
    /** 대주교가 한 번에 거느릴 수 있는 수하 자리(맵 몬스터 목록에 미리 두고 평소엔 없는 것으로 친다). */
    static final int MINION_SLOTS = 6;
    static final int AWK_MINION_EXTRA = 6; // [2026-12-07] 각성 대주교 -- 40초마다 2마리씩 더(원래 6 + 6 = 최대 12, 원래 맵은 앞 6자리만 쓴다)
    /** [2026-10-28] 닌자 두목과 분신(분신술 때 다섯 중 넷 -- 맵 몬스터 목록에 자리를 미리 두고 평소엔 없는 것으로 친다). */
    public static final int SHRINE_BOSS_TYPE = indexOf("닌자 두목");
    public static final int CLONE_TYPE = indexOf("닌자 두목의 분신");
    public static final int CLONE_SLOTS = 4;
    /** [2026-12-07] 각성 대주교의 환영(기둥 수만큼 -- 성당 옛터 몬스터 목록에 자리를 미리 둔다). */
    public static final int AWK_CLONE_TYPE = indexOf("타락한 대주교의 환영");
    public static final int IMUGI_TYPE = indexOf("이무기"); // [2026-12-07] 이무기의 굴
    public static final int PIRATE_TYPE = indexOf("해적왕"); // [2026-12-08] 윤슬항 북쪽 바다
    public static final int PIRATE_SKIFF = indexOf("해적 쾌속선"), PIRATE_GUNBOAT = indexOf("해적 포격선");
    public static final int MUMMY_SOLDIER_TYPE = indexOf("미라 병사"), MUMMY_SOLDIER_SLOTS = 4; // [2026-12-16] 각성 파라오 미라 졸개
    public static final int TREANT_TYPE = indexOf("나무 괴물"), OSIRIS_TYPE = indexOf("오시리스"), SET_TYPE = indexOf("세트"); // [2026-12-16] 진하피 · 진미라 2페이즈
    public static final int FIREBIRD_TYPE = indexOf("불새"), FIREBIRD_SLOTS = 3; // [2026-12-10] 각성 거룡이 부르는 불새(동쪽 성곽, 보스 바로 앞 자리)
    public static final int GULL_TYPE = indexOf("갈매기"), GULL_SLOTS = 2; // [2026-12-09] 해적왕이 부르는 갈매기 // [2026-12-08] 해적왕 둘레 해적(화포로만)
    public static final int AWK_CLONE_SLOTS = 4;
    /** [2026-10-28] 보스가 돌아다니는 거리(집에서 마름모 칸 수). */
    static final int BOSS_ROAM = 3;
    /** [2026-10-28] 다도해 몬스터(본섬/신궁/섬, 닌자 두목, 용암 거신) 체력 배수. */
    static final double ARCHI_HP_CUT = 0.7, ARCHI_ATK_CUT = 0.7; // [2026-10-28] 0.85 -> 체력/공격 모두 0.7
    /** [2026-10-28] 개미굴 보스. */
    public static final int ANT_BOSS_TYPE = indexOf("여왕개미");
    /** [2026-10-28] 용암섬(다도해 마지막 섬) 보스. */
    public static final int LAVA_BOSS_TYPE = indexOf("용암 거신");
    public static final int THUNDER_BOSS_TYPE = indexOf("천둥 황소"); // [2026-11-05] 마물의 숲 입구
    public static final int PHARAOH_BOSS_TYPE = indexOf("파라오 미라"); // [2026-11-04] 피라미드 지하
    public static final int HARPY_BOSS_TYPE = indexOf("하피 여왕"); // [2026-11-08] 하피의 둥지
    // [2026-11-30] "최강다람쥐 지금 대비 30레벨 올리고, 한 번 죽을 때마다 누가 소환하든 3레벨씩(능력치도), 맵 초기화 때 130레벨로" (같은 날 "죽이면 1씩"으로 바꿈) --
    //  지금 레벨(SQ_LV, 서버가 설정 MINE_SQ_LV "주기:레벨"로 이어 간다). 능력치는 Lv.115(SQ_BASE_LV, 예전 고정 레벨)의 값에서 마계 규칙(10레벨 = 체력 x2.5 · 공격 x2 · 경험치 x1.5)으로.
    public static volatile int SQ_LV = 145;
    public static final int SQ_BASE_LV = 115;
    public static final int[] SQ_TYPES = sqTypes(); // [2026-11-23] 최강다람쥐(굴 번호 순)
    private static int[] sqTypes() { int[] r = new int[S5MineMap.SQ_DENS.length]; int n = 0; for (int i = 0; i < TYPES.size() && n < r.length; i++) if ("최강다람쥐".equals(TYPES.get(i).name)) r[n++] = i; return r; }
    public static int sqIndex(int type) { for (int i = 0; i < SQ_TYPES.length; i++) if (SQ_TYPES[i] == type) return i; return -1; }
    public static final int BORO_BOSS_TYPE = indexOf("심판자 보로네오"); // [2026-11-17] 최후의 방어선
    public static final int BORO_MINION_TYPE = indexOf("심판의 악마 병사");
    public static final int SEA_OCTO = indexOf("바다 문어"), SEA_RAY = indexOf("가오리"), SEA_SHARK = indexOf("상어"), SEA_WHALE = indexOf("고래"), KRAKEN_TYPE = indexOf("심해의 크라켄"); // [2026-11-18] 바다 위
    /** [2026-11-18] 바다 몬스터 잠수 -- 지금 물속에 있는지(시각으로, 화면 seaDiving과 같은 식). 보통 DIVE_MS마다 DIVE_UNDER_MS, 크라켄 KRAKEN_DIVE_MS마다 KRAKEN_UNDER_MS. */
    public static final long DIVE_MS = 14_000L, DIVE_UNDER_MS = 4_000L, KRAKEN_DIVE_MS = 45_000L, KRAKEN_UNDER_MS = 5_000L;
    public static boolean diving(Type t, int id, long ms) {
        if (t != null && t.nb == 3) return CAT_UNDER; // [2026-12-01] 호수 대왕 메기 -- 서버가 정한다
        if (t == null || !t.dive) return false;
        long p = t.boss ? KRAKEN_DIVE_MS : DIVE_MS, u = t.boss ? KRAKEN_UNDER_MS : DIVE_UNDER_MS;
        return Math.floorMod(ms + id * 7919L, p) >= p - u;
    }
    /** [2026-11-17] 속성 e로 때리면 상성(x1.5)인지 -- 보통 상성 + 빛·어둠 둘 다에 약한 몬스터(보로네오). */
    public static boolean weakTo(int e, Type t) { return elemBeats(e, t.elem()) || (t.weakLD && (e == EL_LIGHT || e == EL_DARK)); }
    public static final int WB_BOSS_TYPE = indexOf("심연의 거룡"); // [2026-11-15] 월드보스
    // [2026-12-01] 신규 보스 -- 몰락한 용병왕(들판마다 하나, S5MineMap.DK_HOSTS 순서), 언데드 용병(들판마다 DK_MINIONS 자리), 호수 대왕 메기, 새끼 메기
    static final int DK_N = 6, DK_N_ALL = 24, DK_MINIONS = 110, CAT_MINIONS = 4; // [2026-12-02] DK_N_ALL = S5MineMap.DK_HOSTS 수(앞 6 = 악마의 들판, 뒤 18 = 바깥 사냥터 -- 종류는 새끼 메기 뒤에)
    public static final int[] DK_TYPES = nbIdx(1);
    public static final int DK_MINION_TYPE = indexOf("언데드 용병"), CAT_TYPE = indexOf("호수 대왕 메기"), CAT_MINION_TYPE = indexOf("새끼 메기");
    private static int[] nbIdx(int k) { List<Integer> o = new ArrayList<>(); for (int i = 0; i < TYPES.size(); i++) if (TYPES.get(i).nb == k) o.add(i); int[] r = new int[o.size()]; for (int i = 0; i < r.length; i++) r[i] = o.get(i); return r; }
    /** 몰락한 용병왕 종류면 그 들판 번호(S5MineMap.DK_HOSTS), 아니면 -1. */
    public static int dkHostIndex(int type) { for (int i = 0; i < DK_TYPES.length; i++) if (DK_TYPES[i] == type) return i; return -1; }
    /** [2026-12-01] 호수 대왕 메기가 물속(잠수 / 줄다리기)인지 -- 그동안은 못 때리고 안 때린다(diving). 서버 메모리 하나(S55MineServiceImpl.mineCatTick이 정한다). */
    public static volatile boolean CAT_UNDER = true;
    /** [2026-11-15] 탑 -- 구역(0 = 1~10층, 1 = 11~20층, 2 = 21~30층)별 몬스터 셋, 수문장. */
    static final String[][] TOWER_MOBS = { { "탑 수호병", "돌 가고일", "마력 인형" }, { "탑 기사", "그림자 마법사", "강철 늑대" }, { "타락 천사", "심연 마도사", "흑요석 골렘" } };
    static final String[] TOWER_BOSSES = { "하수구의 지배자 라텔", "폐광의 검은 갱도왕", "늪지 여왕 히드라" };
    /** [2026-11-15] 시즌5 구역 보스 이름(TBOT_S5_MONSTER_INFO, 9층 ~ 99층) -- 층 목록에 보인다. 지금 싸울 수 있는 건 앞의 셋. */
    public static final String[] TOWER_BOSS_NAMES = { "하수구의 지배자 라텔", "폐광의 검은 갱도왕", "늪지 여왕 히드라", "화산의 심장 이프리트", "빙하의 폭군 프로스트자이언트",
            "심연의 대공 모르드레드", "차원의 파괴자 아자토스", "천공의 대천사 세라핌", "고룡 바하무트", "종말의 마룡왕 니드호그" };
    public static int towerBossType(int floor) { return TW_BOSS_IDX != null && floor >= 1 && floor < TW_BOSS_IDX.length && TW_BOSS_IDX[floor] >= 0 ? TW_BOSS_IDX[floor] : indexOf(TOWER_BOSSES[Math.min(TOWER_BOSSES.length - 1, (floor - 1) / 10)]); }
    /** 층 f 방 몬스터 k번(0~2)의 종류 번호. */
    public static int towerMobType(int floor, int k) { return TW_MOB_IDX != null && floor >= 1 && floor < TW_MOB_IDX.length && TW_MOB_IDX[floor] != null ? TW_MOB_IDX[floor][k % 3] : indexOf(TOWER_MOBS[Math.min(TOWER_MOBS.length - 1, (floor - 1) / 10)][k % 3]); }

    // ---- [2026-11-17] "탑 50층까지 열고, 순차적으로 강해지게, 31층부터는 상승폭이 더 -- 용병 장비가 추가돼 더 쉬워지니 난이도를 올려야" --
    //  층마다 따로 만든 몬스터(TYPES 맨 뒤에 붙인다 -- 앞 번호가 바뀌지 않게). 이름은 구역(10층)마다 같고 레벨/수치만 층마다 오른다.
    //  방 몬스터: 1층 = 체력 130만 / 공격 2.4만(예전 1구역 값), 30층까지 층마다 체력 x1.04 / 공격 x1.03, 31층부터 층마다 체력 x1.08 / 공격 x1.06.
    //  수문장(9/19/29/39/49층) = 그 층 방 몬스터의 체력 x9 / 공격 x1.25. 경험치는 체력에 비례(1층 방 몬스터 약 15.5만). 레벨 = 84 + 층([2026-11-24] twLvAt = 91 + 층/2).
    static final int TW_GEN_FLOORS = 50, TW_BASE_HP = 1_300_000, TW_BASE_ATK = 24_000;
    // [2026-11-23] "탑 100층까지" -- 51~100층 몬스터는 TYPES 맨 끝(악마/혼돈 몬스터 뒤)에 붙인다(앞 번호가 바뀌지 않게). 51층부터 층마다 체력 x1.05 / 공격 x1.04
    //  (31~50층의 x1.08 / x1.06을 이어 가면 89·99층 수문장 체력이 int를 넘는다 -- 99층 니드호그 약 18.6억). 수문장 체력은 TW_BOSS_HP_CAP을 넘지 않게.
    static final int TW_GEN_TOP = 100;
    // [2026-11-24] "탑 91층 몬스터를 1분 안에 잡게" -- 51층부터 층마다 체력 x1.09 -> x1.026, 공격 x1.08 -> x1.02(91층 방 몬스터: 체력 6.5억 -> 약 5,400만, 공격 426만 -> 약 41만).
    //  경험치는 예전 곡선(TW_HP_UP51_EXP) 그대로 -- 체력을 낮춘 만큼 보상이 줄지 않게.
    static final double TW_HP_UP51 = 1.026, TW_ATK_UP51 = 1.02, TW_HP_UP51_EXP = 1.09, TW_BOSS_HP_CAP = 2_000_000_000d; // [2026-11-23] 같은 날 "난이도는 어렵게" -- x1.05/x1.04 -> x1.07/x1.06, 수문장 공격 x1.25 -> TW_BOSS_ATK51
    //  [2026-11-23] 다시 "50층 이상은 많이 어렵게" -- x1.07/x1.06 -> x1.09/x1.08, 수문장 공격 x1.5 -> x2. 수문장 체력이 int 상한(TW_BOSS_HP_CAP)을 넘는 층(79층~)은
    //  넘는 만큼 받는 피해를 줄인다(Type.armor = 상한 / 원래 체력 -- 99층 니드호그 약 1/6). 같은 날 "50층 이상은 원거리 공격도 꼭" -- 51층부터 방 몬스터·수문장 모두 원거리.
    static final double TW_BOSS_ATK51 = 2.0;
    static final double TW_EASE_30 = 0.92; // [2026-11-17]
    static final double TW_HP_UP = 1.04, TW_ATK_UP = 1.03, TW_HP_UP31 = 1.08, TW_ATK_UP31 = 1.06, TW_BOSS_HP = 9, TW_BOSS_ATK = 1.25;
    static int[][] TW_MOB_IDX; // 초기값 없이(TYPES를 만들 때 withTowerFloors가 채운다 -- 여기서 다시 넣으면 덮인다)
    static int[] TW_BOSS_IDX;
    /** [2026-11-24] "59층 기준 Lv.120, 10층마다 5 정도만 오르게(만렙 135~150)" -- 예전 84 + 층 -> 91 + 층/2: 1층 91, 9층 95, 19층 100 ... 59층 120 ... 99층 140(방 셋째 몬스터 +1). */
    public static int twLvAt(int f) { return 91 + f / 2; }
    /** 경험치 기준 체력(51층부터 예전 x1.09 곡선). */
    public static double twExpHpAt(int f) { return twHpAt(Math.min(f, 50)) * Math.pow(TW_HP_UP51_EXP, Math.max(0, f - 50)); }
    public static double twHpAt(int f) { return TW_BASE_HP * Math.pow(TW_HP_UP, Math.min(f, 30) - 1) * Math.pow(TW_HP_UP31, Math.max(0, Math.min(f, 50) - 30)) * Math.pow(TW_HP_UP51, Math.max(0, f - 50)); }
    public static double twAtkAt(int f) { return TW_BASE_ATK * Math.pow(TW_ATK_UP, Math.min(f, 30) - 1) * Math.pow(TW_ATK_UP31, Math.max(0, Math.min(f, 50) - 30)) * Math.pow(TW_ATK_UP51, Math.max(0, f - 50)); }
    // ---- [2026-11-17] 로드맵 -- 악마 단계(들판 2 = Lv.105, 들판 3 = Lv.115, 최후의 방어선 = Lv.125): "레벨 10 차이는 엄청나다 -- 공격력 2배 이상, 체력 2.5배 이상, 경험치 1.5배 이상".
    //  들판 1(기존 넷)에서 단계마다 체력 x2.5 / 공격 x2 / 경험치 x1.5, 레벨 +10. DEMON_IDX[단계*4 + 종류(임프/검사/마도사/발록)].
    static final double DEMON_HP_UP = 2.5, DEMON_ATK_UP = 2.0, DEMON_EXP_UP = 1.5;
    static int[] DEMON_IDX;
    //  혼돈스러운 마계 -- 원래 몬스터(Lv.80 이상 보스·일반, 거룡 포함)의 그림, 이름 "악마화된 ...", 악마 기술(순간이동/지옥불).
    //  [2026-11-17] 처음엔 원래 수치 x50이었다가 같은 날 "몬스터와 보스를 Lv.135에 맞게, 보스급은 3배 더 강하게" -- 모두 같은 Lv.135 수치
    //  (최후의 방어선 마왕군 악마 검사 Lv.134 = 체력 6,094만 / 공격 36만 / 경험치 410만), 원래 보스였으면 체력·공격·경험치 x3.
    static final int CHAOS_LV = 135;
    static final double CHAOS_HP = 60_937_500, CHAOS_ATK = 360_000, CHAOS_EXP = 4_100_515, CHAOS_BOSS_MUL = 3;
    public static int[] CHAOS_IDX;
    /** [2026-12-07] 맨 끝에 붙이는 종류(가라앉은 왕국 + 이무기 + 모래에 묻힌 유적) -- 앞 종류들의 번호(BRW<종류> 보상 횟수 등 DB에 남는 번호)가 밀리지 않게. */
    private static List<Type> withSunken(List<Type> base) {
        List<Type> l = new ArrayList<>(base);
        // [2026-12-07] 가라앉은 왕국(최상위 사냥터 -- 층마다 강해진다, 바다 몬스터 Lv.109~112 · 악마 Lv.100~115보다 위). 1층 Lv.150~152 / 2층 155~157 / 3층 160~162([2026-12-08] "용궁 뒷길 몬스터 레벨 +30" -- 120~132에서), 2분 뒤 다시
        l.add(new Type("물에 잠긴 도깨비", 26, "human", "#3a7a9a", S5MineMap.SUNKEN1).fix(5_000_000, 62_000).expx(55).showLv(150).el(7).respawn(120_000L));
        l.add(new Type("해골 수군", 26, "human", "#d8d4c4", S5MineMap.SUNKEN1).fix(4_600_000, 66_000).expx(52).showLv(151).el(7).respawn(120_000L));
        l.add(new Type("전기뱀장어", 26, "snake", "#e8d84a", S5MineMap.SUNKEN1).fix(4_200_000, 64_000).expx(50).showLv(152).el(2).asRanged().respawn(120_000L));
        l.add(new Type("왕궁 수문장 망령", 26, "human", "#5a8a7a", S5MineMap.SUNKEN2).fix(7_200_000, 72_000).expx(66).showLv(155).el(7).respawn(120_000L));
        l.add(new Type("청동 거북 병사", 26, "quad", "#6a8a5a", S5MineMap.SUNKEN2).fix(8_000_000, 68_000).expx(68).showLv(156).el(3).respawn(120_000L));
        l.add(new Type("심해 아귀", 26, "blob", "#2a3a52", S5MineMap.SUNKEN2).fix(6_600_000, 76_000).expx(64).showLv(157).el(3).asFirstStrike().respawn(120_000L));
        l.add(new Type("물귀신", 26, "flyer", "#9ad0d8", S5MineMap.SUNKEN3).fix(9_000_000, 84_000).expx(80).showLv(160).el(7).asFirstStrike().respawn(120_000L));
        l.add(new Type("새끼 이무기", 26, "snake", "#3a6a5a", S5MineMap.SUNKEN3).fix(10_500_000, 80_000).expx(84).showLv(161).el(3).respawn(120_000L));
        l.add(new Type("심연 아귀", 26, "blob", "#141c2a", S5MineMap.SUNKEN3).fix(9_800_000, 88_000).expx(82).showLv(162).el(3).asRanged().respawn(120_000L));
        // [2026-12-07] 이무기의 굴 보스 -- 용이 되려고 용왕의 여의주를 훔친 이무기(물, Lv.140, 소환사로 부른다 -- 보로네오/크라켄처럼)
        // [2026-12-08] "이무기 체력 세 배로"(7억 -> 21억) -- int 체력이라 탑 수문장처럼 상한(TW_BOSS_HP_CAP 20억)까지만 막대에 두고 넘는 만큼은 받는 피해로(armor = 20억 / 21억)
        Type imugi = new Type("이무기", 26, "human", "#2f6a5a").asBoss().foot(3) /* [2026-12-08] 3x3 */.fix((int) TW_BOSS_HP_CAP /* [2026-12-08] 체력 2배(3.5억 -> 7억) -> 같은 날 세 배(21억), 공격력은 그대로 */, 330_000).expx(80).showLv(165) /* [2026-12-08] 140 -> 165(가라앉은 왕국 몬스터 Lv.150~162보다 위) */.el(3).asRanged().respawn(60 * 60_000L);
        imugi.armor = TW_BOSS_HP_CAP / 2_100_000_000d; // 받는 피해 x0.952 = 실제 체력 21억
        l.add(imugi);
        // [2026-12-07] 모래에 묻힌 유적(1인) -- 유적을 지키는 것들(Lv.130~134 -- [2026-12-09] "유적 내 몬스터 레벨 130대로"(90~94에서), 땅 / 어둠), 1분 뒤 다시
        l.add(new Type("모래 스카라베", 26, "crab", "#2a6a8a", S5MineMap.SAND_RUIN, S5MineMap.SAND_RUIN_L).fix(1_200_000, 22_000).expx(18).showLv(130).el(1).respawn(60_000L));
        l.add(new Type("유적 수호 석상", 26, "human", "#b8a070", S5MineMap.SAND_RUIN, S5MineMap.SAND_RUIN_L).fix(1_800_000, 24_000).expx(22).showLv(132).el(1).respawn(60_000L));
        l.add(new Type("붕대 미라 병사", 26, "human", "#d8ccaa", S5MineMap.SAND_RUIN, S5MineMap.SAND_RUIN_L).fix(1_500_000, 26_000).expx(20).showLv(134).el(7).respawn(60_000L));
        // [2026-12-08] 거대한 사막(엘프 마을 서쪽 사냥터) -- Lv.100~106(모래에 묻힌 유적 90~94와 가라앉은 왕국 120~ 사이), 1분 뒤 다시
        l.add(new Type("선인장 괴물", 26, "blob", "#3a8a3a", S5MineMap.GREAT_DESERT).fix(2_400_000, 30_000).expx(26).showLv(100).el(1).respawn(60_000L));
        l.add(new Type("모래바람 도적", 26, "human", "#b8783a", S5MineMap.GREAT_DESERT).fix(2_200_000, 36_000).expx(28).showLv(102).el(5).respawn(60_000L));
        l.add(new Type("거대 독전갈", 26, "crab", "#a8501a", S5MineMap.GREAT_DESERT).fix(2_900_000, 38_000).expx(31).showLv(104).el(1).respawn(60_000L));
        l.add(new Type("모래 벌레", 26, "snake", "#c8a060", S5MineMap.GREAT_DESERT).fix(3_400_000, 40_000).expx(34).showLv(106).el(1).respawn(60_000L));
        // [2026-12-08] "북쪽 바다에 해적왕이 출몰 -- 해상전투, 화포선으로만 공격" -- 해적선을 탄 해적왕(4x4, 북쪽 바다를 돈다, 쓰러지면 1시간 뒤 다시)
        l.add(new Type("해적왕", 26, "human", "#2a2a3a").asBoss().asStay().foot(4).fix(250_000_000, 260_000).expx(60).showLv(118).el(3).asRanged().respawn(60 * 60_000L)); // [2026-12-08] 체력 = 15단계 화포(140만) x 3명 x 60방(3분)
        // [2026-12-08] "해적왕 주변 해적들도 배 탄 해적들로, 화포로만 피격" -- 화포 존(S5MineMap.NS_GUN_ZONE) 안 제자리에서 총을 쏜다(3분 뒤 다시)
        l.add(new Type("해적 쾌속선", 26, "human", "#5a3a22").asStay().asRanged().fix(5_000_000, 42_000).expx(40).showLv(113).respawn(180_000L));
        l.add(new Type("해적 포격선", 26, "human", "#3a2a1a").asStay().asRanged().fix(8_000_000, 52_000).expx(60).showLv(116).respawn(180_000L));
        // [2026-12-09] "해적왕이 갈매기도 소환(2마리), 2x1 크기" -- 해적왕이 부르는 졸개(평소엔 없음), 물 위를 날아 쫓아와 쪼는다. 화포로만(북쪽 바다 전체 화포 존). 맨 끝(앞 번호 그대로)
        l.add(new Type("갈매기", 26, "flyer", "#f4f4f0").fix(3_000_000, 38_000).expx(5).showLv(112).el(3).asMinion().asFirstStrike());
        // [2026-12-10] "각성 거룡 -- 불새 소환(시안 승인, 64x64)" -- 각성 거룡이 부르는 졸개(평소엔 없음), 불바다 위를 날아 배를 쫓는다. 화포로만 잡힌다(mineCannonOnly).
        l.add(new Type("불새", 26, "flyer", "#ff7a1a").fix(4_000_000, 40_000).expx(5).showLv(120).el(6).asMinion().asFirstStrike());
        // [2026-12-16] "각성 파라오 미라 -- 모래 폭풍 때 미라 병사 넷" -- 평소엔 없고 각성 미라가 부른다(때릴 수 있음, 처치 보상 없음 -- minion)
        l.add(new Type("미라 병사", 26, "human", "#d8c8a0").fix(30_000_000, 150_000).expx(5).showLv(165).el(7).asMinion().asFirstStrike());
        // [2026-12-16] "진하피 체력 50% -- 나무 괴물(불 · 번개만 맞음)", "진미라 체력 50% -- 땅으로 숨고 오시리스 · 세트로 분할(둘을 함께 잡아야)" (시안 승인, 64x64) -- 각성 보스가 부르는 2x2 졸개(평소엔 없음, 처치 보상 없음)
        l.add(new Type("나무 괴물", 26, "human", "#5a3a1a").fix(440_000_000 /* [2026-12-17] 체력 2.2배 */, 300_000).expx(5).showLv(160).el(1).minionOnly().asStay().foot(4)); // [2026-12-16] 같은 날 "4x4로 크게"
        l.add(new Type("오시리스", 26, "human", "#3a8a4a").fix(825_000_000 /* [2026-12-17] 체력 2.2배 */, 420_000 /* [2026-12-17] 공격력 +20% */).expx(5).showLv(160).el(8).minionOnly().foot(2));
        l.add(new Type("세트", 26, "human", "#9a2a1a").fix(825_000_000 /* [2026-12-17] 체력 2.2배 */, 480_000 /* [2026-12-17] 공격력 +20% */).expx(5).showLv(160).el(7).minionOnly().foot(2));
        return l;
    }
    private static List<Type> withTowerFloors(List<Type> base) {
        // TYPES보다 뒤에 적힌 static 배열은 이때 아직 null이라 여기 지역 변수로
        final String[][][] TW_BLOCK_MOBS = {
            { { "탑 수호병", "human", "#8a8a9a" }, { "돌 가고일", "flyer", "#7a7a7a" }, { "마력 인형", "human", "#b07ad8" } },
            { { "탑 기사", "human", "#a8b8c8" }, { "그림자 마법사", "human", "#4a3a6a" }, { "강철 늑대", "quad", "#9aa8b8" } },
            { { "타락 천사", "flyer", "#f0e0a0" }, { "심연 마도사", "human", "#5a2a8a" }, { "흑요석 골렘", "human", "#2a2a3a" } },
            { { "화염 정령", "flyer", "#ff7a2a" }, { "용암 기사", "human", "#c8401a" }, { "불꽃 사냥개", "quad", "#e85a1a" } },
            { { "서리 망령", "flyer", "#a8e0ff" }, { "빙결 기사", "human", "#6aa8d8" }, { "설원 늑대", "quad", "#d8f0ff" } },
            // [2026-11-23] 51~100층
            { { "심연 기사", "human", "#2a3a6a" }, { "심해 망령", "flyer", "#3a7a9a" }, { "심연 촉수", "blob", "#2a5a5a" } },
            { { "차원 균열체", "blob", "#8a4ad8" }, { "공허 사냥꾼", "quad", "#4a2a6a" }, { "시간 술사", "human", "#b8a8ff" } },
            { { "천공 수호자", "human", "#e8e0b0" }, { "하늘 그리폰", "flyer", "#d8b060" }, { "빛의 정령", "flyer", "#fff8c0" } },
            { { "비룡", "flyer", "#7a9a5a" }, { "용인 전사", "human", "#5a8a3a" }, { "고룡의 권속", "snake", "#3a6a4a" } },
            { { "종말의 기사", "human", "#4a0a1a" }, { "멸망의 사도", "human", "#6a0a4a" }, { "마룡의 그림자", "flyer", "#2a0a3a" } } };
        final String[][] TW_BLOCK_BOSS = { { "하수구의 지배자 라텔", "quad", "#4a4a52", "7" }, { "폐광의 검은 갱도왕", "human", "#2a2a30", "1" }, { "늪지 여왕 히드라", "snake", "#3a8a5a", "3" },
            { "화산의 심장 이프리트", "human", "#ff6a1a", "6" }, { "빙하의 폭군 프로스트자이언트", "human", "#8ad8ff", "4" }, // [2026-11-23] 속성 없던 둘 -- 불 / 얼음
            // [2026-11-23] 59~99층 수문장(시즌5 구역 보스 이름 -- TOWER_BOSS_NAMES), 속성: 물 / 무 / 빛 / 불 / 어둠
            { "심연의 대공 모르드레드", "human", "#2a1a5a", "3" }, { "차원의 파괴자 아자토스", "blob", "#5a1a8a", "-1" }, { "천공의 대천사 세라핌", "flyer", "#fff0b0", "8" },
            { "고룡 바하무트", "demon", "#c0c8d8", "6" }, { "종말의 마룡왕 니드호그", "demon", "#1a0a1a", "7" } };
        List<Type> l = new java.util.ArrayList<>(base);
        int[][] mi = new int[TW_GEN_TOP + 1][];
        int[] bi = new int[TW_GEN_TOP + 1];
        java.util.Arrays.fill(bi, -1);
        for (int f = 1; f <= TW_GEN_FLOORS; f++) twGenFloor(l, f, mi, bi, TW_BLOCK_MOBS, TW_BLOCK_BOSS);
        TW_MOB_IDX = mi; TW_BOSS_IDX = bi;
        withDemonChaos(base, l);
        for (int f = TW_GEN_FLOORS + 1; f <= TW_GEN_TOP; f++) twGenFloor(l, f, mi, bi, TW_BLOCK_MOBS, TW_BLOCK_BOSS); // [2026-11-23] 51~100층(맨 끝)
        // [2026-11-23] 최강다람쥐(다람쥐 굴 셋 -- 굴마다 한 마리, 맨 끝) -- 이벤트 보스: 체력 하피 여왕 x3, 번개 속성, 원거리, 제자리(번개처럼 순간 이동은 S55MineServiceImpl.mineSqTurn)
        for (int i = 0; i < 1; i++) l.add(new Type("최강다람쥐", 26, "quad", "#c8782a").asBoss().strong(9.0, 1.1).showLv(115).sqDyn() /* [2026-11-24] 원거리 기본 공격 없음, 제자리 대신 3배 빠르게 쫓아온다 */ .el(2));
        // [2026-12-01] 신규 보스(맨 끝 -- 앞 번호가 바뀌지 않게, 보스 보상 기록 BRW<번호>도 그대로): "보로네오(Lv.125, 체력 3억/공격 38만)보다 강하게, Lv.145"
        //  몰락한 용병왕 -- 들판(S5MineMap.DK_HOSTS)마다 하나(옮겨 다닐 때 그 들판 것이 나온다), 언데드 용병 -- 언데드 땅에서 깨어나는 Lv.145 졸개(겹쳐 덤빈다, 검기 3배),
        //  호수 대왕 메기 -- 고요한 호수, 새끼 메기 -- 흙탕물의 가짜 거품에 걸리면.
        for (int i = 0; i < DK_N; i++) l.add(new Type("몰락한 용병왕", 26, "human", "#3a2a30").asBoss().asStay().fix(840_000_000 /* [2026-12-02] 체력 2배(12억) 뒤 30% 너프 */, 450_000).expx(150).showLv(145).el(7).respawn(60 * 60_000L).nb(1));
        { Type u = new Type("언데드 용병", 26, "human", "#d8d0b8").fix(12_000_000, 45_000) /* [2026-12-02] 체력 10배 */.expx(1).showLv(145).el(7).asMinion().asFirstStrike().nb(2); u.auraTaken = 3.0; l.add(u); }
        l.add(new Type("호수 대왕 메기", 26, "human", "#4e6040").asBoss().asStay().foot(3) /* [2026-12-02] 3x3 */.fix(768_000_000 /* [2026-12-02] 체력 2배 -> 같은 날 20% 너프, [2026-12-09] x1.2(6.4억 -> 7.68억) */, 420_000).expx(100).showLv(145).el(3).respawn(60 * 60_000L).nb(3));
        l.add(new Type("새끼 메기", 26, "blob", "#5a6a40").fix(3_000_000, 60_000).expx(3).showLv(140).el(3).asMinion().asFirstStrike().nb(4));
        // [2026-12-02] 몰락한 용병왕이 바깥 사냥터도 떠돈다 -- 맵마다 하나 더(맨 끝, 앞 번호 그대로). 순서 = S5MineMap.DK_HOSTS 7번째부터.
        for (int i = DK_N; i < DK_N_ALL; i++) l.add(new Type("몰락한 용병왕", 26, "human", "#3a2a30").asBoss().asStay().fix(840_000_000, 450_000).expx(150).showLv(145).el(7).respawn(60 * 60_000L).nb(1));
        return l;
    }
    /** 탑 f층 몬스터(방 몬스터 셋 또는 수문장)를 l 끝에 붙이고 번호를 mi/bi에 적는다. */
    private static void twGenFloor(List<Type> l, int f, int[][] mi, int[] bi, String[][][] TW_BLOCK_MOBS, String[][] TW_BLOCK_BOSS) {
        {
            int blk = Math.min(TW_BLOCK_MOBS.length - 1, (f - 1) / 10);
            double hp = twHpAt(f), atk = twAtkAt(f), ease = f <= 30 ? TW_EASE_30 : 1.0, hpE = hp * ease, atkE = atk * ease; // [2026-11-17] "탑 30층 이하는 난이도 좀 낮춰줘(아주 조금만)" -- 체력/공격 x0.92(경험치는 그대로)
            if (f % 10 == 9) {
                String[] b = TW_BLOCK_BOSS[Math.min(TW_BLOCK_BOSS.length - 1, blk)];
                int bh = (int) Math.min(TW_BOSS_HP_CAP, Math.round(hpE * TW_BOSS_HP));
                Type t = new Type(b[0], 24, b[1], b[2]).asBoss().fix(bh, (int) Math.round(atkE * (f > TW_GEN_FLOORS ? TW_BOSS_ATK51 : TW_BOSS_ATK))).expx(twExpHpAt(f) * TW_BOSS_HP / TW_BASE_HP).showLv(twLvAt(f)).respawn(60_000L); // [2026-11-24] 경험치는 예전 곡선
                if (f > TW_GEN_FLOORS) { t.asRanged(); if (hpE * TW_BOSS_HP > TW_BOSS_HP_CAP) t.armor = TW_BOSS_HP_CAP / (hpE * TW_BOSS_HP); } // [2026-11-23] 원거리 + 상한 넘는 체력은 갑피로
                if (!"-1".equals(b[3])) t.el(Integer.parseInt(b[3]));
                bi[f] = l.size(); l.add(t);
            } else if (f % 10 != 0) {
                mi[f] = new int[3];
                for (int k = 0; k < 3; k++) {
                    String[] d = TW_BLOCK_MOBS[blk][k];
                    double hk = hp * (k == 2 ? 1.1 : 1.0), hx = twExpHpAt(f) * (k == 2 ? 1.1 : 1.0); // [2026-11-24] 경험치는 예전 곡선
                    Type t = new Type(d[0], 24, d[1], d[2]).asTower().fix((int) Math.round(hk * ease), (int) Math.round(atkE)).expx(15 * hx / TW_BASE_HP).showLv(twLvAt(f) + (k == 2 ? 1 : 0));
                    if (f > TW_GEN_FLOORS) t.asRanged(); // [2026-11-23] 51층부터 방 몬스터도 모두 원거리
                    mi[f][k] = l.size(); l.add(t);
                }
            }
        }
    }
    /** 악마 단계 + 악마화된 몬스터(혼돈스러운 마계)를 l 끝에 붙인다. */
    private static void withDemonChaos(List<Type> base, List<Type> l) {
        // 악마 단계
        final String[] dn = { "지옥불 임프", "악마 검사", "심연의 마도사", "발록" };
        final String[][] tn = { null, { "상급 지옥불 임프", "상급 악마 검사", "상급 심연의 마도사", "상급 발록" }, { "최상급 지옥불 임프", "최상급 악마 검사", "최상급 심연의 마도사", "최상급 발록" },
            { "마왕군 지옥불 임프", "마왕군 악마 검사", "마왕군 심연의 마도사", "마왕군 대장 발록" } };
        final String[][] tc = { null, { "#e8401a", "#9a102a", "#7a1ab8", "#5a0808" }, { "#ff2a10", "#6a0820", "#4a10a0", "#300404" }, { "#c81aa8", "#3a0418", "#2a0870", "#1a0210" } };
        int[] di = new int[16];
        for (int k = 0; k < 4; k++) for (int i = 0; i < base.size(); i++) if (base.get(i).name.equals(dn[k])) { di[k] = i; base.get(i).demonTier = 0; }
        for (int tier = 1; tier <= 3; tier++) for (int k = 0; k < 4; k++) {
            Type b = l.get(di[k]);
            double hm = Math.pow(DEMON_HP_UP, tier), am = Math.pow(DEMON_ATK_UP, tier), em = Math.pow(DEMON_EXP_UP, tier);
            Type t = new Type(tn[tier][k], b.tier, b.kind, tc[tier][k]).asDemon().fix((int) Math.min(Integer.MAX_VALUE, Math.round(b.hpFix * hm)), (int) Math.round(b.atkFix * am)).expx(b.expMul * em).showLv(b.lvShow + 10 * tier).el(b.elem).respawn(b.respawnOverride);
            t.ranged = b.ranged; t.demonTier = tier;
            di[tier * 4 + k] = l.size(); l.add(t);
        }
        DEMON_IDX = di;
        // 악마화된 몬스터
        List<Integer> ci = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Type b : base) {
            if (b.dummy || b.sim || b.clone || b.minion || b.noReward || b.demon || b.lv() < 80 || !seen.add(b.name)) continue; // Lv.80 이상만(약한 보스가 50배여도 너무 쉬워 신화 장비를 쉽게 얻지 않게)
            long hp = Math.round(CHAOS_HP * (b.boss ? CHAOS_BOSS_MUL : 1)), atk = Math.round(CHAOS_ATK * (b.boss ? CHAOS_BOSS_MUL : 1)); // [2026-11-17] "Lv.135에 맞게, 보스급은 3배"
            Type t = new Type("악마화된 " + b.name, b.tier, b.kind, b.color).fix((int) hp, (int) atk).showLv(Math.max(CHAOS_LV, b.lv())).el(b.elem());
            t.minion = true; t.chaos = true; t.chaosBoss = b.boss; t.src = b.name; t.demon = true; t.firstStrike = true; t.ranged = b.ranged; t.demonTier = 3; t.footN = b.boss ? 2 : 0;
            t.hpMul = 1; t.expMul = CHAOS_EXP * (b.boss ? CHAOS_BOSS_MUL : 1) / (6 * Math.pow(1.40, b.tier - 1)); // exp() = 6 x 1.4^(단계-1) x hpMul x expMul = CHAOS_EXP(보스 x3)
            ci.add(l.size()); l.add(t);
        }
        CHAOS_IDX = new int[ci.size()];
        for (int i = 0; i < ci.size(); i++) CHAOS_IDX[i] = ci.get(i);
    }

    static final String[] DEMON_NAMES = { "지옥불 임프", "악마 검사", "심연의 마도사", "발록" }; // [2026-11-16] S5MineMap.fixedMobs의 종류 번호
    static int indexOf(String name) { // [2026-12-16] 패키지 공개(혼돈 몬스터 본디 종류)
        for (int i = 0; i < TYPES.size(); i++) if (TYPES.get(i).name.equals(name)) return i;
        throw new IllegalStateException("mob type " + name);
    }

    /** 그 칸의 몬스터 단계(0 = 몬스터 없음). 평원은 마을에서 멀수록 강하다. */
    static int tierAt(S5MineMap m, int x, int y) {
        switch (m.id) {
            case S5MineMap.FIELD: {
                double d = Math.hypot(x - m.spawnX, y - m.spawnY);
                return d < 40 ? 1 : d < 68 ? 2 : d < 98 ? 3 : 4;
            }
            case S5MineMap.BEACH: return y < m.h * 0.35 ? 3 : 4;
            case S5MineMap.DESERT: return y > m.h * 0.6 ? 4 : y > m.h * 0.3 ? 5 : 6;
            case S5MineMap.CAVE1: {
                int d = Math.abs(x - m.spawnX) + Math.abs(y - m.spawnY); // 입구(아래 가운데)에서 멀수록
                return d < 40 ? 4 : d < 75 ? 5 : 6;
            }
            case S5MineMap.DUNGEON: return 2;
            case S5MineMap.CASTLE: return S5MineMap.inRect(S5MineMap.CASTLE_KEEP, x, y) ? 8 : S5MineMap.inRect(S5MineMap.CASTLE_WALL, x, y) ? 7 : 6;
            case S5MineMap.ISLAND: return Math.hypot(x - m.spawnX, y - m.spawnY) < 30 ? 5 : 6;
            case S5MineMap.NORTH: return y > m.h * 0.66 ? 7 : y > m.h * 0.33 ? 8 : 9;
            case S5MineMap.CAVE2: return Math.abs(x - m.spawnX) + Math.abs(y - m.spawnY) < 40 ? 6 : 7;
            case S5MineMap.CAVE3: return Math.abs(x - m.spawnX) + Math.abs(y - m.spawnY) < 40 ? 8 : 9;
            case S5MineMap.CAVE4: return Math.abs(x - m.spawnX) + Math.abs(y - m.spawnY) < 40 ? 14 : 15; // [2026-10-28] 입구에서 멀수록
            case S5MineMap.SEAROAD: return y > m.h * 0.5 ? 4 : 5; // 용궁(북쪽)에 가까울수록
            // 왕도(북쪽)에 가까울수록 강하다. 왕도 안은 몬스터 없음(0). [2026-10-27] 6~7단계 -> 9~11단계("사막 횡단 후 왕도까지 더 강하게")
            case S5MineMap.STEPPE: return y > m.h * 0.66 ? 9 : y > m.h * 0.33 ? 10 : 11;
            case S5MineMap.ROYALROAD: return x > m.w * 0.66 ? 19 : x > m.w * 0.33 ? 18 : 17; // [2026-10-27] 설산(동쪽) 쪽일수록 강하다, [2026-10-28] 11~13 -> 17~19
            case S5MineMap.SNOW1: return y > m.h * 0.5 ? 10 : 11; // [2026-10-26] 설산 -- 위로 오를수록 강하다(설산 마을은 없음)
            case S5MineMap.SNOW2: return y > m.h * 0.5 ? 11 : 12;
            case S5MineMap.SNOW3: return y > m.h * 0.5 ? 12 : 13;
            // [2026-10-28] 다도해 -- "다도해 몬스터 레벨 올려줘" 전부 +4단계(본섬 20~21, 신궁 22~24, 섬 20~24, 닌자 두목 25). 본섬은 마을(부두)에서 멀수록, 신궁은 입구에서 멀수록, 섬은 부두(북쪽)에서 남쪽으로 갈수록
            case S5MineMap.ARCHI: return Math.hypot(x - m.spawnX, y - m.spawnY) < 110 ? 20 : 21;
            case S5MineMap.SHRINE: return Math.abs(x - m.spawnX) + Math.abs(y - m.spawnY) < 100 ? 22 : 23; // [2026-10-28] 130x100으로 넓어져 45 -> 100(대부분 18, 맨 위 구석만 19)
            case S5MineMap.SHRINE2: return 23; // [2026-10-28] 층마다 한 단계씩(1층 18 -> 2층 19 -> 3층 20)
            case S5MineMap.SHRINE3: return 24;
            case S5MineMap.ISLE1: return 20;
            case S5MineMap.ISLE2: return y < m.h * 0.5 ? 20 : 21;
            case S5MineMap.ISLE3: return 21;
            case S5MineMap.ISLE4: return y < m.h * 0.5 ? 21 : 22;
            case S5MineMap.ISLE5: return 22;
            case S5MineMap.ISLE6: return 23;
            case S5MineMap.ISLE7: return 24;
            case S5MineMap.SNOWCAVE: return x < m.w * 0.45 ? 11 : 12; // [2026-10-28] 설산 동굴 -- 안쪽(동쪽)일수록
            case S5MineMap.SNOWCAVE2: return 13; // [2026-10-28] 설산 동굴 2층 -- 얼음 골렘
            case S5MineMap.ANTNEST: { // [2026-10-28] 떨어지는 곳(한가운데)에서 멀수록(맵 크기에 비례 -- 200칸: 55 / 100)
                int d = Math.abs(x - m.spawnX) + Math.abs(y - m.spawnY);
                return d < m.w * 0.28 ? 11 : d < m.w / 2 ? 12 : 13;
            }
            case S5MineMap.WESTROAD: { // [2026-11-05] 왕도 서쪽길 -- 왕도 서문(동쪽 끝)에서 멀어질수록 14 -> 23단계(열 구간 고르게)
                double d = Math.hypot(x - m.spawnX, (y - m.spawnY) * 0.5);
                return 14 + Math.min(9, (int) (d * 10 / (m.w - 4)));
            }
            case S5MineMap.SUNKEN1: case S5MineMap.SUNKEN2: case S5MineMap.SUNKEN3: case S5MineMap.SAND_RUIN: case S5MineMap.SAND_RUIN_L /* [2026-12-09] */: case S5MineMap.GREAT_DESERT /* [2026-12-08] */: return 26; // [2026-12-07] 가라앉은 왕국 · 모래에 묻힌 유적(층마다 종류가 다르다 -- 단계는 같고 능력치는 fix)
            case S5MineMap.SNOWROAD: return y > m.h * 0.5 ? 20 : 21; // [2026-10-28] 설산 봉우리 가는 길 -- 봉우리(북쪽) 쪽일수록 강하다. 봉우리는 보스만(0)
            default: return 0;
        }
    }

    /** 맵별 몬스터 밀도(이동 가능 칸 몇 칸에 한 마리). */
    // [2026-10-28] "맵 전체적으로 몹 개체수를 조금 늘려줘" -- 모든 맵 약 25% 더(칸 수 / 마리를 0.8배로).
    // [2026-10-28] "전체 맵 몬스터 개체 2배 정도" -- 모든 맵 칸 수 / 마리를 절반으로(몬스터끼리 4칸 넘게 떨어지는 규칙은 그대로라 빽빽한 맵은 덜 늘 수 있다).
    private static int density(String mapId) {
        switch (mapId) {
        	case S5MineMap.ARCHI:
	        case S5MineMap.ISLE1:
	        case S5MineMap.ISLE2:
	        case S5MineMap.ISLE3:
	        case S5MineMap.ISLE4:
	        case S5MineMap.ISLE5:
	        case S5MineMap.ISLE6:
	        case S5MineMap.ISLE7:
	            return 32;
            case S5MineMap.FIELD: return 80;
            case S5MineMap.DUNGEON: return 128;
            case S5MineMap.CAVE1: return 52;
            case S5MineMap.SNOW1: case S5MineMap.SNOW2: case S5MineMap.SNOW3: return 48; // [2026-10-26] 설산은 빽빽하게
            case S5MineMap.SNOWROAD: return 48; // [2026-10-28] 설산 봉우리 가는 길
            case S5MineMap.SUNKEN1: case S5MineMap.SUNKEN2: case S5MineMap.SUNKEN3: return 56; // [2026-12-07] 가라앉은 왕국
            case S5MineMap.SAND_RUIN: return 22;
            case S5MineMap.SAND_RUIN_L: return 26; // [2026-12-09] 거대한 모래 유적(약 100마리)
            case S5MineMap.GREAT_DESERT: return 60; // [2026-12-08] 거대한 사막(넓어서 약 170마리) // [2026-12-07] 모래에 묻힌 유적(방이 작아 빽빽하게)
            case S5MineMap.WESTROAD: return 18; // [2026-11-05] 왕도 서쪽길 -- 지금까지 중 가장 많이(무리 지어 -- spawnHerd)
            case S5MineMap.ANTNEST: return 45; // [2026-10-28] 개미굴은 굴이 좁아 빽빽하게
            case S5MineMap.SNOWCAVE: return 50; // [2026-10-28] 설산 동굴 박쥐
            case S5MineMap.SNOWCAVE2: return 22; // [2026-10-28] 설산 동굴 2층 -- 광맥 둘레에 얼음 골렘 많이
            case S5MineMap.SHRINE: case S5MineMap.SHRINE2: case S5MineMap.SHRINE3: return 30; // [2026-10-28] 신궁은 닌자가 빽빽하게(수색 임무 100마리, 1~3층)
            default: return 64;
        }
    }

    /** 그 맵/단계에 나오는 종류들(없으면 단계를 낮춰 가며 찾는다). */
    private static List<Integer> typesFor(String mapId, int tier) {
        for (int t = tier; t >= 1; t--) {
            List<Integer> out = new ArrayList<>();
            for (int i = 0; i < TYPES.size(); i++) {
                Type ty = TYPES.get(i);
                if (ty.tier != t) continue;
                for (String mm : ty.maps) if (mm.equals(mapId)) out.add(i);
            }
            if (!out.isEmpty()) return out;
        }
        return Collections.emptyList();
    }

    /** 몬스터가 설 수 있는 칸 -- 이동 가능 칸 중 마을/부두/다리 제외. */
    private static boolean mobCell(char c) {
        return S5MineMap.walkable(c) && c != 'V' && c != 'P' && c != 'H' && c != 'X' && c != 'a'; // [2026-12-07] 공기 방울 위엔 몬스터 없음 // [2026-11-18] 워프 포인트 위엔 몬스터 없음
    }

    /** [2026-11-11] 미궁 방(10x10) -- 그 방 몬스터 한 종류를 네 귀퉁이에 한 마리씩(집 칸 + 둘레 한 칸). */
    static List<S5MineMap.Mob> spawnForestRoom(S5MineMap m, long seed) {
        List<S5MineMap.Mob> out = new ArrayList<>();
        int type = -1;
        for (int i = 0; i < TYPES.size() && type < 0; i++) for (String mm : TYPES.get(i).maps) if (mm.equals(m.id)) { type = i; break; }
        if (type < 0) return out;
        char[][] t = m.terrainGrid();
        for (int[] q : new int[][] { { 2, 2 }, { m.w - 3, 2 }, { 2, m.h - 3 }, { m.w - 3, m.h - 3 } }) {
            List<Integer> cells = new ArrayList<>();
            cells.add(q[1] * m.w + q[0]);
            for (int[] dv : new int[][] { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } }) { int nx = q[0] + dv[0], ny = q[1] + dv[1]; if (nx > 0 && ny > 0 && nx < m.w - 1 && ny < m.h - 1 && mobCell(t[ny][nx])) cells.add(ny * m.w + nx); }
            int[] ca = new int[cells.size()];
            for (int i = 0; i < ca.length; i++) ca[i] = cells.get(i);
            out.add(new S5MineMap.Mob(out.size(), type, q[0], q[1], ca, rankOf(seed, out.size(), TYPES.get(type))));
        }
        return out;
    }

    /** [2026-12-02] 몬스터 배치 + 몰락한 용병왕이 떠도는 바깥 사냥터면 언데드 용병 자리와 용병왕(맨 끝, 맵 가운데에서 가장 가까운 2x2). 악마의 들판은 spawnBase가 넣는다. */
    static List<S5MineMap.Mob> spawn(S5MineMap m, long seed) {
        List<S5MineMap.Mob> fm = spawnBase(m, seed);
        int hi = S5MineMap.dkHostIndex(m.id);
        if (hi < DK_N || hi >= DK_TYPES.length) return fm;
        if (!fm.isEmpty() && TYPES.get(fm.get(fm.size() - 1).type).boss) return fm; // 자기 보스가 있으면 넣지 않는다
        char[][] t = m.terrainGrid();
        int hx = -1, hy = -1, hd = Integer.MAX_VALUE;
        for (int y = 2; y < m.h - 3; y++) for (int x = 2; x < m.w - 3; x++) if (mobCell(t[y][x]) && mobCell(t[y][x + 1]) && mobCell(t[y + 1][x]) && mobCell(t[y + 1][x + 1])) { int d = Math.abs(x - m.w / 2) + Math.abs(y - m.h / 2); if (d < hd) { hd = d; hx = x; hy = y; } }
        if (hx < 0) return fm;
        List<S5MineMap.Mob> o = new ArrayList<>(fm);
        for (int k = 0; k < DK_MINIONS; k++) o.add(new S5MineMap.Mob(o.size(), DK_MINION_TYPE, hx, hy, new int[] { hy * m.w + hx }));
        o.add(new S5MineMap.Mob(o.size(), DK_TYPES[hi], hx, hy, new int[] { hy * m.w + hx }));
        return o;
    }
    static List<S5MineMap.Mob> spawnBase(S5MineMap m, long seed) {
        if (S5MineMap.isForestRoom(m.id)) return spawnForestRoom(m, seed); // [2026-11-11] 두고개식 미궁 방
        if (S5MineMap.SQ_GATE.equals(m.id)) return new ArrayList<>(); // [2026-11-23] 다람쥐 굴 입구 -- 쉼터
        if (S5MineMap.LAKE.equals(m.id)) return spawnLake(m); // [2026-12-01] 호수 대왕 메기
        if (S5MineMap.isMithril(m.id)) return new ArrayList<>(); // [2026-11-30] 호수(낚시) · 미스릴 광산(1분 채광) -- 몬스터 없음
        if (S5MineMap.towerBossGate(m.id)) return new ArrayList<>(); // [2026-11-24] 수문장 층 입구 방
        if (S5MineMap.isSqDen(m.id)) { List<S5MineMap.Mob> sq = new ArrayList<>(); sq.add(new S5MineMap.Mob(0, SQ_TYPES[S5MineMap.sqDenIndex(m.id)], m.bossX(), m.bossY(), new int[] { m.bossY() * m.w + m.bossX() })); return sq; } // [2026-11-23] 다람쥐 굴 -- 최강다람쥐만
        if (m.twSpots() != null) { // [2026-11-15] 탑 방 -- 그 구역 몬스터 셋이 한 자리씩(평소엔 없음 -- 전투방이 되면 하나가 깨어난다, S55MineServiceImpl.mineTowerNext)
            List<S5MineMap.Mob> tw = new ArrayList<>();
            int twf = S5MineMap.towerFloor(m.id); // [2026-11-17] 층마다 따로 만든 몬스터
            for (int k = 0; k < m.twSpots().length; k++) { int[] sp = m.twSpots()[k]; tw.add(new S5MineMap.Mob(k, towerMobType(twf, k), sp[0], sp[1], new int[] { sp[1] * m.w + sp[0] })); }
            return tw;
        }
        if (m.chaosSpot() != null) { // [2026-11-17] 혼돈스러운 마계 -- 악마화된 몬스터가 모두 한 자리에(평소엔 없음, 들어올 때 하나가 깨어난다)
            List<S5MineMap.Mob> cm = new ArrayList<>();
            int[] sp = m.chaosSpot();
            for (int k = 0; k < CHAOS_IDX.length; k++) cm.add(new S5MineMap.Mob(k, CHAOS_IDX[k], sp[0], sp[1], new int[] { sp[1] * m.w + sp[0] }));
            return cm;
        }
        if (m.fixedMobs() != null) { // [2026-11-16] 악마의 들판 -- 자리와 종류가 정해져 있다(집 칸 + 둘레 한 칸)
            List<S5MineMap.Mob> fm = new ArrayList<>();
            char[][] ft = m.terrainGrid();
            for (int[] q : m.fixedMobs()) {
                List<Integer> cells = new ArrayList<>();
                cells.add(q[1] * m.w + q[0]);
                for (int[] dv : new int[][] { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } }) { int nx = q[0] + dv[0], ny = q[1] + dv[1]; if (nx > 0 && ny > 0 && nx < m.w - 1 && ny < m.h - 1 && mobCell(ft[ny][nx])) cells.add(ny * m.w + nx); }
                int[] ca = new int[cells.size()];
                for (int i = 0; i < ca.length; i++) ca[i] = cells.get(i);
                fm.add(new S5MineMap.Mob(fm.size(), DEMON_IDX[q[2]], q[0], q[1], ca)); // [2026-11-17] 단계*4 + 종류
            }
            if (m.bossX() >= 0) for (int k = 0; k < 2; k++) { int mx = m.bossX() + (k == 0 ? -3 : 4), my = m.bossY() + 1; fm.add(new S5MineMap.Mob(fm.size(), BORO_MINION_TYPE, mx, my, new int[] { my * m.w + mx })); } // [2026-11-17] 소환 악마 자리 둘(평소엔 없음)
            if (m.bossX() >= 0) { // [2026-11-17] 최후의 방어선 -- 심판자 보로네오(목록 맨 끝, 집 둘레 BOSS_ROAM칸 안을 거닌다)
                List<Integer> bc = new ArrayList<>();
                bc.add(m.bossY() * m.w + m.bossX());
                for (int dy = -BOSS_ROAM; dy <= BOSS_ROAM; dy++) for (int dx = -BOSS_ROAM; dx <= BOSS_ROAM; dx++) {
                    int nx = m.bossX() + dx, ny = m.bossY() + dy;
                    if ((dx != 0 || dy != 0) && Math.abs(dx) + Math.abs(dy) <= BOSS_ROAM && nx > 1 && ny > 1 && nx < m.w - 2 && ny < m.h - 2 && mobCell(ft[ny][nx]) && mobCell(ft[ny][nx + 1]) && mobCell(ft[ny + 1][nx]) && mobCell(ft[ny + 1][nx + 1])) bc.add(ny * m.w + nx);
                }
                int[] ba = new int[bc.size()];
                for (int i = 0; i < ba.length; i++) ba[i] = bc.get(i);
                fm.add(new S5MineMap.Mob(fm.size(), BORO_BOSS_TYPE, m.bossX(), m.bossY(), ba));
            }
            if (S5MineMap.dkHostIndex(m.id) >= 0) { // [2026-12-01] 몰락한 용병왕이 떠도는 들판 -- 언데드 용병 자리(평소엔 없음 -- 언데드 땅에서 깨어난다) + 용병왕(맨 끝, 들판 가운데 2x2에서 출발)
                int hx = -1, hy = -1, hd = Integer.MAX_VALUE;
                for (int y = 2; y < m.h - 3; y++) for (int x = 2; x < m.w - 3; x++) if (mobCell(ft[y][x]) && mobCell(ft[y][x + 1]) && mobCell(ft[y + 1][x]) && mobCell(ft[y + 1][x + 1])) { int d = Math.abs(x - m.w / 2) + Math.abs(y - m.h / 2); if (d < hd) { hd = d; hx = x; hy = y; } }
                if (hx >= 0) {
                    for (int k = 0; k < DK_MINIONS; k++) fm.add(new S5MineMap.Mob(fm.size(), DK_MINION_TYPE, hx, hy, new int[] { hy * m.w + hx }));
                    fm.add(new S5MineMap.Mob(fm.size(), DK_TYPES[S5MineMap.dkHostIndex(m.id)], hx, hy, new int[] { hy * m.w + hx }));
                }
            }
            return fm;
        }
        if (S5MineMap.OPEN_SEA.equals(m.id)) return spawnSea(m, seed); // [2026-11-18] 바다 위
        if (S5MineMap.DESERT_DOCK.equals(m.id)) return new ArrayList<>(); // [2026-12-08] 사막 나루터 -- 몬스터 없음
        if (S5MineMap.NORTH_SEA.equals(m.id)) return spawnNorthSea(m, seed); // [2026-12-08] 해적 + 바다 몬스터(화포 존 밖) + 해적왕(맨 뒤)
        if (S5MineMap.SEAROAD.equals(m.id)) return new ArrayList<>(); // [2026-10-28] "바닷길에 몬스터 없게" (바닷길 몬스터 종류는 순번 때문에 목록에 남겨 둔다)
        char[][] t = m.terrainGrid();
        Random r = new Random(seed);
        List<int[]> cand = new ArrayList<>();
        int walk = 0;
        for (int y = 1; y < m.h - 1; y++) for (int x = 1; x < m.w - 1; x++) {
            if (!S5MineMap.walkable(t[y][x])) continue;
            walk++;
            if (!mobCell(t[y][x]) || Math.abs(x - m.spawnX) + Math.abs(y - m.spawnY) < 9) continue;
            if (m.dockX() >= 0 && Math.abs(x - m.dockX()) + Math.abs(y - m.dockY()) < 9) continue;
            boolean nearGate = m.nearSafe(x, y, 1); // [2026-10-26] 모닥불(안전지대) 근처엔 몬스터를 두지 않는다
            for (S5MineMap.Portal p : m.portals) if (Math.abs(x - p.x) + Math.abs(y - p.y) < 5) { nearGate = true; break; }
            for (S5MineMap.Npc n : m.npcs()) if (Math.abs(x - n.x) + Math.abs(y - n.y) < 5) { nearGate = true; break; }
            if (!nearGate) cand.add(new int[] { x, y });
        }
        if (S5MineMap.SNOWCAVE2.equals(m.id)) cand.removeIf(c -> !nearVein(t, c[0], c[1], 2)); // [2026-10-28] 골렘은 광맥 둘레(2칸)에만
        Collections.shuffle(cand, r);
        int want = walk / density(m.id);
        if (S5MineMap.WESTROAD.equals(m.id)) return spawnHerd(m, t, r, cand, want, seed); // [2026-11-05] 무리 지어
        boolean[][] taken = new boolean[m.h][m.w];
        List<S5MineMap.Mob> out = new ArrayList<>();
        for (int[] c : cand) {
            if (out.size() >= want) break;
            int x = c[0], y = c[1];
            boolean near = false;
            for (int dy = -4; dy <= 4 && !near; dy++) for (int dx = -4; dx <= 4; dx++) {
                int nx = x + dx, ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < m.w && ny < m.h && taken[ny][nx]) { near = true; break; }
            }
            if (near) continue;
            List<Integer> types = typesFor(m.id, tierAt(m, x, y));
            if (types.isEmpty()) continue;
            int type = types.get(r.nextInt(types.size()));
            // [2026-10-24] "공격할 때 몬스터가 순간이동하는 것 같다" -- 돌아다니는 칸을 집 주변 1칸(상하좌우)으로 줄이고 집 칸을 맨 앞에(cellAt이 절반은 집에 머문다)
            List<Integer> cells = new ArrayList<>();
            cells.add(y * m.w + x);
            for (int[] dv : new int[][] { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } }) {
                int dx = dv[0], dy = dv[1], nx = x + dx, ny = y + dy;
                if (nx < 1 || ny < 1 || nx >= m.w - 1 || ny >= m.h - 1 || !mobCell(t[ny][nx])) continue;
                if (Math.abs(nx - m.spawnX) + Math.abs(ny - m.spawnY) < 7) continue;
                cells.add(ny * m.w + nx);
            }
            int[] ca = new int[cells.size()];
            for (int i = 0; i < ca.length; i++) ca[i] = cells.get(i);
            taken[y][x] = true;
            out.add(new S5MineMap.Mob(out.size(), type, x, y, ca, rankOf(seed, out.size(), TYPES.get(type)))); // [2026-10-29] 개체 단계
        }
        int dmi = 0;
        for (int[] q : m.dummySpots()) { if (dmi >= SIM_TYPES.length) break; out.add(new S5MineMap.Mob(out.size(), SIM_TYPES[dmi++], q[0], q[1], new int[] { q[1] * m.w + q[0] })); } // [2026-11-07] 속성 허수아비 아홉 -> 보스 허수아비 일곱 // [2026-10-29] 왕도 훈련장 허수아비
        for (int[] q : m.queenSpots()) { // [2026-10-28] 개미굴 여왕개미 셋(보스 아님 -- 목록 맨 끝이 아니어도 된다)
            List<Integer> qc = new ArrayList<>();
            qc.add(q[1] * m.w + q[0]);
            for (int[] dv : new int[][] { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } }) if (mobCell(t[q[1] + dv[1]][q[0] + dv[0]])) qc.add((q[1] + dv[1]) * m.w + q[0] + dv[0]);
            int[] qa = new int[qc.size()];
            for (int i = 0; i < qa.length; i++) qa[i] = qc.get(i);
            out.add(new S5MineMap.Mob(out.size(), ANT_BOSS_TYPE, q[0], q[1], qa));
        }
        boolean raid = S5MineMap.RUINS.equals(m.id);
        if (raid && m.bossX() >= 0) { // [2026-10-28] 대주교 수하 자리 -- 제단 둘레(평소엔 없음, 보스가 불러내면 그 자리에서 나타나 쫓아온다)
            for (int i = 0; i < MINION_SLOTS; i++) {
                double a = Math.PI * 2 * i / MINION_SLOTS;
                int x = m.bossX() + (int) Math.round(Math.cos(a) * 4), y = m.bossY() + 2 + (int) Math.round(Math.sin(a) * 3);
                if (x < 1 || y < 1 || x >= m.w - 1 || y >= m.h - 1 || !mobCell(t[y][x])) { x = m.bossX(); y = m.bossY() + 3; }
                out.add(new S5MineMap.Mob(out.size(), MINION_TYPE, x, y, new int[] { y * m.w + x }));
            }
            for (int i = 0; i < AWK_CLONE_SLOTS; i++) out.add(new S5MineMap.Mob(out.size(), AWK_CLONE_TYPE, m.bossX(), m.bossY() + 3, new int[] { (m.bossY() + 3) * m.w + m.bossX() })); // [2026-12-07] 각성 대주교의 환영 자리
            for (int i = 0; i < AWK_MINION_EXTRA; i++) { // [2026-12-07] 각성 수하 추가 자리 -- 조금 더 바깥 고리
                double a = Math.PI * 2 * (i + 0.5) / AWK_MINION_EXTRA;
                int x = m.bossX() + (int) Math.round(Math.cos(a) * 6), y = m.bossY() + 2 + (int) Math.round(Math.sin(a) * 4);
                if (x < 1 || y < 1 || x >= m.w - 1 || y >= m.h - 1 || !mobCell(t[y][x])) { x = m.bossX(); y = m.bossY() + 3; }
                out.add(new S5MineMap.Mob(out.size(), MINION_TYPE, x, y, new int[] { y * m.w + x }));
            }
        }
        if (S5MineMap.PYRAMID_UNDER.equals(m.id) && m.bossX() >= 0 && MUMMY_SOLDIER_TYPE >= 0) { // [2026-12-16] 미라 병사 자리(평소엔 없음 -- 각성 미라가 부르면 그 자리에서)
            for (int i = 0; i < MUMMY_SOLDIER_SLOTS; i++) {
                double a = Math.PI * 2 * (i + 0.5) / MUMMY_SOLDIER_SLOTS;
                int x = m.bossX() + (int) Math.round(Math.cos(a) * 5), y = m.bossY() + 3 + (int) Math.round(Math.sin(a) * 3);
                if (x < 1 || y < 1 || x >= m.w - 1 || y >= m.h - 1 || !mobCell(t[y][x])) { x = m.bossX(); y = m.bossY() + 4; }
                out.add(new S5MineMap.Mob(out.size(), MUMMY_SOLDIER_TYPE, x, y, new int[] { y * m.w + x }));
            }
        }
        if (S5MineMap.PYRAMID_UNDER.equals(m.id) && m.bossX() >= 0) { // [2026-12-16] 오시리스 · 세트 자리(평소엔 없음 -- 각성 미라 체력 50%에 그 자리에서)
            for (int i = 0; i < 2; i++) { int x = m.bossX() + (i == 0 ? -4 : 4), y = m.bossY() + 1; if (x < 1 || y < 1 || x >= m.w - 2 || y >= m.h - 2 || !mobCell(t[y][x])) { x = m.bossX(); y = m.bossY() + 4; } out.add(new S5MineMap.Mob(out.size(), i == 0 ? OSIRIS_TYPE : SET_TYPE, x, y, new int[] { y * m.w + x })); }
        }
        if (S5MineMap.HARPY_NEST.equals(m.id) && m.bossX() >= 0) { // [2026-12-16] 나무 괴물 자리(평소엔 없음 -- 각성 하피 체력 50%에 여왕 앞에서)
            int x = m.bossX(), y = m.bossY() + 3; if (y >= m.h - 2 || !mobCell(t[y][x])) y = m.bossY() + 1;
            out.add(new S5MineMap.Mob(out.size(), TREANT_TYPE, x, y, new int[] { y * m.w + x }));
        }
        if (S5MineMap.SHRINE_BOSS.equals(m.id) && m.bossX() >= 0) { // [2026-10-28] 닌자 두목 분신 자리(평소엔 없음, 분신술 때 서버가 자리를 정해 세운다)
            int[][] spots = m.shrineSplitSpots(0);
            for (int i = 0; i < CLONE_SLOTS; i++) {
                int x = spots[i + 1][0], y = spots[i + 1][1];
                out.add(new S5MineMap.Mob(out.size(), CLONE_TYPE, x, y, new int[] { y * m.w + x }));
            }
        }
        if (m.bossX() >= 0) {
            List<Integer> cells = new ArrayList<>();
            cells.add(m.bossY() * m.w + m.bossX());
            // [2026-10-28] "보스도 움직이게" -- 집 둘레 BOSS_ROAM칸(마름모) 안의 칸을 돌아다닌다(예전: 상하좌우 한 칸). 대주교는 제단에서 움직이지 않는다
            if (!raid && !S5MineMap.CASTLE.equals(m.id) && S5MineMap.towerFloor(m.id) == 0) for (int dy = -BOSS_ROAM; dy <= BOSS_ROAM; dy++) for (int dx = -BOSS_ROAM; dx <= BOSS_ROAM; dx++) { // [2026-11-15] 월드보스도 제자리
                int nx = m.bossX() + dx, ny = m.bossY() + dy;
                if ((dx == 0 && dy == 0) || Math.abs(dx) + Math.abs(dy) > BOSS_ROAM) continue;
                if (nx > 0 && ny > 0 && nx < m.w - 1 && ny < m.h - 1 && mobCell(t[ny][nx])) cells.add(ny * m.w + nx);
            }
            int[] ca = new int[cells.size()];
            for (int i = 0; i < ca.length; i++) ca[i] = cells.get(i);
            int bt = S5MineMap.towerFloor(m.id) > 0 ? towerBossType(S5MineMap.towerFloor(m.id)) : S5MineMap.CASTLE.equals(m.id) ? WB_BOSS_TYPE : S5MineMap.PEAK.equals(m.id) ? ICE_BOSS_TYPE : raid ? RAID_BOSS_TYPE : S5MineMap.SHRINE_BOSS.equals(m.id) ? SHRINE_BOSS_TYPE : S5MineMap.ISLE7.equals(m.id) ? LAVA_BOSS_TYPE : S5MineMap.ANTNEST.equals(m.id) ? ANT_BOSS_TYPE : S5MineMap.PYRAMID_UNDER.equals(m.id) ? PHARAOH_BOSS_TYPE : S5MineMap.HARPY_NEST.equals(m.id) ? HARPY_BOSS_TYPE : S5MineMap.IMUGI_LAIR.equals(m.id) ? IMUGI_TYPE /* [2026-12-07] */ : BOSS_TYPE; // [2026-10-28] 설산 봉우리 = 얼음 여왕, 닌자 두목의 방 = 닌자 두목
            if (S5MineMap.CASTLE.equals(m.id)) for (int i = 0; i < FIREBIRD_SLOTS; i++) out.add(new S5MineMap.Mob(out.size(), FIREBIRD_TYPE, m.bossX(), m.bossY(), new int[] { m.bossY() * m.w + m.bossX() })); // [2026-12-10] 불새 자리(평소엔 없음)
            if (ca.length > 0) out.add(new S5MineMap.Mob(out.size(), bt, m.bossX(), m.bossY(), ca)); // 보스는 늘 목록 맨 끝
        }
        return out;
    }

    /** [2026-12-01] 고요한 호수 -- 새끼 메기 자리 넷(평소엔 없음 -- 가짜 거품에 걸면 깨어난다) + 호수 대왕 메기(맨 끝, 물 한가운데 2x2에서 출발). */
    static List<S5MineMap.Mob> spawnLake(S5MineMap m) {
        List<S5MineMap.Mob> out = new ArrayList<>();
        char[][] t = m.terrainGrid();
        int bx = -1, by = -1, bd = Integer.MAX_VALUE, cx = m.w / 2 - 1, cy = 18;
        for (int y = 1; y < m.h - 3; y++) for (int x = 1; x < m.w - 3; x++) { // [2026-12-02] 3x3 물
            boolean ok = true;
            for (int oy = 0; oy < 3 && ok; oy++) for (int ox = 0; ox < 3; ox++) if (t[y + oy][x + ox] != '~') { ok = false; break; }
            if (ok) { int d = Math.abs(x - cx) + Math.abs(y - cy); if (d < bd) { bd = d; bx = x; by = y; } }
        }
        if (bx < 0) return out;
        int sy = Math.max(1, m.spawnY - 2);
        for (int k = 0; k < CAT_MINIONS; k++) out.add(new S5MineMap.Mob(out.size(), CAT_MINION_TYPE, m.spawnX, sy, new int[] { sy * m.w + m.spawnX }));
        out.add(new S5MineMap.Mob(out.size(), CAT_TYPE, bx, by, new int[] { by * m.w + bx }));
        return out;
    }
    /** [2026-11-18] 바다 위 -- 물 칸(~)에 칸 묶음(가로 16 x 세로 14)마다 한 무리: 문어/고래는 한 마리, 가오리 3~5·상어 3~4 떼.
     *  부두/시작 칸 둘레와 크라켄 해역(가운데 둘레 17칸)은 비운다. 크라켄은 늘 맨 끝(보스). */
    static List<S5MineMap.Mob> spawnSea(S5MineMap m, long seed) {
        char[][] t = m.terrainGrid();
        Random r = new Random(seed);
        List<S5MineMap.Mob> out = new ArrayList<>();
        boolean[][] taken = new boolean[m.h][m.w];
        int bx = m.bossX(), by = m.bossY();
        boolean dense = m.seaRoute() != null; // [2026-11-18] "물보스 나오는 맵(바다 위)에 몬스터 많이" -- 무리 자리를 촘촘히(약 3배), 무리도 조금 크게
        int gy0 = dense ? 5 : 10, gys = dense ? 9 : 14, gxs = dense ? 10 : 16; // [2026-11-18] 같은 날 "더 늘려줘" -- 약 280마리
        for (int gy = gy0; gy < m.h - gy0; gy += gys) for (int gx = 4; gx < m.w - 8; gx += gxs) {
            int x = gx + r.nextInt(10), y = gy + r.nextInt(8);
            if (!seaCell(t, x, y) || Math.abs(x - m.spawnX) + Math.abs(y - m.spawnY) < 14) continue;
            int ex = m.seaRoute() != null ? 6 : 17; // [2026-11-18] 크라켄이 길을 따라 돌면 집 둘레만 조금
            if (bx >= 0 && Math.abs(x - bx - 2) <= ex && Math.abs(y - by - 2) <= ex) continue;
            boolean nearDock = false;
            for (S5MineMap.Portal p : m.portals) if (Math.abs(x - p.x) + Math.abs(y - p.y) < 12) nearDock = true;
            if (nearDock) continue;
            int roll = r.nextInt(100), type = roll < 34 ? SEA_OCTO : roll < 60 ? SEA_RAY : roll < 88 ? SEA_SHARK : SEA_WHALE;
            int n = type == SEA_RAY ? 3 + r.nextInt(dense ? 4 : 3) : type == SEA_SHARK ? 3 + r.nextInt(dense ? 3 : 2) : type == SEA_OCTO && dense ? 1 + r.nextInt(2) : 1;
            for (int k = 0; k < n; k++) {
                int mx = x + (k == 0 ? 0 : r.nextInt(5) - 2), my = y + (k == 0 ? 0 : r.nextInt(5) - 2);
                if (!seaCell(t, mx, my) || taken[my][mx]) continue;
                taken[my][mx] = true;
                List<Integer> cells = new ArrayList<>();
                cells.add(my * m.w + mx);
                for (int[] dv : new int[][] { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } }) if (seaCell(t, mx + dv[0], my + dv[1])) cells.add((my + dv[1]) * m.w + mx + dv[0]);
                int[] ca = new int[cells.size()];
                for (int i = 0; i < ca.length; i++) ca[i] = cells.get(i);
                out.add(new S5MineMap.Mob(out.size(), type, mx, my, ca, rankOf(seed, out.size(), TYPES.get(type))));
            }
        }
        if (bx >= 0) out.add(new S5MineMap.Mob(out.size(), KRAKEN_TYPE, bx, by, new int[] { by * m.w + bx }));
        return out;
    }
    /** [2026-12-08] 윤슬항 북쪽 바다 -- 화포 존 안 해적 배(S5MineMap.NS_PIRATE_SPOTS), 존 밖 바다 몬스터(부두/자갈 섬 비켜서, 무리), 해적왕은 맨 뒤(mineBossOf). */
    static List<S5MineMap.Mob> spawnNorthSea(S5MineMap m, long seed) {
        char[][] t = m.terrainGrid();
        Random r = new Random(seed ^ 0x5EA5EAL);
        List<S5MineMap.Mob> out = new ArrayList<>();
        boolean[][] taken = new boolean[m.h][m.w];
        for (int i = 0; i < S5MineMap.NS_PIRATE_SPOTS.length; i++) {
            int[] p = S5MineMap.NS_PIRATE_SPOTS[i];
            int type = i % 3 == 2 ? PIRATE_GUNBOAT : PIRATE_SKIFF;
            taken[p[1]][p[0]] = true;
            out.add(new S5MineMap.Mob(out.size(), type, p[0], p[1], new int[] { p[1] * m.w + p[0] }, rankOf(seed, out.size(), TYPES.get(type))));
        }
        int[] z = S5MineMap.NS_GUN_ZONE;
        for (int gy = 10; gy < m.h - 10; gy += 11) for (int gx = 6; gx < m.w - 8; gx += 12) {
            int x = gx + r.nextInt(8), y = gy + r.nextInt(7);
            if (!seaCell(t, x, y) || (x >= z[0] - 3 && x <= z[2] + 3 && y >= z[1] - 3 && y <= z[3] + 3)) continue;
            boolean near = Math.abs(x - m.spawnX) + Math.abs(y - m.spawnY) < 12;
            for (S5MineMap.Portal p : m.portals) if (Math.abs(x - p.x) + Math.abs(y - p.y) < 12) near = true;
            if (near) continue;
            // [2026-12-09] "북쪽 바다는 바다 생물 없애고 신규 몬스터(해적)만" -- 문어 · 가오리 · 상어 · 고래 대신 해적 배(쾌속선 60% / 포격선 40%, 제자리)
            if (taken[y][x]) continue;
            int type = r.nextInt(100) < 60 ? PIRATE_SKIFF : PIRATE_GUNBOAT;
            taken[y][x] = true;
            out.add(new S5MineMap.Mob(out.size(), type, x, y, new int[] { y * m.w + x }, rankOf(seed, out.size(), TYPES.get(type))));
        }
        for (int i = 0; i < GULL_SLOTS; i++) out.add(new S5MineMap.Mob(out.size(), GULL_TYPE, m.bossX(), m.bossY(), new int[] { m.bossY() * m.w + m.bossX() })); // [2026-12-09] 갈매기 자리(평소엔 없음)
        out.add(new S5MineMap.Mob(out.size(), PIRATE_TYPE, m.bossX(), m.bossY(), new int[] { m.bossY() * m.w + m.bossX() }));
        return out;
    }
    private static boolean seaCell(char[][] t, int x, int y) { return y > 0 && x > 0 && y < t.length - 1 && x < t[0].length - 1 && t[y][x] == '~'; }

    /** [2026-11-05] 왕도 서쪽길 -- "디아블로2 소 레벨처럼 다중으로 몰려오게, 무조건 두 마리 이상 상대하게": 무리 가운데끼리 HERD_GAP칸(체비셰프) 넘게 떨어뜨리고
     *  가운데 둘레 2칸 안에 4~6마리. 한 무리는 같은 단계(가운데 칸 기준)에서 종류를 섞는다. */
    static final int HERD_GAP = 6;
    private static List<S5MineMap.Mob> spawnHerd(S5MineMap m, char[][] t, Random r, List<int[]> cand, int want, long seed) {
        boolean[][] center = new boolean[m.h][m.w], used = new boolean[m.h][m.w];
        List<S5MineMap.Mob> out = new ArrayList<>();
        for (int[] c : cand) {
            if (out.size() >= want) break;
            int x = c[0], y = c[1];
            boolean near = false;
            for (int dy = -HERD_GAP; dy <= HERD_GAP && !near; dy++) for (int dx = -HERD_GAP; dx <= HERD_GAP; dx++) {
                int nx = x + dx, ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < m.w && ny < m.h && center[ny][nx]) { near = true; break; }
            }
            if (near) continue;
            List<Integer> types = typesFor(m.id, tierAt(m, x, y));
            if (types.isEmpty()) continue;
            center[y][x] = true;
            int n = 4 + r.nextInt(3); // 4~6마리
            for (int tries = 0, placed = 0; tries < 24 && placed < n && out.size() < want; tries++) {
                int nx = tries == 0 ? x : x + r.nextInt(5) - 2, ny = tries == 0 ? y : y + r.nextInt(5) - 2;
                if (nx < 1 || ny < 1 || nx >= m.w - 1 || ny >= m.h - 1 || used[ny][nx] || !mobCell(t[ny][nx])) continue;
                if (Math.abs(nx - m.spawnX) + Math.abs(ny - m.spawnY) < 9) continue;
                boolean gate = false;
                for (S5MineMap.Portal p : m.portals) if (Math.abs(nx - p.x) + Math.abs(ny - p.y) < 5) { gate = true; break; }
                for (S5MineMap.Npc np : m.npcs()) if (Math.abs(nx - np.x) + Math.abs(ny - np.y) < 5) { gate = true; break; } // [2026-11-05] 입구 파수꾼
                if (gate) continue;
                used[ny][nx] = true;
                placed++;
                int type = types.get(r.nextInt(types.size()));
                List<Integer> cells = new ArrayList<>();
                cells.add(ny * m.w + nx);
                for (int[] dv : new int[][] { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } }) {
                    int cx = nx + dv[0], cy = ny + dv[1];
                    if (cx < 1 || cy < 1 || cx >= m.w - 1 || cy >= m.h - 1 || !mobCell(t[cy][cx])) continue;
                    cells.add(cy * m.w + cx);
                }
                int[] ca = new int[cells.size()];
                for (int i = 0; i < ca.length; i++) ca[i] = cells.get(i);
                out.add(new S5MineMap.Mob(out.size(), type, nx, ny, ca, rankOf(seed, out.size(), TYPES.get(type))));
            }
        }
        if (m.bossX() >= 0) { // [2026-11-05] 천둥 황소(평소엔 없음 -- S55MineServiceImpl.mineBossDead가 밤 마물 200마리 뒤에만 살려 둔다). 늘 목록 맨 끝.
            List<Integer> bc = new ArrayList<>();
            bc.add(m.bossY() * m.w + m.bossX());
            for (int dy = -BOSS_ROAM; dy <= BOSS_ROAM; dy++) for (int dx = -BOSS_ROAM; dx <= BOSS_ROAM; dx++) {
                int nx = m.bossX() + dx, ny = m.bossY() + dy;
                if ((dx == 0 && dy == 0) || Math.abs(dx) + Math.abs(dy) > BOSS_ROAM) continue;
                if (nx > 0 && ny > 0 && nx < m.w - 1 && ny < m.h - 1 && mobCell(t[ny][nx])) bc.add(ny * m.w + nx);
            }
            int[] ca = new int[bc.size()];
            for (int i = 0; i < ca.length; i++) ca[i] = bc.get(i);
            out.add(new S5MineMap.Mob(out.size(), THUNDER_BOSS_TYPE, m.bossX(), m.bossY(), ca));
        }
        return out;
    }

    /** [2026-10-28] (x, y) 둘레 d칸 안에 얼음 광맥(I)이 있는지. */
    private static boolean nearVein(char[][] t, int x, int y, int d) {
        for (int yy = Math.max(0, y - d); yy <= Math.min(t.length - 1, y + d); yy++)
            for (int xx = Math.max(0, x - d); xx <= Math.min(t[0].length - 1, x + d); xx++) if (t[yy][xx] == 'I') return true;
        return false;
    }

    /** 32비트 정수 섞기 -- 화면 JS(Math.imul)와 같은 결과. 0 이상. */
    public static int mix(int a, int b) {
        int h = a * 0x9E3779B1 + b * 0x85EBCA77;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return h & 0x7fffffff;
    }

    /** 그 시각 몬스터가 있는 칸(y * w + x). */
    public static int cellAt(S5MineMap.Mob mob, long ms) {
        int slot = (int) (ms / SLOT_MS);
        int r = mix(mob.id, slot) % (mob.cells.length * 2);
        return mob.cells[r < mob.cells.length ? r : 0]; // 절반 넘게 집 칸(0)에 머문다 -- 화면 TowerMine.mobPos와 같은 식
    }
}

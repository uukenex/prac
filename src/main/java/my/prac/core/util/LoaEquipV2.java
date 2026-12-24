package my.prac.core.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * [2026-12-23] "/ㅈㅂ 캐릭명" -- 로스트아크 장비 API 응답이 바뀌어서(품질 · 초월 · 엘릭서 · 어빌리티 스톤 없음,
 * EnhanceLevel / EnhanceTier / EnchantLevel 필드와 [재련] · [연마] · [마력 주입] 툴팁, 새 부위 견갑 · 보주 · 인장 · 허리띠 · 성물)
 * 새 장비 목록으로 장비 요약 · 상세를 만든다. 프로필(레벨 · 전투력 등)은 응답에 있으면 함께 쓴다(없으면 빼고).
 */
public final class LoaEquipV2 {
	private LoaEquipV2() {}

	/** 새 형식 장비인지(EnhanceLevel 필드가 있으면). */
	public static boolean isV2(List<Map<String, Object>> equips) {
		if (equips == null) return false;
		for (Map<String, Object> e : equips) if (e != null && e.containsKey("EnhanceLevel")) return true;
		return false;
	}

	/** 장비 한 줄 정보 */
	static final class Eq {
		String type, name, grade;
		int itemLv, enhance, enchant, grind;
		int amp, life;                 // [재련] 공격 증폭력 · 생명 활성력
		int grindAtk;                  // [연마] 기본 공격력 합
		String phaseBase = "";         // [마력 주입] 위상 기본 효과(예: 기본 공격력 +0.31%)
		List<String> enchantOpts = new ArrayList<>(); // 마력 주입 효과 줄들
		String orbSkill = "";          // 보주 효과 이름(예: 천둥채움)
		long paradise;                 // 보주 -- 시즌 최대 낙원력
	}

	static final Pattern NUM = Pattern.compile("[-+]?[0-9][0-9,]*\\.?[0-9]*");
	static final Pattern STEP = Pattern.compile("(\\d+)\\s*단계");
	static final Pattern ITEM_LV = Pattern.compile("아이템 레벨\\s*(\\d+)");
	static final Pattern PARADISE = Pattern.compile("낙원력\\s*:\\s*([0-9,]+)");

	static String txt(Object html) {
		if (html == null) return "";
		return Jsoup.parse(html.toString().replaceAll("(?i)<BR>", "\n")).wholeText().replace("\r", "").trim();
	}
	static int num(String s) {
		Matcher m = NUM.matcher(s == null ? "" : s);
		if (!m.find()) return 0;
		try { return (int) Math.round(Double.parseDouble(m.group().replace(",", "").replace("+", ""))); } catch (Exception e) { return 0; }
	}
	static int step(String s) { Matcher m = STEP.matcher(s == null ? "" : s); return m.find() ? Integer.parseInt(m.group(1)) : 0; }
	static int intOf(Object o) { try { return o == null ? 0 : (int) Math.round(Double.parseDouble(o.toString())); } catch (Exception e) { return 0; } }

	@SuppressWarnings("unchecked")
	static Eq parse(Map<String, Object> e) throws Exception {
		Eq q = new Eq();
		q.type = String.valueOf(e.get("Type"));
		q.name = String.valueOf(e.get("Name"));
		q.grade = e.get("Grade") == null ? "" : e.get("Grade").toString();
		q.enhance = intOf(e.get("EnhanceLevel"));
		q.enchant = intOf(e.get("EnchantLevel"));
		Map<String, Object> tip = new ObjectMapper().readValue((String) e.get("Tooltip"), new TypeReference<LinkedHashMap<String, Object>>() {});
		for (Object v0 : tip.values()) {
			if (!(v0 instanceof Map)) continue;
			Map<String, Object> el = (Map<String, Object>) v0;
			String ty = String.valueOf(el.get("type"));
			Object val = el.get("value");
			if ("ItemTitle".equals(ty) && val instanceof Map) {
				Matcher m = ITEM_LV.matcher(txt(((Map<String, Object>) val).get("leftStr2")));
				if (m.find()) q.itemLv = Integer.parseInt(m.group(1));
			}
			if (!"ItemPartBox".equals(ty) || !(val instanceof Map)) continue;
			String head = txt(((Map<String, Object>) val).get("Element_000")), body = txt(((Map<String, Object>) val).get("Element_001"));
			if (head.startsWith("[재련]")) {
				for (String ln : body.split("\n")) {
					if (ln.contains("공격 증폭력")) q.amp += num(ln);
					else if (ln.contains("생명 활성력")) q.life += num(ln);
				}
			} else if (head.startsWith("[연마]")) {
				q.grind = step(head);
				for (String ln : body.split("\n")) if (ln.contains("기본 공격력")) q.grindAtk += num(ln);
			} else if (head.startsWith("[마력 주입]")) {
				if (q.enchant == 0) q.enchant = step(head);
				q.phaseBase = body.replace("\n", ", ").trim();
			} else if (head.startsWith("마력 주입 효과")) {
				for (String ln : body.split("\n")) if (!ln.trim().isEmpty()) q.enchantOpts.add(ln.trim());
			} else if (head.startsWith("보주 효과")) {
				Matcher m = Pattern.compile("\\[([^\\]]+)\\]").matcher(body);
				if (m.find()) q.orbSkill = m.group(1);
				Matcher p = PARADISE.matcher(body);
				if (p.find()) q.paradise = Long.parseLong(p.group(1).replace(",", ""));
			}
		}
		return q;
	}

	/** "스킬 위력 +0.80%, 스킬 위력 +0.24%" -> 같은 이름끼리 더한 "스킬 위력 +1.04%". */
	static Map<String, Double> sumOpts(List<String> opts, Map<String, Double> into) {
		Pattern p = Pattern.compile("^(.*?)\\s*\\+([0-9.]+)%$"), f = Pattern.compile("^(.*?)\\s*\\+([0-9][0-9,]*)$");
		for (String o0 : opts) for (String o : o0.split("[,\\n]")) { // [2026-12-24] 서포터 옵션은 한 줄에 쉼표로 이어져 와서 합이 안 됐다
			Matcher m = p.matcher(o.trim());
			if (m.find()) { into.merge(m.group(1).trim(), Double.parseDouble(m.group(2)), Double::sum); continue; }
			Matcher n = f.matcher(o.trim()); // 수치 옵션(기본 공격력 +570 등) -- 이름 뒤에 "#"
			if (n.find()) into.merge(n.group(1).trim() + "#", Double.parseDouble(n.group(2).replace(",", "")), Double::sum);
		}
		return into;
	}
	static String pct(double v) { return String.format("%.2f%%", v); }
	static String gradeShort(String g) { return g == null || g.isEmpty() ? "" : g.substring(0, 1); }
	/** [2026-12-24] "고 -> 고대, 유 -> 유물, 애매하게 잘린 부분 늘려줘" -- 상세 줄은 등급 전체 이름 */
	static String gradeFull(String g) { return g == null ? "" : g.trim(); }
	static String fmt(long v) { return String.format("%,d", v); }

	static final String[] ARMOR = { "무기", "투구", "상의", "하의", "장갑", "견갑", "어깨", "완갑" };
	static final String[] ORDER = { "무기", "투구", "상의", "하의", "장갑", "견갑", "어깨", "완갑", "팔찌", "허리띠", "성물", "목걸이", "귀걸이", "반지", "인장", "보주" };
	static final String[] ACC = { "목걸이", "귀걸이", "반지", "인장" };
	static boolean in(String s, String[] a) { for (String x : a) if (x.equals(s)) return true; return false; }

	/**
	 * 장비 요약(헤더 아래 몇 줄)과 상세(더보기 아래)를 만든다.
	 * @return [0] 요약, [1] 상세
	 */
	public static String[] build(List<Map<String, Object>> equips, String enter) throws Exception {
		List<Eq> list = new ArrayList<>();
		for (Map<String, Object> e : equips) list.add(parse(e));
		list.sort(java.util.Comparator.comparingInt(q -> { int i = java.util.Arrays.asList(ORDER).indexOf(q.type); return i < 0 ? 99 : i; })); // 장비 칸 순서

		int armorLvSum = 0, armorN = 0, ampSum = 0, lifeSum = 0, grindAtkSum = 0, grindSum = 0, grindN = 0;
		long paradise = 0;
		String orb = "";
		Map<String, Double> enchantSum = new LinkedHashMap<>(), phaseSum = new LinkedHashMap<>();
		StringBuilder armorTxt = new StringBuilder(), accTxt = new StringBuilder(), accTail = new StringBuilder(); // [2026-12-24] accTail = 팔찌 · 성물(장신구 칸 맨 뒤)
		List<String> phases = new ArrayList<>(), phasesTail = new ArrayList<>(); // [2026-12-24] phasesTail = 팔찌 · 성물(위상 목록 맨 뒤)

		for (Eq q : list) {
			if (q.grind > 0) { grindSum += q.grind; grindN++; }
			grindAtkSum += q.grindAtk;
			ampSum += q.amp; lifeSum += q.life;
			if (q.paradise > 0) paradise = q.paradise;
			if ("보주".equals(q.type)) { orb = q.name + (q.orbSkill.isEmpty() ? "" : " [" + q.orbSkill + "]"); continue; }
			if (in(q.type, ACC)) {
				phases.add(String.valueOf(q.enchant));
				sumOpts(q.enchantOpts, enchantSum);
				sumOpts(java.util.Collections.singletonList(q.phaseBase), phaseSum);
				accTxt.append(q.type).append(" : ").append(gradeFull(q.grade)).append(" 위상 ").append(q.enchant)
						.append(q.grind > 0 ? " 연마 " + q.grind : "").append(enter);
				if (!q.phaseBase.isEmpty()) accTxt.append("　└ ").append(q.phaseBase).append(enter);
				if (!q.enchantOpts.isEmpty()) accTxt.append("　└ ").append(String.join(", ", q.enchantOpts)).append(enter);
				continue;
			}
			if ("팔찌".equals(q.type) || "성물".equals(q.type)) { // [2026-12-24] "더보기에서 팔찌 · 성물은 장신구(마력 주입)로" -> 같은 날 "요약 마력주입 위상처럼" -- 위상 목록(맨 뒤) · 합에도 넣는다
				if (q.enchant > 0) phasesTail.add(String.valueOf(q.enchant));
				sumOpts(q.enchantOpts, enchantSum);
				if (!q.phaseBase.isEmpty()) sumOpts(java.util.Collections.singletonList(q.phaseBase), phaseSum);
				accTail.append(q.type).append(" : ").append(gradeFull(q.grade)).append(q.enchant > 0 ? " 위상 " + q.enchant : "").append(q.grind > 0 ? " 연마 " + q.grind : "")
						.append(q.grindAtk > 0 ? " 기본 공격력 +" + fmt(q.grindAtk) : "").append(enter);
				if (!q.phaseBase.isEmpty()) accTail.append("　└ ").append(q.phaseBase).append(enter);
				if (!q.enchantOpts.isEmpty()) accTail.append("　└ ").append(String.join(", ", q.enchantOpts)).append(enter);
				continue;
			}
			// [2026-12-23] "팔찌 · 허리띠 · 성물도 장비 쪽으로" -- 무기 · 방어구 · 완갑 · 팔찌 · 허리띠 · 성물 모두 장비 칸에
			if (in(q.type, ARMOR) && q.itemLv > 0 && !"완갑".equals(q.type)) { armorLvSum += q.itemLv; armorN++; }
			armorTxt.append("허리띠".equals(q.type) ? "허리" /* [2026-12-24] "상세보기 허리띠 -> 허리" */ : q.type).append(" : ").append(gradeFull(q.grade))
					.append(q.enhance > 0 ? " +" + q.enhance : "")
					.append(q.enchant > 0 ? " 위상 " + q.enchant : "")
					.append(q.grind > 0 ? " 연마 " + q.grind : "")
					.append(q.amp > 0 ? " 공격 증폭력 +" + fmt(q.amp) : "")
					.append(q.grindAtk > 0 ? " 기본 공격력 +" + fmt(q.grindAtk) : "").append(enter);
		}

		phases.addAll(phasesTail);
		// 마력 주입 합(위상 기본 효과 + 마력 주입 효과, 같은 이름끼리)
		Map<String, Double> enAll = new LinkedHashMap<>(phaseSum);
		for (Map.Entry<String, Double> en : enchantSum.entrySet()) enAll.merge(en.getKey(), en.getValue(), Double::sum);
		List<String> enL = new ArrayList<>();
		for (Map.Entry<String, Double> en : enAll.entrySet()) if (!en.getKey().endsWith("#")) enL.add(en.getKey().replace(" ", "") + " +" + pct(en.getValue()));
		LAST_SUM.set(new Object[] { enAll, phases, ampSum, grindN > 0 ? grindSum / (double) grindN : -1.0, grindAtkSum, list }); // [2026-12-24] 새 /정보 요약(buildFull)이 쓴다

		StringBuilder sum = new StringBuilder();
		if (armorN > 0) sum.append(tab("장비평균", 0)).append(String.format("%.2f", armorLvSum / (double) armorN)).append(enter);
		int wpn = 0; for (Eq q : list) if ("무기".equals(q.type)) wpn = q.enhance;
		StringBuilder rf = new StringBuilder(); // 방어구 재련 단계(투구 상의 하의 장갑 견갑 순)
		for (String t : new String[] { "투구", "상의", "하의", "장갑", "견갑", "어깨" }) for (Eq q : list) if (t.equals(q.type)) rf.append(rf.length() > 0 ? "/" : "").append(q.enhance);
		sum.append(tab("재련", 0)).append("무기 ").append(wpn).append(" · 방어구 ").append(rf).append(enter);
		if (ampSum > 0) sum.append("　└ 공격 증폭력 +").append(fmt(ampSum)).append(enter); // [2026-12-23] 재련 합은 공격 증폭만
		if (!phases.isEmpty()) {
			sum.append(tab("마력주입", 0)).append("위상 ").append(String.join("/", phases)).append(enter);
			if (!enL.isEmpty()) sum.append("　└ ").append(String.join(" · ", enL)).append(enter);
		}
		if (grindN > 0) {
			sum.append(tab("연마", 0)).append("평균 ").append(String.format("%.1f", grindSum / (double) grindN)).append("단계").append(enter);
			if (grindAtkSum > 0) sum.append("　└ 기본공격력 +").append(fmt(grindAtkSum)).append(enter);
		}
		if (!orb.isEmpty()) sum.append(tab("보주", 0)).append(orb).append(enter);
		if (paradise > 0) sum.append("⭐낙원력 : ").append(fmt(paradise)).append(enter);

		StringBuilder det = new StringBuilder();
		det.append("§장비(재련 / 연마)").append(enter).append(armorTxt);
		if (!orb.isEmpty()) det.append("보주 : ").append(orb).append(enter);
		det.append(enter);
		det.append("§장신구(마력 주입)").append(enter).append(accTxt).append(accTail);
		return new String[] { sum.toString(), det.toString() };
	}

	static final Pattern GEM_LV = Pattern.compile("(\\d+)\\s*레벨");
	/** 스킬 보석 레벨 -- Level 필드, 없으면 이름/툴팁의 "N레벨". */
	static int gemLv(Object g) {
		Map<String, Object> m = mapOf(g);
		if (intOf(m.get("Level")) > 0) return intOf(m.get("Level")); // [2026-12-24] Level이 0/빈 값으로 와서 레벨이 비어 나왔다 -- 그땐 이름 "9레벨 ..."에서
		for (String k : new String[] { "Name", "Tooltip" }) { Matcher x = GEM_LV.matcher(txt(m.get(k))); if (x.find()) return Integer.parseInt(x.group(1)); }
		Matcher x = GEM_LV.matcher(g instanceof Map ? "" : txt(g));
		return x.find() ? Integer.parseInt(x.group(1)) : 0;
	}
	static String gemTxt(Object g, int lv) {
		Map<String, Object> m = mapOf(g);
		String nm = txt(m.get("Name"));
		if (nm.isEmpty() && !(g instanceof Map)) nm = txt(g);
		return (lv > 0 ? "Lv" + lv : "") + (nm.isEmpty() ? "" : " (" + nm + ")");
	}
	/**
	 * [2026-12-23] "/보석" -- "회오리 걸음 10/10"처럼 스킬마다 피해(DamageGem)/쿨(HasteGem) 보석 레벨만. 없는 쪽은 "-".
	 * skills = combat-skills 응답(스킬 목록). 보석 낀 스킬이 없으면 빈 문자열.
	 */
	public static String gemLines(List<Map<String, Object>> skills, String enter) {
		StringBuilder b = new StringBuilder();
		java.util.TreeMap<Integer, Integer> byLv = new java.util.TreeMap<>(java.util.Collections.reverseOrder()); // [2026-12-23] 레벨별 개수
		int n = 0, tot = 0;
		for (Map<String, Object> sk : skills) {
			Object dg = sk.get("DamageGem"), hg = sk.get("HasteGem");
			if (dg == null && hg == null) continue;
			int d = dg == null ? 0 : gemLv(dg), h = hg == null ? 0 : gemLv(hg);
			for (Object g : new Object[] { dg, hg }) if (g != null) n++;
			for (int lv : new int[] { d, h }) if (lv > 0) { byLv.merge(lv, 1, Integer::sum); tot += lv; }
			b.append(str(sk.get("Name"))).append(" ").append(d > 0 ? String.valueOf(d) : "-").append("/").append(h > 0 ? String.valueOf(h) : "-").append(enter);
		}
		if (n == 0) return "";
		List<String> l = new ArrayList<>();
		for (Map.Entry<Integer, Integer> e : byLv.entrySet()) l.add(e.getKey() + "레벨 " + e.getValue() + "개");
		b.append(enter).append("총 ").append(n).append("개 · 총레벨 ").append(tot).append(enter);
		if (!l.isEmpty()) b.append(String.join(" · ", l)).append(enter);
		return b.toString();
	}
	static String joinI(List<Integer> l) { StringBuilder b = new StringBuilder(); for (Integer i : l) b.append(b.length() > 0 ? "/" : "").append(i); return b.toString(); }

	@SuppressWarnings("unchecked")
	static List<Map<String, Object>> listOf(Object o) { return o instanceof List ? (List<Map<String, Object>>) o : new ArrayList<>(); }
	@SuppressWarnings("unchecked")
	static Map<String, Object> mapOf(Object o) { return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>(); }
	static String str(Object o) { return o == null ? "" : o.toString(); }
	/** 예전 /ㅈㅂ 출력과 같은 라벨 뒤 공백(카톡에서 값 줄이 맞게) -- 두 글자 "레벨　　　 　", 다섯 글자 "전투/원대　　", 아크패시브 "　 ". */
	static String tab(String label, int width) {
		int n = label.length();
		return label + (n <= 2 ? "　　　 　" : n == 3 ? "　　 　" : n == 4 ? "　　 " : label.equals("아크패시브") ? "　 " : "　　");
	}

	/**
	 * [2026-12-23] 전체 응답(ArmoryProfile · ArmoryEquipment · ArmoryEngraving · ArkPassive · ArkGrid · ArmoryAvatars · Collectibles)으로
	 * [0] 위 요약, [1] 상세(더보기 아래). 캐릭터 이미지(charImgSearch)와 "상세 더보기" 구분은 컨트롤러가 붙인다.
	 */
	@SuppressWarnings("unchecked")
	public static String[] buildFull(Map<String, Object> root, String enter) throws Exception {
		Map<String, Object> prof = mapOf(root.get("ArmoryProfile"));
		List<Map<String, Object>> equips = listOf(root.get("ArmoryEquipment"));
		String[] eq = build(equips, enter);
		StringBuilder top = new StringBuilder(), det = new StringBuilder();

		// ---- 프로필 (예전 요약 -- 아래에서 새 형식으로 바꿔 쓴다)
		if (!prof.isEmpty()) {
			top.append(tab("레벨", 5)).append(str(prof.get("ItemAvgLevel"))).append(enter);
			top.append(tab("전투/원대", 5)).append(str(prof.get("CharacterLevel"))).append(" / ").append(str(prof.get("ExpeditionLevel"))).append(enter);
			String atk = "", life = "";
			List<String> spec = new ArrayList<>();
			for (Map<String, Object> s : listOf(prof.get("Stats"))) {
				String t = str(s.get("Type")), v = str(s.get("Value"));
				if ("공격력".equals(t)) atk = fmt(intOf(v));
				else if ("최대 생명력".equals(t)) life = fmt(intOf(v));
				else if (intOf(v) >= 100) spec.add(t + " " + intOf(v)); // 특성(100 미만은 뺀다)
			}
			top.append(tab("공격/최생", 5)).append(atk).append(" / ").append(life).append(enter);
			if (!spec.isEmpty()) top.append(tab("특성", 5)).append(String.join(" · ", spec)).append(enter);
		}
		// ---- 아크 패시브(스타일 + 전투 특성 포인트)
		Map<String, Object> ap = mapOf(root.get("ArkPassive"));
		List<String> apPts = new ArrayList<>(), apNone = new ArrayList<>(), styles = new ArrayList<>();
		for (Map<String, Object> s : listOf(ap.get("Stats"))) { int p = intOf(s.get("Point")); if (p > 0) apPts.add(str(s.get("Name")) + " " + p); else apNone.add(str(s.get("Name"))); }
		for (Map<String, Object> s : listOf(ap.get("Styles"))) if (Boolean.TRUE.equals(s.get("IsLearned"))) styles.add(str(s.get("Name")));
		if (!str(ap.get("Title")).isEmpty()) top.append(tab("아크패시브", 5)).append(str(ap.get("Title"))).append(apPts.isEmpty() ? "" : " (" + String.join(" · ", apPts) + ")").append(enter);
		// ---- 각인(새로 강화 단계 EnhanceLevel)
		List<Map<String, Object>> eng = listOf(mapOf(root.get("ArmoryEngraving")).get("Effects"));
		List<String> engS = new ArrayList<>();
		StringBuilder engD = new StringBuilder();
		for (Map<String, Object> e : eng) {
			String n = str(e.get("Name")); int lv = intOf(e.get("Level")), up = intOf(e.get("EnhanceLevel"));
			engS.add(n.substring(0, 1) + lv + (up > 0 ? "+" + up : ""));
			engD.append(str(e.get("Grade"))).append(" Lv").append(lv).append(" ").append(n).append(up > 0 ? " (강화 +" + up + ")" : "").append(enter);
		}
		if (!engS.isEmpty()) top.append(tab("각인", 5)).append(String.join(" ", engS)).append(enter);
		// ---- 보석 -- [2026-12-23] API V11: gems API · ArmoryGem이 없어지고 combat-skills(ArmorySkills)의 스킬마다 DamageGem(피해) · HasteGem(쿨) 모델로.
		//  필드 구성은 아직 실제 예시를 못 봤다 -- Level/Name/Grade가 있으면 쓰고, 없으면 이름 · 툴팁 글에서 "N레벨"을 찾는다.
		List<Integer> dmgLv = new ArrayList<>(), hasteLv = new ArrayList<>();
		StringBuilder gemD = new StringBuilder();
		for (Map<String, Object> sk : listOf(root.get("ArmorySkills"))) {
			Object dg = sk.get("DamageGem"), hg = sk.get("HasteGem");
			if (dg == null && hg == null) continue;
			List<String> l = new ArrayList<>();
			if (dg != null) { int lv = gemLv(dg); if (lv > 0) dmgLv.add(lv); l.add("피해 " + gemTxt(dg, lv)); }
			if (hg != null) { int lv = gemLv(hg); if (lv > 0) hasteLv.add(lv); l.add("쿨 " + gemTxt(hg, lv)); }
			gemD.append(str(sk.get("Name"))).append(" : ").append(String.join(" · ", l)).append(enter);
		}
		if (!dmgLv.isEmpty() || !hasteLv.isEmpty()) {
			dmgLv.sort(java.util.Collections.reverseOrder()); hasteLv.sort(java.util.Collections.reverseOrder());
			List<String> g = new ArrayList<>();
			if (!dmgLv.isEmpty()) g.add("피해 " + joinI(dmgLv));
			if (!hasteLv.isEmpty()) g.add("쿨 " + joinI(hasteLv));
			int tot = 0; for (int v : dmgLv) tot += v; for (int v : hasteLv) tot += v;
			top.append(tab("보석", 5)).append(String.join(" · ", g)).append(" (총레벨 ").append(tot).append(")").append(enter); // [2026-12-23] 보석 총레벨
		}
		// ---- 장비 요약(프로필이 있으면 장비평균 줄은 뺀다)
		for (String ln : eq[0].split(java.util.regex.Pattern.quote(enter))) {
			if (ln.isEmpty() || (!prof.isEmpty() && ln.startsWith("장비평균")) || ln.startsWith("⭐")) continue;
			top.append(ln).append(enter);
		}
		// ---- 아크 그리드(질서/혼돈 x 해/달/별 포인트)
		Map<String, Object> grid = mapOf(root.get("ArkGrid"));
		Map<String, String> core = new LinkedHashMap<>();
		StringBuilder gridD = new StringBuilder();
		for (Map<String, Object> s : listOf(grid.get("Slots"))) {
			int pt = intOf(s.get("Point"));
			String type = "", opt = "";
			try {
				Map<String, Object> tip = new ObjectMapper().readValue(str(s.get("Tooltip")), new TypeReference<LinkedHashMap<String, Object>>() {});
				for (Object v0 : tip.values()) {
					Map<String, Object> el = mapOf(v0), val = mapOf(el.get("value"));
					String h = txt(val.get("Element_000"));
					if ("코어 타입".equals(h)) type = txt(val.get("Element_001"));
					if ("코어 옵션".equals(h)) opt = txt(val.get("Element_001"));
				}
			} catch (Exception ignore) { }
			core.put(type.replace(" ", ""), "[" + gradeShort(str(s.get("Grade"))) + "]" + pt);
			gridD.append(str(s.get("Grade"))).append(" ").append(str(s.get("Name"))).append(" : ").append(pt).append(enter);
			// [2026-12-24] "아크그리드는 코어 줄만" -- 포인트별 옵션((O)/(X)) 줄과 빈 줄은 뺀다(opt는 안 씀)
		}
		if (!core.isEmpty()) {
			top.append("아크그리드(해/달/별)").append(enter);
			for (String side : new String[] { "질서", "혼돈" }) {
				List<String> l = new ArrayList<>();
				for (String k : new String[] { "해", "달", "별" }) l.add(core.getOrDefault(side + "-" + k, "X"));
				top.append(side).append(" 　　 ").append(String.join(" / ", l)).append(enter);
			}
		}
		if (!str(prof.get("CombatPower")).isEmpty()) top.append(enter).append("⭐전투력 : ").append(str(prof.get("CombatPower"))).append(enter);
		for (String ln : eq[0].split(java.util.regex.Pattern.quote(enter))) if (ln.startsWith("⭐")) top.append(ln).append(enter);

		// ---- [2026-12-24] 새 요약(사용자 시안) -- 역할(딜러 ⚔️ / 서포터 🛡️) 머리줄, 공격력 · 생명력 · 특성, 장비 성장(연마 -> 재련 -> 마력주입), 보석 · 각인, 아크그리드,
		//  서포터는 마력주입 지원 옵션(💚)과 아크그리드 젬 부과 효과(낙인력 · 아군 피해 강화 · 아군 공격 강화)를 따로. 예전 요약(top)은 버린다.
		top.setLength(0);
		boolean sup = isSupport(str(ap.get("Title")), str(prof.get("CharacterClassName")), engS);
		final String IN = "　　　└ ";
		top.append(sup ? "🛡️ " : "⚔️ ").append(str(prof.get("CharacterName"))).append(" (").append(str(ap.get("Title")).isEmpty() ? "" : str(ap.get("Title")) + "-").append(str(prof.get("CharacterClassName"))).append(")").append(enter);
		top.append("Lv.").append(str(prof.get("ItemAvgLevel"))).append(str(prof.get("CombatPower")).isEmpty() ? "" : " · ⭐전투력 " + str(prof.get("CombatPower"))).append(enter);
		top.append("━━━━━━━━━━").append(enter);
		{
			String atk = "", life = ""; List<String> spec = new ArrayList<>();
			for (Map<String, Object> st0 : listOf(prof.get("Stats"))) { String t = str(st0.get("Type")), v = str(st0.get("Value")); if ("공격력".equals(t)) atk = fmt(intOf(v)); else if ("최대 생명력".equals(t)) life = fmt(intOf(v)); else if (intOf(v) >= 100) spec.add(t + " " + intOf(v)); }
			top.append("공격력 ").append(atk).append(" · 생명력 ").append(life).append(enter);
			if (!spec.isEmpty()) top.append(String.join(" · ", spec)).append(apPts.isEmpty() ? "" : " (" + String.join(" · ", apPts) + ")").append(enter);
		}
		top.append("━━━━━━━━━━").append(enter).append("🔧 장비 성장").append(enter);
		Object[] ls = LAST_SUM.get();
		if (ls != null) {
			Map<String, Double> enAll = (Map<String, Double>) ls[0]; List<String> phases = (List<String>) ls[1]; int ampSum = (Integer) ls[2]; double gAvg = (Double) ls[3]; int gAtk = (Integer) ls[4]; List<Eq> list = (List<Eq>) ls[5];
			if (gAvg >= 0) { top.append("연마　 평균 ").append(String.format("%.1f", gAvg)).append("단계").append(enter); if (gAtk > 0) top.append(IN).append("기본공격력 +").append(fmt(gAtk)).append(enter); }
			int wpn = 0; for (Eq q : list) if ("무기".equals(q.type)) wpn = q.enhance;
			StringBuilder rf = new StringBuilder();
			for (String t : new String[] { "투구", "상의", "하의", "장갑", "견갑", "어깨" }) for (Eq q : list) if (t.equals(q.type)) rf.append(rf.length() > 0 ? "/" : "").append(q.enhance);
			top.append("재련　 무기 ").append(wpn).append(" · 방어구 ").append(rf).append(enter);
			if (ampSum > 0) top.append(IN).append("공격 증폭력 +").append(fmt(ampSum)).append(enter);
			if (!phases.isEmpty()) {
				top.append("마력주입 위상 ").append(String.join("/", phases)).append(enter);
				Double bp = enAll.get("기본 공격력"), bf = enAll.get("기본 공격력#");
				String base = (bp != null ? "기본공격력 +" + pct(bp) : "") + (bf != null ? (bp != null ? " · " : "기본공격력 ") + "+" + fmt(Math.round(bf)) : "");
				if (!sup && !base.isEmpty()) top.append(IN).append(base).append(enter);
				for (Map.Entry<String, Double> en : enAll.entrySet()) {
					String k = en.getKey(); if (k.endsWith("#") || "기본 공격력".equals(k)) continue;
					top.append(IN).append(sup ? (k.contains("지원") ? "💚 " : "") + k : "🗡️" + k.replace(" ", "")).append(" +").append(pct(en.getValue())).append(enter);
				}
				if (sup && !base.isEmpty()) top.append(IN).append(base).append(enter);
			}
		}
		if (!dmgLv.isEmpty() || !hasteLv.isEmpty()) {
			boolean first = true;
			for (Object[] gk : new Object[][] { { "피해", dmgLv }, { "쿨감", hasteLv } }) {
				List<Integer> gl = (List<Integer>) gk[1]; if (gl.isEmpty()) continue;
				java.util.TreeMap<Integer, Integer> byLv = new java.util.TreeMap<>(java.util.Collections.reverseOrder());
				for (int v : gl) byLv.merge(v, 1, Integer::sum);
				List<String> l = new ArrayList<>(); for (Map.Entry<Integer, Integer> e : byLv.entrySet()) l.add(e.getKey() + "Lv " + e.getValue() + "개");
				top.append(first ? "보석　 " : "　　　 ").append(gk[0]).append(" ").append(String.join(", ", l)).append(enter);
				first = false;
			}
		}
		if (!engS.isEmpty()) top.append("각인　 ").append(String.join(" ", engS)).append(enter);
		if (!core.isEmpty()) {
			top.append("━━━━━━━━━━").append(enter);
			for (String side : new String[] { "질서", "혼돈" }) {
				List<String> l = new ArrayList<>();
				for (String k : new String[] { "해", "달", "별" }) l.add(core.getOrDefault(side + "-" + k, "X").replaceAll("^\\[.\\]", ""));
				top.append("질서".equals(side) ? "🌀 아크그리드 " : "　　　　　　 ").append(side).append(" ").append(String.join("/", l)).append(enter);
			}
		}
		{ // 젬 부과 효과 -- 서포터 = 낙인력 · 아군 피해 강화 · 아군 공격 강화, [2026-12-24] 딜러도 = 공격력 · 추가 피해 · 보스 피해
			List<String> ge = new ArrayList<>();
			for (String[] k : sup ? new String[][] { { "낙인력", "낙인력" }, { "아군 피해량 강화", "아군 피해 강화" }, { "아군 공격력 강화", "아군 공격 강화" } }
					: new String[][] { { "공격력", "공격력" }, { "추가 피해", "추가 피해" }, { "보스 등급 이상", "보스 피해" } })
				for (Map<String, Object> e : listOf(grid.get("Effects"))) { String t = txt(e.get("Tooltip")).replace("\n", " "); if (t.startsWith(k[0])) { Matcher m = Pattern.compile("\\+([0-9.]+)%").matcher(t); if (m.find()) ge.add(k[1] + " +" + m.group(1) + "%"); } }
			if (!ge.isEmpty()) { top.append("🌀 젬부과효과").append(enter); for (String g : ge) top.append("　└ ").append(g).append(enter); }
		}

		// ---- 상세
		det.append(eq[1]).append(enter);
		if (engD.length() > 0) det.append("§각인").append(enter).append(engD).append(enter);
		if (!str(ap.get("Title")).isEmpty() || !styles.isEmpty()) {
			det.append("§아크패시브 : ").append(str(ap.get("Title"))).append(enter);
			if (!styles.isEmpty()) det.append("스타일 : ").append(String.join(", ", styles)).append(enter);
			if (!apPts.isEmpty()) det.append("전투 특성 : ").append(String.join(" · ", apPts)).append(apNone.isEmpty() ? "" : " (미습득 " + String.join(" · ", apNone) + ")").append(enter);
			det.append(enter);
		}
		if (gridD.length() > 0) {
			det.append("§아크그리드").append(enter).append(gridD).append(enter); // [2026-12-24] 코어 줄만이라 젬 효과 앞에 빈 줄
			List<Map<String, Object>> eff = listOf(grid.get("Effects"));
			if (!eff.isEmpty()) {
				det.append("§아크그리드 젬 전체 효과").append(enter);
				for (Map<String, Object> e : eff) det.append(txt(e.get("Tooltip")).replace("\n", " ")).append(enter);
				det.append(enter);
			}
		}
		List<Map<String, Object>> ava = listOf(root.get("ArmoryAvatars"));
		if (!ava.isEmpty()) {
			det.append("§아바타").append(enter);
			for (Map<String, Object> a : ava) det.append(str(a.get("Type"))).append(" : ").append(str(a.get("Name"))).append(enter);
			det.append(enter);
		}
		if (gemD.length() > 0) det.append("§보석(스킬)").append(enter).append(gemD).append(enter); // 수집품은 /내실에서
		return new String[] { top.toString(), det.toString() };
	}

	/** [2026-12-24] build()가 계산한 장비 요약값(같은 스레드의 buildFull이 바로 쓴다) -- {마력 주입 합, 위상 목록, 공격 증폭력 합, 연마 평균(-1 없음), 연마 기본 공격력 합, 장비 목록}. */
	static final ThreadLocal<Object[]> LAST_SUM = new ThreadLocal<>();
	static final java.util.Set<String> SUPPORT_TITLES = new java.util.HashSet<>(java.util.Arrays.asList("절실한 구원", "축복의 오라", "만개", "해방자"));
	static final java.util.Set<String> SUPPORT_CLASSES = new java.util.HashSet<>(java.util.Arrays.asList("바드", "홀리나이트", "도화가", "발키리"));
	/** 서포터인지 -- 아크패시브 깨달음(절실한 구원 · 축복의 오라 · 만개 · 해방자), 없으면 서포터 직업 + 전문의 각인. */
	static boolean isSupport(String title, String cls, List<String> engShort) {
		if (SUPPORT_TITLES.contains(title.trim())) return true;
		if (!SUPPORT_CLASSES.contains(cls.trim())) return false;
		for (String e : engShort) if (e.startsWith("전")) return true;
		return false;
	}
	/** 시험용 -- java LoaEquipV2 응답.json (장비 배열만이어도, 전체 응답이어도), 두 번째 인자 gem이면 /보석 출력 */
	public static void main(String[] a) throws Exception {
		String js = new String(java.nio.file.Files.readAllBytes(new java.io.File(a[0]).toPath()), "UTF-8").trim();
		if (a.length > 1 && "gem".equals(a[1])) { Map<String, Object> r = new ObjectMapper().readValue(js, new TypeReference<LinkedHashMap<String, Object>>() {}); System.out.println(gemLines(listOf(r.get("ArmorySkills")), "\n")); return; }
		String[] r;
		if (js.startsWith("[")) r = build(new ObjectMapper().readValue(js, new TypeReference<List<Map<String, Object>>>() {}), "\n");
		else r = buildFull(new ObjectMapper().readValue(js, new TypeReference<LinkedHashMap<String, Object>>() {}), "\n");
		System.out.println(r[0]);
		System.out.println("상세 더보기..▼");
		System.out.println(r[1]);
	}
}

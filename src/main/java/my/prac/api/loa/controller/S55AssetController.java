package my.prac.api.loa.controller;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import javax.servlet.ServletContext;
import javax.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import my.prac.core.prjbot.dao.BotS5DAO;

/**
 * [2026-11-03] 시즌 5.5(광산) 경량화 -- "로딩도 빠르게" 요청.
 * 탑 화면(tower_view.jsp)이 열 때마다 CSS/JS 약 670KB(압축 후 약 210KB)를 HTML에 담아 매번 새로 받았다(화면은 저장 금지).
 * 그 CSS/JS를 원래 JSP 파일에서 그대로 뽑아 따로 내려주고, 브라우저가 1년 동안 저장해 두게 한다. 소스는 그대로 JSP 파일이라 수정하는 곳은 예전과 같다.
 *  - tower.css = tower_view.jsp의 첫 &lt;style&gt; 블록
 *  - tower.js  = tower_view.jsp의 &lt;script&gt; 블록 중 빌드 확인용(pageBuild를 쓰는 블록)을 뺀 것
 *  - mine.js   = _mine_ore.jsp + _mine_char.jsp + _tower_mine.jsp의 &lt;script&gt; 블록(이 순서)
 * 블록은 그 태그만 있는 줄로 시작/끝나야 한다(주석 글 속 태그 글자는 무시 -- 2026-11-03 tower.css 앞에 주석 조각이 섞였던 것).
 * 뽑을 때 JSP 식은 &lt;%=request.getContextPath()%&gt; 하나만 바꿔 넣는다(다른 JSP 식이 있으면 그 블록은 쓰지 않도록 화면 쪽에 두어야 한다).
 *
 * <p>[2026-12-01] "불러오는 중에서 멈춘다 -- 너무 큰 파일은 나누자, 버그 없이, 속도가 관건":
 * Cloudflare에 아직 없는 파일(배포 직후 등)을 Cloudflare가 서버에서 받아 가다 큰 파일(mine.js 약 1.1MB)에서 수십~수백 초 멈추는 일이 있었다.</p>
 * <ul>
 *   <li>모든 응답은 gzip(약 1/4)으로.</li>
 *   <li>tower.js / mine.js는 줄 단위로 여러 조각(?h=조각 내용 해시)으로 나눠 내려준다. 자르는 자리는 줄 내용으로 정해(그 줄의 해시가 맞을 때,
 *       조각이 PART_MIN 글자를 넘은 뒤 -- 너무 길면 PART_MAX에서) 몇 줄을 고쳐 배포해도 그 줄이 든 조각 하나만 주소가 바뀐다 --
 *       나머지 조각은 Cloudflare와 브라우저에 저장된 그대로 쓴다.</li>
 *   <li>화면은 _s55_loader.jsp(S55Load)가 조각을 한꺼번에 받고(받기가 멈추면 끊고 다시), 다 모이면 이어 붙여 한 번에 실행한다 --
 *       자바스크립트 내용은 예전 한 파일과 글자 하나 다르지 않다. 조각을 못 받으면 통파일(?v=빌드)로 한 번 더.</li>
 *   <li>tower.css는 한 덩어리 그대로(화면 그리기 전에 필요), 주소만 내용 해시(?h=)로 -- 안 바뀌면 배포해도 다시 받지 않는다.</li>
 *   <li>같은 날 배포 뒤 재 보니 Cloudflare를 거친 요청은 새로 받을 때 40%쯤이 15초 넘게 응답이 없었고(연결이 버려져 2/6/8초씩 늦거나 아예 안 됨),
 *       웹소켓이 쓰는 서울 CloudFront(설정 S55_WS_HOST)로는 48개 모두 0.03~0.13초였다("파일 받는 걸 웹소켓 서버에서 받으면?") --
 *       설정이 있으면 화면 파일(조각/스타일)을 그 주소에서 먼저 받고, 다시 받을 땐 Cloudflare와 번갈아. 다른 주소에서 읽으므로 Access-Control-Allow-Origin: *.
 *       서버 IP는 쓰지 않는다(CloudFront 도메인만).</li>
 * </ul>
 */
@Controller
@RequestMapping("/loa")
public class S55AssetController {

    private static final String DIR = "/WEB-INF/view/nonsession/loa/";
    // [2026-11-03] 블록은 태그만 있는 줄로 시작/끝나야 한다 -- 주석 글 속 "<style>" 글자를 블록 시작으로 잡아 tower.css 앞에 주석 조각이 섞였었다
    private static final Pattern SCRIPT = Pattern.compile("(?m)^[ \\t]*<script>[ \\t]*\\r?$([\\s\\S]*?)^[ \\t]*</script>");
    private static final Pattern STYLE = Pattern.compile("(?m)^[ \\t]*<style>[ \\t]*\\r?$([\\s\\S]*?)^[ \\t]*</style>");
    /** 내려주는 파일(이 밖의 이름은 바로 404 -- 아무 이름이나 불러 메모리에 쌓이지 않게). */
    private static final List<String> FILES = Arrays.asList("tower.css", "tower.js", "mine.js");
    /** 조각 크기(글자 수): 최소, 최대, 자르는 줄 고르기(해시 아래 비트가 모두 0인 줄 -- 512줄에 하나꼴). mine.js는 약 11조각(조각당 압축 15~55KB). */
    static final int PART_MIN = 20000, PART_MAX = 150000, PART_MASK = 511;
    private static final String LONG_CACHE = "public, max-age=31536000, immutable";

    /** 파일 하나(통째) 또는 조각 하나 -- 원문, gzip 압축본, 내용 해시, 글자 수(화면이 다 받았는지 확인). */
    static final class Blob {
        final byte[] raw, gz;
        final String hash;
        final int chars;
        Blob(String text) {
            raw = text.getBytes(StandardCharsets.UTF_8);
            gz = gzip(raw);
            hash = sha1(raw);
            chars = text.length();
        }
    }
    private static final ConcurrentHashMap<String, Blob> WHOLE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, List<Blob>> PARTS = new ConcurrentHashMap<>();

    @Autowired
    private ServletContext servletContext;
    @Resource(name = "core.prjbot.BotS5DAO")
    private BotS5DAO s5Dao;
    private static volatile S55AssetController ME;
    private static volatile String altHost = "";
    private static volatile long altAt;

    @PostConstruct
    void init() { ME = this; }

    /** 화면 파일을 먼저 받을 주소("https://xxx.cloudfront.net", 없으면 "") -- 설정 S55_WS_HOST(웹소켓이 쓰는 서울 CloudFront), 1분마다 다시 읽는다. */
    static String altHost() {
        long now = System.currentTimeMillis();
        S55AssetController me = ME;
        if (me != null && me.s5Dao != null && now - altAt > 60_000L) {
            altAt = now;
            try {
                String w = me.s5Dao.selectConfigValue("S55_WS_HOST");
                altHost = w != null && w.trim().matches("[A-Za-z0-9.:-]{1,100}") ? "https://" + w.trim() : "";
            } catch (Exception ignore) { }
        }
        return altHost;
    }

    @GetMapping("/s55/{file:.+}")
    @ResponseBody
    public ResponseEntity<byte[]> asset(@PathVariable("file") String file, @RequestParam(value = "h", required = false) String h, HttpServletRequest req) {
        if (!FILES.contains(file)) return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        String ctx = req.getContextPath();
        Blob b = null;
        boolean keep = true;
        if (h != null && !h.isEmpty()) {
            for (Blob p : parts(servletContext, ctx, file)) if (p.hash.equals(h)) { b = p; break; }
            if (b == null) {
                // 다른 배포의 조각 -- 스크립트 조각은 엉뚱한 내용을 주면 안 되니 404(저장 금지, 화면은 통파일로 다시 받는다).
                // 스타일은 지금 것을 그대로(저장 금지) -- 배포 직전에 열린 화면도 모양은 나오게.
                if (!file.endsWith(".css")) return ResponseEntity.status(HttpStatus.NOT_FOUND).header("Cache-Control", "no-store").header("Access-Control-Allow-Origin", "*").body(new byte[0]);
                b = whole(servletContext, ctx, file);
                keep = false;
            }
        } else b = whole(servletContext, ctx, file);
        if (b.raw.length == 0) return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        MediaType type = file.endsWith(".css") ? MediaType.valueOf("text/css;charset=UTF-8") : MediaType.valueOf("application/javascript;charset=UTF-8");
        ResponseEntity.BodyBuilder rb = ResponseEntity.ok().contentType(type).header("Vary", "Accept-Encoding").header("Cache-Control", keep ? LONG_CACHE : "no-store")
                .header("Access-Control-Allow-Origin", "*"); // [2026-12-01] CloudFront 주소(다른 도메인)에서도 화면이 읽게 -- 공개 파일
        String ae = req.getHeader("Accept-Encoding");
        if (ae != null && ae.toLowerCase().contains("gzip") && b.gz.length > 0) return rb.header("Content-Encoding", "gzip").body(b.gz);
        return rb.body(b.raw);
    }

    /** 화면(JSP)용 -- S55Load(...)에 넘길 목록 JSON: [{"n":"tower.js","w":통파일 주소,"p":[조각 주소...],"l":[조각 글자 수...]}, ...]. */
    public static String loadJson(ServletContext sc, String ctx, String build, String... files) {
        StringBuilder sb = new StringBuilder("[");
        String alt = altHost();
        for (String f : files) {
            if (!FILES.contains(f)) continue;
            if (sb.length() > 1) sb.append(',');
            String u = ctx + "/loa/s55/" + f;
            List<Blob> ps = parts(sc, ctx, f);
            sb.append("{\"n\":").append(jsStr(f)).append(",\"a\":").append(jsStr(alt)).append(",\"w\":").append(jsStr(u + "?v=" + build)).append(",\"p\":[");
            for (int i = 0; i < ps.size(); i++) sb.append(i > 0 ? "," : "").append(jsStr(u + "?h=" + ps.get(i).hash));
            sb.append("],\"l\":[");
            for (int i = 0; i < ps.size(); i++) sb.append(i > 0 ? "," : "").append(ps.get(i).chars);
            sb.append("]}");
        }
        return sb.append(']').toString();
    }

    /** 화면(JSP)용 -- tower.css 주소(내용 해시). */
    public static String cssHref(ServletContext sc, String ctx, String build) {
        List<Blob> ps = parts(sc, ctx, "tower.css");
        return altHost() + ctx + "/loa/s55/tower.css?" + (ps.isEmpty() ? "v=" + build : "h=" + ps.get(0).hash); // [2026-12-01] 서울 CloudFront(설정이 있으면)
    }

    /** [2026-11-24] 캐릭터 그림 코드(_mine_char.jsp) 해시 -- 화면이 저장해 둔 캐릭터 그림(IndexedDB)을 이 값이 바뀔 때만 다시 그린다. */
    private volatile String charVer;
    public String charVer() {
        String v = charVer;
        if (v == null) { v = Integer.toHexString(read(servletContext, "_mine_char.jsp").hashCode()); charVer = v; }
        return v;
    }

    static Blob whole(ServletContext sc, String ctx, String file) {
        return WHOLE.computeIfAbsent(file + "|" + ctx, k -> new Blob(build(sc, file, ctx)));
    }

    static List<Blob> parts(ServletContext sc, String ctx, String file) {
        return PARTS.computeIfAbsent(file + "|" + ctx, k -> {
            Blob w = whole(sc, ctx, file);
            if (w.raw.length == 0) return Collections.<Blob>emptyList();
            List<Blob> out = new ArrayList<>();
            if (file.endsWith(".css")) out.add(w); // 스타일은 한 덩어리
            else for (String s : split(new String(w.raw, StandardCharsets.UTF_8))) out.add(new Blob(s));
            return Collections.unmodifiableList(out);
        });
    }

    /** 줄 단위로 자른다(이어 붙이면 원문과 같다). 조각이 PART_MIN 글자를 넘은 뒤 "자르는 줄"(boundaryLine)을 만나면 그 줄까지, PART_MAX를 넘으면 무조건. */
    static List<String> split(String t) {
        List<String> out = new ArrayList<>();
        int n = t.length(), start = 0, i = 0;
        while (i < n) {
            int nl = t.indexOf('\n', i);
            int end = nl < 0 ? n : nl + 1;
            if (end >= n) break;
            int len = end - start;
            if (len >= PART_MAX || (len >= PART_MIN && boundaryLine(t, i, end))) { out.add(t.substring(start, end)); start = end; }
            i = end;
        }
        if (start < n) out.add(t.substring(start));
        return out;
    }

    /** 자르는 줄 -- 앞뒤 공백을 뺀 24글자 이상인 줄 중 내용 해시의 아래 비트가 모두 0인 줄(내용으로만 정해져 다른 곳을 고쳐도 그대로). */
    static boolean boundaryLine(String t, int a, int b) {
        int s = a, e = b;
        while (s < e && t.charAt(s) <= ' ') s++;
        while (e > s && t.charAt(e - 1) <= ' ') e--;
        if (e - s < 24) return false;
        int h = 0;
        for (int k = s; k < e; k++) h = 31 * h + t.charAt(k);
        h ^= h >>> 16; h *= 0x7feb352d; h ^= h >>> 15; h *= 0x846ca68b; h ^= h >>> 16;
        return (h & PART_MASK) == 0;
    }

    private static String build(ServletContext sc, String file, String ctx) {
        StringBuilder sb = new StringBuilder();
        if ("tower.css".equals(file)) {
            Matcher m = STYLE.matcher(read(sc, "tower_view.jsp"));
            if (m.find()) sb.append(m.group(1));
        } else if ("tower.js".equals(file)) {
            Matcher m = SCRIPT.matcher(read(sc, "tower_view.jsp"));
            while (m.find()) if (!m.group(1).contains("pageBuild")) sb.append(m.group(1)).append("\n;\n");
        } else if ("mine.js".equals(file)) {
            for (String f : new String[] { "_mine_ore.jsp", "_mine_char.jsp", "_tower_mine.jsp" }) {
                Matcher m = SCRIPT.matcher(read(sc, f));
                while (m.find()) sb.append(m.group(1)).append("\n;\n");
            }
        }
        return sb.toString().replace("<%=request.getContextPath()%>", ctx);
    }

    private static String read(ServletContext sc, String name) {
        try (InputStream in = sc.getResourceAsStream(DIR + name)) {
            if (in == null) return "";
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0;) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static byte[] gzip(byte[] b) {
        if (b.length == 0) return b;
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(b.length / 3 + 64);
            try (GZIPOutputStream g = new GZIPOutputStream(bo)) { g.write(b); }
            return bo.toByteArray();
        } catch (Exception e) {
            return new byte[0];
        }
    }

    private static String sha1(byte[] b) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(b);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) sb.append(String.format("%02x", d[i] & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(Arrays.hashCode(b));
        }
    }

    /** 자바스크립트 문자열(따옴표 포함) -- 인라인 스크립트에 넣으므로 &lt; 도 이스케이프. */
    private static String jsStr(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c < 0x20 || c == '<' || c == '>' || c == '&' || c == 0x2028 || c == 0x2029) sb.append(String.format("\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.append('"').toString();
    }
}

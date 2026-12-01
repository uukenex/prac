<%@ page pageEncoding="UTF-8" %><%--
  [2026-12-01] "불러오는 중에서 멈춘다는 유저가 많다 -- 너무 큰 파일은 나누자, 버그 없이, 속도가 관건" -- 광산/탑 화면 스크립트 조각 로더.
  tower.js / mine.js를 S55AssetController가 여러 조각(?h=조각 내용 해시)으로 나눠 준다. 여기서 조각을 한꺼번에 받고, 다 모이면 순서대로 이어 붙여
  파일마다 한 번에 실행한다(자바스크립트 내용은 예전 한 파일과 같다).
   - 받기가 멈추면(조각마다 몇 초 동안 한 바이트도 안 오면) 끊고 주소 끝에 r=1, r=2...를 붙여 다시 받는다(Cloudflare에 새 길로 -- 같은 번호라 다른 사람이 먼저 받아 둔 것도 쓴다).
   - 같은 날 "파일 받는 걸 Cloudflare 말고 웹소켓 서버에서" -- 목록의 a(웹소켓이 쓰는 서울 CloudFront 주소)가 있으면 처음은 거기서, 다시 받을 땐 Cloudflare와 번갈아.
   - 조각을 끝내 못 받으면(다른 배포의 조각 404 포함) 그 파일은 통파일(?v=빌드)로 한 번 더, 그래도 못 받으면 아래에 "다시 시도" 띠.
   - 예전엔 화면을 읽는 도중에 실행됐다. 이제는 받은 뒤라 화면을 다 읽은 다음일 수 있어, 그때 스크립트가 거는 DOMContentLoaded(와 load) 처리는
     실행 직후 바로 불러 준다(탑 화면 시작 처리 -- 예전처럼 두 파일을 모두 실행한 뒤에).
   - 쓰는 법: S55Load(목록 JSON, 진행(받은 수, 전체)), 실행 뒤에 할 일은 S55Load.ready(함수).
--%>
<script>
window.S55Load = window.S55Load || (function () {
  var STALL = [6000, 9000, 14000, 20000], TRIES = 4, readyQ = [], ran = false;
  function bust(u, n) { return n ? u + (u.indexOf('?') < 0 ? '?' : '&') + 'r=' + n : u; }
  // 하나 받기 -- 멈추면 끊고 다시(최대 tries번). want(글자 수)가 있으면 다 받았는지 확인. alt(다른 주소 앞부분)가 있으면 0, 2번째는 거기서, 1, 3번째는 이 화면 주소로.
  function get(url, want, tries, ok, fail, alt) {
    var n = 0;
    (function go() {
      var x = new XMLHttpRequest(), over = false, timer = 0;
      function arm() { clearTimeout(timer); timer = setTimeout(function () { if (over) return; over = true; try { x.abort(); } catch (e) { } again(); }, STALL[Math.min(n, STALL.length - 1)]); }
      function again() { n++; if (n >= tries) fail(404); else setTimeout(go, 250); }
      x.onreadystatechange = function () {
        if (over) return;
        if (x.readyState === 2 || x.readyState === 3) { arm(); return; }
        if (x.readyState !== 4) return;
        over = true; clearTimeout(timer);
        var t = x.status === 200 ? x.responseText : null;
        if (t && (!want || t.length === want)) ok(t);
        else if (x.status === 404 && !(alt && n % 2 === 0)) fail(404); // 다른 배포의 조각 -- 다시 받아도 없다(CloudFront의 404는 이 화면 주소로 한 번 더)
        else again();
      };
      x.onprogress = function () { if (!over) arm(); };
      try { x.open('GET', (alt && n % 2 === 0 ? alt : '') + bust(url, n), true); x.send(); } catch (e) { over = true; again(); return; }
      arm();
    })();
  }
  function failUi() {
    var d = document.createElement('div');
    d.style.cssText = 'position:fixed;left:0;right:0;bottom:0;z-index:2147483647;background:#3a1a24;color:#fff;padding:14px 16px;font:14px/1.5 sans-serif;text-align:center;box-shadow:0 -2px 8px rgba(0,0,0,.5)';
    d.innerHTML = '⚠️ 화면 파일을 받지 못했어요. 인터넷 연결을 확인하고 <a href="#" style="color:#ffd23f;font-weight:bold">다시 시도</a>해 주세요.';
    d.getElementsByTagName('a')[0].onclick = function (e) { if (e && e.preventDefault) e.preventDefault(); location.reload(); };
    (document.body || document.documentElement).appendChild(d);
  }
  function exec(code, name) {
    var s = document.createElement('script');
    s.text = code + '\n//# sourceURL=' + name;
    (document.head || document.documentElement).appendChild(s); // 인라인 스크립트는 붙이는 순간 실행된다
  }
  function later(f) { setTimeout(function () { throw f; }, 0); }
  // 모두 모이면 순서대로 실행. 화면을 이미 다 읽었으면 DOMContentLoaded(다 그렸으면 load) 처리를 잡아 두었다가 바로 불러 준다.
  function run(names, texts) {
    var late = document.readyState !== 'loading', done = document.readyState === 'complete', q = [], dAdd = document.addEventListener, wAdd = window.addEventListener;
    if (late) document.addEventListener = function (t, f) { if (t === 'DOMContentLoaded' && f) { q.push([document, f, t]); return; } return dAdd.apply(this, arguments); };
    if (done) window.addEventListener = function (t, f) { if (t === 'load' && f) { q.push([window, f, t]); return; } return wAdd.apply(this, arguments); };
    try {
      for (var i = 0; i < texts.length; i++) exec(texts[i], names[i]);
    } finally {
      if (late) { try { delete document.addEventListener; } catch (e) { } if (document.addEventListener !== dAdd) document.addEventListener = dAdd; }
      if (done) { try { delete window.addEventListener; } catch (e) { } if (window.addEventListener !== wAdd) window.addEventListener = wAdd; }
    }
    ran = true;
    var r = readyQ; readyQ = [];
    for (var j = 0; j < r.length; j++) { try { r[j](); } catch (e) { later(e); } }
    if (q.length) setTimeout(function () {
      for (var k = 0; k < q.length; k++) {
        var ev; try { ev = new Event(q[k][2]); } catch (e) { ev = { type: q[k][2] }; }
        try { if (typeof q[k][1] === 'function') q[k][1].call(q[k][0], ev); else if (q[k][1].handleEvent) q[k][1].handleEvent(ev); } catch (e) { later(e); }
      }
    }, 0);
  }
  var api = function (groups, prog) {
    var total = 0, got = 0, left = groups.length, bad = false, names = [], texts = [];
    for (var a = 0; a < groups.length; a++) total += Math.max(1, groups[a].p.length);
    function tick() { got++; if (prog) { try { prog(got, total); } catch (e) { } } }
    function fin() { if (--left === 0 && !bad) run(names, texts); }
    function whole(gi) { // 조각을 못 받았다 -- 통파일로 한 번 더
      var g = groups[gi];
      get(g.w, 0, TRIES, function (t) { texts[gi] = t; fin(); }, function () { if (!bad) { bad = true; failUi(); } }, g.a);
    }
    groups.forEach(function (g, gi) {
      names[gi] = g.n;
      if (!g.p.length) { whole(gi); return; }
      var parts = new Array(g.p.length), need = g.p.length, gave = false;
      g.p.forEach(function (u, pi) {
        get(u, g.l && g.l[pi], TRIES, function (t) {
          if (gave) return;
          parts[pi] = t; tick();
          if (--need === 0) { texts[gi] = parts.join(''); fin(); }
        }, function () { if (!gave) { gave = true; whole(gi); } }, g.a);
      });
    });
  };
  api.ready = function (f) { if (ran) f(); else readyQ.push(f); };
  return api;
})();
</script>

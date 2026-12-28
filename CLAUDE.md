# 작업 규칙

## 세션 시작 시 최우선 확인
- **리포지토리 루트에 `HANDOFF.md`가 있으면, 다른 어떤 작업보다 먼저 그 내용부터
  (그대로 복붙하지 말고 다시 정리해서) 사용자에게 알려줄 것.** 특히 "다른컴퓨터에서
  작업한 것 확인해줘" 같은 요청을 받았을 때 최우선 순위. 관련 작업이 실제로 마무리되면
  `HANDOFF.md`를 삭제하거나 최신 상태로 갱신할 것.

## Git
- **2026-09-03부터: 앞으로는 master에서 바로 작업.** 별도 feature 브랜치 안 만들고 master에서 직접 수정 → 커밋 → push까지 진행.
- 파일 수정은 권한 확인 없이 바로 처리.
- 커밋 요청 시 push까지 자동으로 처리. PR 링크도 함께 제공(브랜치 작업 시).

## 앱 실행 구조
Spring Boot 웹앱. 채팅 명령어는 아래 형태로 HTTP GET 요청이 들어옴:

```
GET /loa/chat
  ?param0=/{명령어}
  &sender={유저명}/{방이름}
  &fulltxt=/{전체입력}
  &room={방이름}
  &param1=
  &param2=
```

예시:
- `param0` → `/ㄱ` (명령어, 인코딩됨)
- `sender` → `일어난다람쥐/카단` (유저명/캐릭터명)
- `room` → `람쥐봇 문의방`

라이브 서버: `http://rgb-tns.dev-apc.com` (예: `http://rgb-tns.dev-apc.com/loa/chat?...`, 웹뷰는 `/loa/tower-view?userName=...`).

## 라이브 `/loa/chat`을 curl로 직접 테스트하기
- **git-bash에서 curl로 `param0=/이미지갱신` 같은 값을 보내면 MSYS가 "/"로 시작하는 부분을
  Windows 경로로 멋대로 변환해버림**(예: `/이미지갱신` → `C:/Program Files/Git/이미지갱신`,
  한글도 그 과정에서 깨짐). `--data-urlencode`를 써도 안의 값이 "/"를 포함하면 걸림.
  → **한글 명령어는 미리 UTF-8 percent-encoding으로 직접 만들어서, "http://"로 시작하는
  완성된 URL 문자열 하나를 curl에 넘길 것** (이러면 MSYS가 경로로 오인 안 함):
  ```powershell
  # PowerShell에서 UTF-8 hex 계산
  [System.Text.Encoding]::UTF8.GetBytes("/이미지갱신") | ForEach-Object { "%{0:X2}" -f $_ } | Out-String
  ```
  ```bash
  # bash에서는 이렇게 완성된 URL 하나로 호출 (param0=/xxx 를 별도 인자로 안 넘김)
  curl "http://rgb-tns.dev-apc.com/loa/chat?param0=%2F...&sender=BG&room=t&fulltxt=%2F..."
  ```
  이거 안 하면 서버가 명령어를 못 알아듣고 응답이 빈 문자열로 옴(에러 없이 조용히 실패라
  더 헷갈림 — 2026-09-03에 이걸로 한참 헤맴).

## nekos.best(동료 초상화 API) 관련
- API(`https://nekos.best/api/v2/neko`)는 **User-Agent 헤더가 없으면 403** — `"APP_NAME
  (CONTACT_INFO)"` 형식 필요(문서: https://docs.nekos.best/getting-started/api-reference.html#user-agent).
  `BotS5ServiceImpl.fetchRandomNekoImage()`에 `"RgbTowerBot/1.0 (https://rgb-tns.dev-apc.com)"`
  헤더를 달아서 고쳐둠(2026-09-03).
- **API가 돌려주는 이미지 CDN 경로 자체는 Cloudflare JS 챌린지("Just a moment...")가 걸려있어서
  curl 등 스크립트로는 이미지 바이트를 못 받아옴**(User-Agent를 정상 브라우저 값으로 바꿔도
  동일). 실제 유저 브라우저의 `<img>` 태그 렌더링이 되는지는 아직 실브라우저로 확인 못 했음
  — 안 보인다는 얘기 나오면 이 챌린지가 원인일 가능성부터 볼 것.

## DB 스크립트 실행 (sqlplus)
- **DB 접속 정보(계정/비번/host:port/SERVICE_NAME) 기억 정책**(2026-09-04 최초 지시,
  2026-09-12 완화): 사용자 본인 컴퓨터(로컬 세션)에서 작업할 때는 Claude 메모리(리포지토리
  밖, `~/.claude/projects/.../memory/`)에 접속정보를 기억해두고 재사용해도 된다. 단
  **어떤 경우에도 이 정보를 리포지토리 파일이나 커밋에 남기지 말 것** — `.sql` 마이그레이션
  파일, CLAUDE.md 등 git으로 추적되는 파일에는 절대 실제 계정/비번을 적지 않는다(메모리
  파일만 예외). 로컬이 아닌 환경(다른 사용자, 원격/클라우드 세션 등)에서는 여전히 매번
  물어볼 것.
- DB 문자셋은 `KO16MSWIN949`(CP949)인데, 이 저장소에서 만드는 `.sql` 파일은 UTF-8로 저장됨.
  `export NLS_LANG=KOREAN_KOREA.AL32UTF8` 후 sqlplus로 실행해도 **완전히 안전하지 않음** —
  2026-09-02에 이렇게 실행하고 sqlplus로 재조회했을 땐 한글이 정상으로 "보였지만", 실제
  라이브 봇(JDBC)에서는 그 값이 깨져서 나왔음(git-bash↔sqlplus.exe↔Windows 콘솔 코드페이지를
  거치는 동안 어딘가에서 재변환됨 — sqlplus 자체 조회 결과는 같은 경로로 왕복하니 겉보기엔
  맞는 것처럼 보이는 함정이 있었음).
- **한글 리터럴이 들어간 INSERT/UPDATE를 sqlplus로 DB에 반영할 땐, 한글을 SQL 파일에 직접
  쓰지 말고 CP949(=KO16MSWIN949) 바이트를 HEXTORAW로 넣는 방식을 쓸 것** (ASCII만 있는
  파일이라 인코딩 경로 자체가 개입할 여지가 없음):
  ```powershell
  $enc = [System.Text.Encoding]::GetEncoding(949)
  $hex = -join ($enc.GetBytes('한글문자열') | ForEach-Object { $_.ToString('X2') })
  # → UPDATE tbl SET col = UTL_RAW.CAST_TO_VARCHAR2(HEXTORAW('<hex>')) WHERE ...
  ```
  적용 후엔 `RAWTOHEX(UTL_RAW.CAST_TO_RAW(col))`로 저장된 바이트가 의도한 hex와 정확히
  일치하는지 확인하고(터미널 렌더링에 의존하지 않는 방식), **가능하면 실제 앱(JDBC) 쪽
  출력으로도 한 번 더 확인**할 것 — sqlplus 왕복 결과만 믿지 말 것.
  참고 예시: `src/main/resources/ddl/S5_MONSTER_RENAME_HEX.sql`
- 조회(SELECT)만 할 땐 `export NLS_LANG=KOREAN_KOREA.AL32UTF8` 정도로 충분.
- **(2026-10-22) S5 데이터를 SQL로 직접 고친 뒤에는 채팅 `/갱신`(관리자)으로 서버 공유 캐시를 비울 것.** 앱이 장비 목록/동료별 장비/유저 층 보드는 최대 60초,
  몬스터/층/뽑기/업적/전설 마스터는 최대 10분 메모리에 들고 있다(`S5RequestCache` 공유 캐시). 앱을 거친 변경은 즉시 반영되고, 직접 SQL만 이 지연이 있다.
- **이모지(surrogate pair, 4바이트 UTF-8)를 sqlplus로 직접 INSERT해서 왕복 테스트하면 그
  결과를 믿지 말 것** — 위 한글 CP949 함정과 같은 경로(git-bash↔sqlplus.exe↔Windows 콘솔
  코드페이지)에서 이모지도 깨진다(2026-09-05에 `NVARCHAR2`/`NCLOB` 컬럼으로 이미 바꿔둔
  컬럼에 이모지를 직접 INSERT했는데도 sqlplus에서 넣고 바로 조회하면 `?`/`？`로 깨져서 보여서
  "고친 게 안 먹히나?" 헷갈렸음 — 실제로는 컬럼은 정상, 터미널 왕복 경로만 문제였음).
  → **이모지가 실제로 잘 들어가는지 확인할 땐 `UNISTR('\D83C\DFB2')`처럼 UTF-16 서로게이트
  페어를 코드값(순수 ASCII 이스케이프)으로 직접 써서 INSERT하고, 조회도 `ASCIISTR(col)`로
  받아서(터미널에 이모지 글자 자체를 안 띄우고 `\D83C\DFB2` 같은 이스케이프 문자열로) 비교할
  것** — 이러면 스크립트 파일 자체는 ASCII만 있어서 인코딩 경로가 전혀 개입 안 함.
  참고 예시: `src/main/resources/ddl/S5_WORD_HIS_EMOJI_FIX.sql`(마이그레이션),
  그 마이그레이션 검증 시 실제로 쓴 쿼리 -- `INSERT INTO t (REQ) VALUES
  (UNISTR('test\D83C\DFB2dice')); SELECT ASCIISTR(REQ) FROM t;`.

## 광산 우편 -- DB로 보내기 (2026-11-20)
- 우편은 코드(`S55MineServiceImpl.MINE_MAILS`) 말고 **DB 표 `TBOT_S55_MAIL`에 한 줄 넣으면 배포 없이** 우편함에 뜬다(60초 캐시 -- 바로 보이게 하려면 채팅 `/갱신`). 표 설명: `src/main/resources/ddl/S55_MAIL.sql`.
  - `MAIL_ID`(20자, 받았는지는 유저 아이템 `MAIL_<ID>` -- 재사용 금지), `TITLE`/`BODY`(NVARCHAR2), `ITEMS`=`코드:개수,코드:개수`, `RECIPIENTS`=`이름|이름`(비우면 모두), `USE_YN`='N'이면 숨김.
  - 한글/이모지는 sqlplus에 직접 쓰지 말고 `UNISTR('\XXXX')`로(ASCII만 있는 SQL), 확인은 `ASCIISTR(TITLE)`.
  - 앞으로 우편 지급 요청은 이 표로 처리한다(코드 우편 추가 대신). 라이브 지급이라 대상/수량은 사용자 확인 후.
  - (2026-12-08) **우편은 만든 지 3일(`CREATED_AT`)이 지나면 목록에서 빠지고 한 시간에 한 번 지워진다**(안 받아도). 받은 우편은 바로 목록에서 빠진다. 코드 우편(`MINE_MAILS`)은 더는 싣지 않는다.
    오래 남겨야 하는 우편은 `CREATED_AT`을 미래로 넣지 말고 사용자와 상의할 것.
  - (2026-11-27) 월드보스(거룡/베히모스) 보상은 앱이 이 표에 사람마다 한 통씩 넣는다(MAIL_ID `WB...`, 받는 사람 한 명, ITEMS에 장비 코드도). 받으면 줄을 지운다(MAIL_ 아이템 안 씀). 코드: `S55MineServiceImpl.mineWbBagSend / mineMailClaim / mineMailGive`.

## 시즌 5.5(광산) 화면 파일 구조 (2026-11-03 경량화)
- 광산 게임은 "시즌 5.5"로 부른다. 탑 화면(tower_view.jsp)의 큰 CSS/JS는 HTML에 싣지 않고 `/loa/s55/tower.css`, `/loa/s55/tower.js`, `/loa/s55/mine.js`(?v=빌드 번호, 1년 캐시)로 따로 내려간다(S55AssetController).
  - (2026-12-01) "불러오는 중에서 멈춤"(Cloudflare가 큰 파일을 서버에서 받아 가다 멈춤) 대책: 모두 gzip, tower.js/mine.js는 **내용 해시 조각(?h=)으로 나눠** `_s55_loader.jsp`(S55Load)가 한꺼번에 받고(멈추면 r=1,2..로 다시, 끝내 못 받으면 통파일 ?v=, 그래도 안 되면 "다시 시도" 띠) 이어 붙여 한 번에 실행한다. tower.css도 ?h= 내용 해시. 설정 S55_WS_HOST(웹소켓용 서울 CloudFront)가 있으면 화면 파일은 그 주소에서 먼저 받는다(Cloudflare는 새로 받을 때 40%쯤 15초+ 멈췄고 CloudFront는 0건 -- 2026-12-01 측정).
    화면에 `<script src=".../s55/mine.js">`를 다시 넣지 말 것 -- 새 화면에서 쓰려면 `_s55_loader.jsp` 포함 + `S55Load(S55AssetController.loadJson(application, ctx, build, "mine.js"))`, 실행 뒤 할 일은 `S55Load.ready(함수)`.
- **수정은 예전 자리 그대로**: tower_view.jsp 안 `<%-- 원본 스타일 / 원본 스크립트 --%>` 주석 속 `<style>`/`<script>`, 그리고 _mine_ore.jsp / _mine_char.jsp / _tower_mine.jsp의 `<script>`. 컨트롤러가 이 파일들에서 블록을 뽑는다(서버 재시작 때 한 번 읽어 메모리에).
  그 안에서 쓸 수 있는 JSP 식은 `<%=request.getContextPath()%>` 하나뿐(다른 JSP 식이나 `--%>`를 넣지 말 것). 빌드 확인 스크립트(pageBuild)는 HTML에 그대로 남는다.
- 서버 코드: 광산은 `S55MineServiceImpl`(부모 클래스, 약 5,400줄), 탑(시즌 5)은 `BotS5ServiceImpl extends S55MineServiceImpl`(빈은 이것 하나). 둘이 같이 쓰는 도우미(intVal/strVal/RND/isMineAdmin 등)는 부모 쪽 맨 끝에 있다.
  광산 쪽 멤버는 private 없이(패키지 공개) 둔다 -- 탑 쪽에서도 부를 수 있게.
- 1초 턴: 화면은 `/api/tower-mine-tick` 하나로 위치 알림 + 전투 턴(c=1) + 환경 턴(e=1) + 몬스터 상태(m=1)를 함께 보낸다. 전투/환경 턴 체력은 메모리(MINE_HP_VIRT)에 두고 15초마다/쓰러질 때 DB에 쓴다.

## 월드보스 (2026-12-28 요일제)
- 하루(KST)가 한 판: 월·수·금 진거룡 / 화·목·토 진베히모스 / 일 산타슬라임(1/2부터 킹슬라임). 0시에 나와 체력 5%가 닳으면 물러나고 30분 뒤 다시, 100%면 그날 끝. 그날 못 잡으면 0시에 다음 보스.
- 보상: 1%마다 구간 보상 + 오늘 요일석(미스릴 원석과 같은 개수), 5%마다 처치 보상(슬라임은 진 장비 확률 -- `mineKsKillReward`. 진 용의 반지(`TRUE_WYRM_RING`, 용의 반지와 같은 효과 · 조화의 반지에 각인)는 진거룡 · 슬라임 0.5%, 유물 감정 0.1% -- `mineWyrmTrueRoll`). 사람마다 모아 5%마다(길면 10분마다) 우편 한 통. 코드: `S55MineServiceImpl.mineWbApply / mineKsApply / mineWbdSegment / mineWbdRoundEnd / mineWbdFlush`.
- `MINE_WB_POOL`의 첫 칸, `AWS_/TBS_/KSS_<n>`, `MINE_AWK_C<n>` 등의 n은 맵 주기가 아니라 날짜 번호(1970-01-01부터 며칠째).

## 오늘 월드보스 바꾸기 -- 배포/재시작 없이
- `TBOT_S5_CONFIG`의 `MINE_WB_SET`에 `yyyyMMdd|보스`를 넣고 채팅 `/갱신`. 보스 2 진거룡 / 3 진베히모스 / 4 슬라임. 오늘 날짜만 따르고, 한 번 읽으면 `-`로 비운다.
  그 보스를 가득 찬 체력으로 바로 부르고 진행 중인 회차는 끝낸다. `MINE_WB_POOL`을 직접 고치면 서버가 덮어쓰니 이 칸을 쓸 것.
- 라이브 변경이라 사용자 확인 후 진행.

## NPC 대화 사전 (2026-11-05)
- **광산(시즌 5.5) 업데이트를 할 때마다 `src/main/resources/s5/npc_talk.txt`에 그 소식을 NPC 대사로 한 줄 이상 추가할 것**(사용자 지시 -- 따로 공지하는 대신 사전에 등록하는 자동화).
  형식: `@yyyy-MM-dd` 줄 아래에 대사만(날짜는 대사에 넣지 않음, `#` 주석). 날짜로부터 14일 동안 왕도 주민과 마을 NPC가 가끔 말풍선으로 말한다(`S55MineServiceImpl.mineNpcTalk`, 배포 때 다시 읽음).
  - 마을 사람이 소문 전하듯 짧게("~래요", "~라던데요?"). 보스 공략법이나 밤 효과 같은 숨은 규칙은 직접 설명하지 않는다(사용자: 인게임 설명 불필요).
  - 버그 수정처럼 유저가 느끼지 못하는 변경은 넣지 않는다. 같은 커밋에 함께 넣는다.

## 오케스트레이션 (개발 담당 + 점검 담당, 2026-10-07)
- 메인 Claude가 **개발 담당**: 요구 분석 -> 구현 -> 커밋/푸시, 점검 결과 취합/반영.
- 점검 담당은 `.claude/agents/`의 서브에이전트(이 폴더만 git으로 추적, `.gitignore` 참고 -- 다른 컴퓨터는 pull 후 새 세션부터 인식):
  - `security-reviewer`: 인증/세션/접근 제어, 인젝션/XSS, 비밀번호·키 노출, 의존성 취약점.
  - `db-reviewer`: MyBatis 쿼리/인덱스/풀스캔, 로그성 테이블 증가와 정리 정책, 스케줄 부하, 동시성.
- 점검 담당은 **읽기 전용, 발견 사항만 보고**(코드/DB 수정 금지). 수정은 개발 담당이 하고, 라이브 DB 변경은 사용자에게 확인 후 진행.
- 서브에이전트는 사용자가 요청하거나 허락할 때만 실행(평소엔 큰 변경이 끝났을 때 "점검을 돌릴까요?"라고 제안만). DB 점검에 필요한 접속 정보는 메모리(로컬 세션)에서 프롬프트로 전달하고 리포지토리에는 쓰지 않는다.

#테스트
- **라이브 DB/서버에서 게임 로직을 실행하는 테스트는 반드시 관리자 계정 `일어난다람쥐/카단`으로만 할 것**(2026-10-22 지시).
  관리자 계정은 롤백하지 않고 실제로 반영해도 된다(같은 날 추가 지시) -- 관리자 계정은 `/탑랭킹` 집계에서 제외돼 있다
  (`TBOT_S5_CONFIG.RANK_EXCLUDE_USERS`, `S5_RANK_EXCLUDE.sql`).
  실제 유저 계정(예: 로스터리, 도륙이냥/달소)으로는 주사위/장착/해체/합성/강화 등 어떤 서비스 메서드도 실행하지 않는다 -- 롤백되더라도
  테스트하는 동안 그 유저의 행이 잠겨 실제 플레이가 멈출 수 있고, 남의 계정으로 테스트하는 것 자체를 원치 않음.
  - 특정 유저 상황을 재현해야 하면 그 유저 데이터를 관리자 계정에 복제해서(예: 2026-10-21 로스터리 -> 관리자 복제, `BAK1021_*` 백업 후 진행) 관리자 계정으로 테스트한다.
  - 원인 분석을 위한 읽기 전용 조회(SELECT, 액션 로그 `TBOT_S5_WORD_HIS` 확인 등)는 괜찮다. 실행/쓰기만 관리자 계정으로 제한.
  - 관리자 계정이 전투 중이라 테스트가 막히면 관리자 계정 상태를 바꿔서 진행해도 된다(관리자 계정은 실제 반영 허용).
- **(2026-10-29) 광산에 새 아이템(장비/재료/조각/치장 등)을 추가하면, 배포 여부와 상관없이 관리자 계정에 바로 넣어 둘 것**(테스트용, 사용자 지시).
  장비는 최고 단계·최고 등급으로(`TBOT_S5_MINE_ITEM`), 재료는 넉넉히(`TBOT_S5_USER_ORE`), 기존 값보다 줄이지 않게 `GREATEST`로 MERGE.
  넣기 전 `BAKmmdd_ADMIN_*`로 백업, 넣은 뒤 `/갱신`. 보스 고유 증표는 재료로 1개씩만 넣고 `TOKEN_*` 플래그(첫 처치 기록)는 건드리지 않는다.

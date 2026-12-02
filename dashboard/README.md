# dashboard

api 의 빈 호출 그래프를 그리고, 요청 하나가 거친 경로를 시그널로 재생하는 Next.js 대시보드입니다.

- **그래프** — api 가 실행 중인 스프링 컨텍스트에서 읽은 빈(controller · usecase · service · adapter)과 생성자 주입 관계, DB·외부 시스템. 빈을 추가하면 그래프도 따라 바뀝니다.
- **재생** — 엔드포인트를 호출하면 응답 헤더의 transaction id(`X-Transaction-Id` = traceId)로 Tempo 에서 실제 트레이스를 가져와, 호출 순서대로 간선을 따라 시그널이 움직이고 도착한 노드가 발화합니다. 실패한 요청은 예외가 거슬러 올라간 경로가 빨갛게 돌아갑니다.
- **graph / neural** — Obsidian 그래프 뷰처럼 힘 기반 배치, 또는 신경망처럼 계층 열 배치. 노드는 드래그할 수 있고, 마우스를 올리면 이웃만 밝아집니다.
- **실시간** — 켜 두면 대시보드 밖(curl, 다른 클라이언트)에서 들어온 요청도 Tempo 에 잡히는 대로 재생합니다. Tempo 검색 반영까지 5~10초 걸립니다.

## 실행

작업 공간 루트에서 인프라·api 와 함께 띄웁니다.

```bash
make up          # http://localhost:3001
```

dashboard 만:

```bash
make dashboard-up
```

api 가 `otel` 프로필로 떠 있어야 트레이스를 재생할 수 있습니다(`make up` 이 그렇게 띄웁니다). 그래프만 볼 때는 api 만 있으면 됩니다.

| 환경 변수 | 기본값 | 뜻 |
|---|---|---|
| `API_URL` | `http://localhost:8080` | 호출 그래프와 엔드포인트 호출 대상 |
| `TEMPO_URL` | `http://localhost:3200` | 트레이스 조회 |
| `SERVICE_NAME` | `api` | Tempo 검색에서 거를 서비스 이름 |
| `DASHBOARD_PORT` | `3001` | `scripts/dashboard.sh` 가 쓰는 포트 (3000 은 Grafana) |

## 구조

```
src/
├── app/
│   ├── page.tsx                     대시보드 화면
│   └── api/                         브라우저가 부르는 서버 라우트 (api·Tempo 주소는 서버만 안다)
│       ├── graph/route.ts           GET  api 의 /internal/call-graph
│       ├── invoke/route.ts          POST 엔드포인트 대신 호출 (설정된 api 의 /api/* 만 허용)
│       └── traces/
│           ├── route.ts             GET  최근 요청 (Tempo 검색)
│           └── [traceId]/route.ts   GET  트레이스 → 재생 순서(hops). 아직 수집 전이면 202
├── components/Dashboard.tsx         엔드포인트 목록·요청 편집·최근 요청·호출 로그
└── lib/
    ├── graph-engine.ts              캔버스 그래프 엔진 (배치, 발화, 시그널 애니메이션)
    ├── server/tempo.ts              OTLP 스팬 → hops 변환
    ├── samples.ts                   엔드포인트별 예시 요청 본문
    └── types.ts
```

### 트레이스를 재생 순서로 바꾸는 방법 (`lib/server/tempo.ts`)

1. 스팬 중 `layer`·`class` 속성이 있는 것(api 의 계층 AOP 스팬)과 `query` 스팬(SQL)을 노드로 본다.
2. 각 노드 스팬에서 가장 가까운 노드 조상을 찾아 `조상 → 자신` 을 호출 하나(hop)로 만든다. 시작 시각 순으로 정렬한다.
3. 상태가 ERROR 인 계층 스팬을 깊은 것부터 이어 errorPath 를 만든다.

주입 관계에 없는 호출도 실제로 일어났다면 점선으로 그립니다. 예: 커밋 시점에 flush 된 INSERT·UPDATE 는 유스케이스 스팬 아래에서 실행되므로 `PlaceOrderUseCaseImpl → h2` 로 나옵니다.

## 개발

```bash
npm run lint
npx tsc --noEmit
npm run build
```

Next.js 16 입니다. `AGENTS.md` 대로 코드를 고치기 전에 `node_modules/next/dist/docs/` 의 해당 문서를 확인합니다(라우트 핸들러의 `params` 는 Promise, `cacheComponents` 에서는 요청 시점에 돌아야 하는 GET 핸들러에 `connection()` 을 둡니다).

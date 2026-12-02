import type { InvokeResult } from "./types";

/**
 * 대시보드 사이드바의 시나리오. 각 시나리오는 api 를 정해진 순서로 호출하고,
 * 앞 응답의 id(회원·상품·쿠폰·주문)를 다음 요청에 넘긴다.
 * 매번 회원·상품·쿠폰을 새로 만들어 이전 실행 데이터와 섞이지 않는다.
 */

/** 동시 호출 시나리오에서 한꺼번에 보내는 요청 수 */
export const CONCURRENCY = 5;

export interface Call {
  method: "GET" | "POST";
  path: string;
  body?: unknown;
}

/** 단계 하나의 결과. 동시 호출은 여러 응답이 한 단계로 묶인다 */
export interface StepResult {
  label: string;
  results: InvokeResult[];
  /** 기대한 결과와 같은가 (실패를 기대한 단계는 실패해야 true) */
  pass: boolean;
  /** 예: "201", "201 ×1 · 409 ×4" */
  summary: string;
}

export class ScenarioAbort extends Error {}

export interface ScenarioContext {
  /** 한 건 호출. expect 와 결과가 다르면 단계를 실패로 표시하고, stopOnMismatch 면 시나리오를 멈춘다 */
  call(label: string, req: Call, expect?: Expect, stopOnMismatch?: boolean): Promise<InvokeResult>;
  /** 여러 건을 동시에 호출 */
  parallel(label: string, reqs: Call[], expect: (rs: InvokeResult[]) => boolean): Promise<InvokeResult[]>;
}

/** "ok" 는 2xx, "fail" 은 4xx·5xx 를 기대. 함수면 응답을 직접 판정 */
export type Expect = "ok" | "fail" | ((r: InvokeResult) => boolean);

export interface Scenario {
  id: string;
  name: string;
  description: string;
  /**
   * "vuln" 은 취약점 재현 시나리오. 단계의 기대값은 "안전하게 동작했을 때"의 결과라서,
   * 취약점이 남아 있으면 ✕ 가 나오고 고치면 ✓ 로 바뀐다
   */
  group?: "flow" | "vuln";
  run(ctx: ScenarioContext): Promise<void>;
}

// ------------------------------------------------------------------ 준비 단계

const rand = () => Math.random().toString(36).slice(2, 8);
const ok = (r: InvokeResult) => r.status >= 200 && r.status < 300;
const idOf = (r: InvokeResult) => (r.body as { id: number }).id;
const okCount = (rs: InvokeResult[]) => rs.filter(ok).length;

async function signUp(ctx: ScenarioContext, label = "회원가입") {
  const r = await ctx.call(label, {
    method: "POST",
    path: "/api/members",
    body: { email: `scenario-${rand()}@example.com`, password: "password123", name: "시나리오" },
  }, "ok", true);
  return idOf(r);
}

/** 회원 n 명을 동시에 만든다. 준비 단계라 하나라도 실패하면 멈춘다 */
async function signUpMany(ctx: ScenarioContext, n: number) {
  const rs = await ctx.parallel(
    `회원가입 ×${n}`,
    Array.from({ length: n }, () => ({
      method: "POST" as const,
      path: "/api/members",
      body: { email: `scenario-${rand()}@example.com`, password: "password123", name: "시나리오" },
    })),
    (rs) => rs.every(ok),
  );
  if (!rs.every(ok)) throw new ScenarioAbort("회원가입 실패");
  return rs.map(idOf);
}

async function registerProduct(ctx: ScenarioContext, price: number, stock: number) {
  const r = await ctx.call(`상품 등록 (${price.toLocaleString()}원, 재고 ${stock})`, {
    method: "POST",
    path: "/api/products",
    body: { name: `시나리오 상품 ${rand()}`, price, stock },
  }, "ok", true);
  return idOf(r);
}

async function createCoupon(ctx: ScenarioContext, totalQuantity = 100) {
  const now = Date.now();
  const r = await ctx.call(`쿠폰 발행 (1,000원 할인, ${totalQuantity}장)`, {
    method: "POST",
    path: "/api/coupons",
    body: {
      name: `시나리오 쿠폰 ${rand()}`,
      discountType: "FIXED",
      discountValue: 1000,
      minOrderAmount: 0,
      totalQuantity,
      validFrom: new Date(now - 86_400_000).toISOString(),
      validUntil: new Date(now + 365 * 86_400_000).toISOString(),
    },
  }, "ok", true);
  return idOf(r);
}

const issueCall = (couponId: number, memberId: number): Call => ({
  method: "POST",
  path: `/api/coupons/${couponId}/issues`,
  body: { memberId },
});

async function issueCoupon(ctx: ScenarioContext, couponId: number, memberId: number) {
  return idOf(await ctx.call("쿠폰 지급", issueCall(couponId, memberId), "ok", true));
}

const orderCall = (memberId: number, productId: number, quantity: number, issuedCouponId?: number): Call => ({
  method: "POST",
  path: "/api/orders",
  body: { memberId, items: [{ productId, quantity }], issuedCouponId },
});

const payCall = (orderId: number): Call => ({ method: "POST", path: "/api/payments", body: { orderId, method: "CARD" } });

const paymentStatus = (r: InvokeResult) => (r.body as { status?: string } | null)?.status;

// ------------------------------------------------------------------ 시나리오

export const SCENARIOS: Scenario[] = [
  {
    id: "happy",
    name: "정상 구매",
    description: "회원가입부터 쿠폰을 써서 주문하고 결제까지",
    async run(ctx) {
      const member = await signUp(ctx);
      const product = await registerProduct(ctx, 50_000, 100);
      const coupon = await createCoupon(ctx);
      const issued = await issueCoupon(ctx, coupon, member);
      const order = idOf(await ctx.call("주문하기 (2개, 쿠폰 사용)", orderCall(member, product, 2, issued), "ok", true));
      await ctx.call("결제하기", payCall(order), (r) => ok(r) && paymentStatus(r) === "APPROVED");
    },
  },
  {
    id: "cancel",
    name: "주문 취소",
    description: "결제 전 주문을 취소하면 재고와 쿠폰이 되돌아간다",
    async run(ctx) {
      const member = await signUp(ctx);
      const product = await registerProduct(ctx, 30_000, 10);
      const coupon = await createCoupon(ctx);
      const issued = await issueCoupon(ctx, coupon, member);
      const order = idOf(await ctx.call("주문하기 (3개, 쿠폰 사용)", orderCall(member, product, 3, issued), "ok", true));
      await ctx.call("주문 취소", { method: "POST", path: `/api/orders/${order}/cancel` }, "ok");
      await ctx.call("상품 조회 (재고 10 으로 복구)", { method: "GET", path: `/api/products/${product}` },
        (r) => ok(r) && (r.body as { stock: number }).stock === 10);
      await ctx.call("보유 쿠폰 조회 (미사용으로 복구)", { method: "GET", path: `/api/members/${member}/coupons` },
        (r) => ok(r) && JSON.stringify(r.body).includes(`"status":"ISSUED"`));
    },
  },
  {
    id: "out-of-stock",
    name: "재고 부족",
    description: "재고 1개인 상품을 2개 주문하면 거절된다",
    async run(ctx) {
      const member = await signUp(ctx);
      const product = await registerProduct(ctx, 20_000, 1);
      await ctx.call("주문하기 (2개, 거절 예상)", orderCall(member, product, 2), "fail");
    },
  },
  {
    id: "coupon-issue-race",
    name: "쿠폰 동시 지급",
    description: `같은 쿠폰을 회원 ${CONCURRENCY}명에게 동시에 지급한다. 발급 수량 충돌로 일부가 실패할 수 있다`,
    async run(ctx) {
      const coupon = await createCoupon(ctx);
      const members = await signUpMany(ctx, CONCURRENCY);
      // 지급 수가 쿠폰 발급 수량을 넘지 않고, 최소 한 건은 성공해야 한다
      const rs = await ctx.parallel(`쿠폰 지급 ×${CONCURRENCY} (동시)`, members.map((m) => issueCall(coupon, m)),
        (rs) => okCount(rs) >= 1);
      const issued = okCount(rs);
      await ctx.call(`쿠폰 조회 (발급 수량 ${issued} 이어야 함)`, { method: "GET", path: `/api/coupons/${coupon}` },
        (r) => ok(r) && (r.body as { issuedQuantity: number }).issuedQuantity === issued);
    },
  },
  {
    id: "coupon-issue-twice",
    name: "쿠폰 중복 지급",
    description: "같은 회원에게 같은 쿠폰을 두 번 지급하면 두 번째는 거절된다",
    async run(ctx) {
      const member = await signUp(ctx);
      const coupon = await createCoupon(ctx);
      await issueCoupon(ctx, coupon, member);
      await ctx.call("쿠폰 지급 (두 번째, 거절 예상)", issueCall(coupon, member), "fail");
    },
  },
  {
    id: "coupon-use-race",
    name: "쿠폰 동시 사용",
    description: `쿠폰 한 장으로 주문 ${CONCURRENCY}건을 동시에 넣으면 한 건만 성공해야 한다`,
    async run(ctx) {
      const member = await signUp(ctx);
      const product = await registerProduct(ctx, 10_000, 100);
      const coupon = await createCoupon(ctx);
      const issued = await issueCoupon(ctx, coupon, member);
      await ctx.parallel(`주문하기 ×${CONCURRENCY} (같은 쿠폰, 동시)`,
        Array.from({ length: CONCURRENCY }, () => orderCall(member, product, 1, issued)),
        (rs) => okCount(rs) === 1);
    },
  },
  {
    id: "stock-race",
    name: "재고 동시 차감",
    description: `재고 2개인 상품에 ${CONCURRENCY}명이 동시에 주문한다. 재고보다 많이 팔리면 안 된다`,
    async run(ctx) {
      const product = await registerProduct(ctx, 15_000, 2);
      const members = await signUpMany(ctx, CONCURRENCY);
      const rs = await ctx.parallel(`주문하기 ×${CONCURRENCY} (동시)`, members.map((m) => orderCall(m, product, 1)),
        (rs) => okCount(rs) <= 2);
      const sold = okCount(rs);
      await ctx.call(`상품 조회 (재고 ${2 - sold} 이어야 함)`, { method: "GET", path: `/api/products/${product}` },
        (r) => ok(r) && (r.body as { stock: number }).stock === 2 - sold);
    },
  },
  {
    id: "payment-fail",
    name: "결제 실패 · 중복 결제",
    description: "PG 한도(500만 원)를 넘는 결제는 거절되고, 같은 주문을 두 번 결제하면 두 번째는 거절된다",
    async run(ctx) {
      const member = await signUp(ctx);
      const expensive = await registerProduct(ctx, 6_000_000, 10);
      const big = idOf(await ctx.call("주문하기 (600만 원)", orderCall(member, expensive, 1), "ok", true));
      await ctx.call("결제하기 (한도 초과, 거절 예상)", payCall(big), (r) => !ok(r) || paymentStatus(r) === "FAILED");
      const product = await registerProduct(ctx, 40_000, 10);
      const order = idOf(await ctx.call("주문하기 (4만 원)", orderCall(member, product, 1), "ok", true));
      await ctx.call("결제하기", payCall(order), (r) => ok(r) && paymentStatus(r) === "APPROVED");
      await ctx.call("결제하기 (두 번째, 거절 예상)", payCall(order), "fail");
    },
  },
];

// ------------------------------------------------------------------ 취약점 재현
//
// 각 단계는 "안전하다면 이래야 한다"를 기대값으로 둔다. ✕ 가 나오면 취약점이 재현된 것이다.
// 동시성 취약점은 타이밍에 따라 한 번에 안 나올 수 있어 여러 라운드를 돌린다.

/** 동시성 취약점을 재현할 때 반복하는 횟수 */
const RACE_ROUNDS = 3;

const codeOf = (r: InvokeResult) => (r.body as { code?: string } | null)?.code;
const is5xx = (r: InvokeResult) => r.status >= 500;
const approved = (r: InvokeResult) => ok(r) && paymentStatus(r) === "APPROVED";
/**
 * 결제 응답이 OPTIMISTIC_LOCK 이면 PG 승인 뒤에 주문 갱신이 충돌해 롤백된 것이다.
 * 호출자에게는 409 지만 PG 쪽 돈은 이미 나갔다(서버 트레이스에 SYSTEM/ORPHAN_PG_APPROVAL 로 남는다)
 */
const orphaned = (r: InvokeResult) => codeOf(r) === "OPTIMISTIC_LOCK";

const memberCall = (email: string): Call => ({
  method: "POST",
  path: "/api/members",
  body: { email, password: "password123", name: "시나리오" },
});

export const VULN_SCENARIOS: Scenario[] = [
  {
    id: "vuln-double-pay",
    group: "vuln",
    name: "동시 이중 결제",
    description: `같은 주문에 결제 ${CONCURRENCY}건을 동시에 보낸다. 두 건 이상 승인되거나, PG 승인 후 롤백(고아 승인)되면 취약`,
    async run(ctx) {
      const member = await signUp(ctx);
      const product = await registerProduct(ctx, 10_000, 100);
      for (let round = 1; round <= RACE_ROUNDS; round++) {
        const order = idOf(await ctx.call(`주문하기 #${round}`, orderCall(member, product, 1), "ok", true));
        await ctx.parallel(`결제하기 ×${CONCURRENCY} (동시) #${round} — 승인 1건, 고아 승인 0건이어야 함`,
          Array.from({ length: CONCURRENCY }, () => payCall(order)),
          (rs) => rs.filter(approved).length === 1 && !rs.some(orphaned));
      }
    },
  },
  {
    id: "vuln-pay-cancel",
    group: "vuln",
    name: "결제 · 취소 경합",
    description: "결제와 주문 취소를 동시에 보낸다. 주문은 취소됐는데 결제는 승인된 채로 남으면 취약",
    async run(ctx) {
      const member = await signUp(ctx);
      const product = await registerProduct(ctx, 10_000, 100);
      for (let round = 1; round <= RACE_ROUNDS; round++) {
        const order = idOf(await ctx.call(`주문하기 #${round}`, orderCall(member, product, 1), "ok", true));
        const [pay] = await ctx.parallel(`결제 + 취소 (동시) #${round} — 한쪽만 성공, 고아 승인 0건이어야 함`,
          [payCall(order), { method: "POST", path: `/api/orders/${order}/cancel` }],
          // 둘 중 하나만 이겨야 한다. 결제가 PG 승인 후 롤백되면 안 된다
          (rs) => !orphaned(rs[0]) && ok(rs[0]) !== ok(rs[1]));
        await ctx.call(`주문 조회 #${round} — 결제 승인이면 PAID 여야 함`, { method: "GET", path: `/api/orders/${order}` },
          (r) => {
            const status = (r.body as { status?: string } | null)?.status;
            return ok(r) && (approved(pay) ? status === "PAID" : status === "CANCELLED");
          });
      }
    },
  },
  {
    id: "vuln-free-coupon",
    group: "vuln",
    name: "무단 쿠폰 발행 → 0원 결제",
    description: "인증 없이 100% 할인 쿠폰을 만들어 자기에게 지급하고 0원으로 주문·결제한다",
    async run(ctx) {
      const attacker = await signUp(ctx, "회원가입 (공격자)");
      const product = await registerProduct(ctx, 300_000, 10);
      const now = Date.now();
      const coupon = await ctx.call("쿠폰 발행 (100% 할인, 인증 없음) — 거절돼야 함", {
        method: "POST",
        path: "/api/coupons",
        body: {
          name: `무단 쿠폰 ${rand()}`,
          discountType: "RATE",
          discountValue: 100,
          totalQuantity: 1,
          validFrom: new Date(now - 86_400_000).toISOString(),
          validUntil: new Date(now + 86_400_000).toISOString(),
        },
      }, "fail");
      if (!ok(coupon)) return; // 막혔으면 더 진행할 수 없다(= 안전)
      const issued = idOf(await ctx.call("자기에게 쿠폰 지급", issueCall(idOf(coupon), attacker), "ok", true));
      const order = await ctx.call("주문하기 (30만 원 상품) — 결제 금액이 0 이면 안 됨",
        orderCall(attacker, product, 1, issued),
        (r) => !ok(r) || (r.body as { paymentAmount: number }).paymentAmount > 0);
      if (!ok(order)) return;
      await ctx.call("결제하기 (0원)", payCall(idOf(order)), (r) => !approved(r));
    },
  },
  {
    id: "vuln-impersonate",
    group: "vuln",
    name: "타인 정보 조회 · 명의 도용",
    description: "인증이 없어 남의 회원 정보·쿠폰을 보고, 남의 memberId 로 주문하고, 남의 주문을 취소할 수 있다",
    async run(ctx) {
      const victim = await signUp(ctx, "회원가입 (피해자)");
      await signUp(ctx, "회원가입 (공격자)");
      const product = await registerProduct(ctx, 20_000, 10);
      await ctx.call("피해자 회원 정보 조회 — 거절돼야 함", { method: "GET", path: `/api/members/${victim}` }, "fail");
      await ctx.call("피해자 보유 쿠폰 조회 — 거절돼야 함", { method: "GET", path: `/api/members/${victim}/coupons` }, "fail");
      await ctx.call("피해자 명의로 주문 — 거절돼야 함", orderCall(victim, product, 1), "fail");
      // 피해자가 직접 넣은 주문을 공격자가 취소한다
      const order = idOf(await ctx.call("주문하기 (피해자 본인)", orderCall(victim, product, 1), "ok", true));
      await ctx.call("피해자 주문 취소 (공격자) — 거절돼야 함", { method: "POST", path: `/api/orders/${order}/cancel` }, "fail");
    },
  },
  {
    id: "vuln-stock-hold",
    group: "vuln",
    name: "결제 없이 재고 묶기",
    description: "결제 대기 주문에 만료가 없어, 결제하지 않은 주문이 재고를 계속 붙잡는다",
    async run(ctx) {
      const hoarder = await signUp(ctx, "회원가입 (선점자)");
      const buyer = await signUp(ctx, "회원가입 (구매자)");
      const product = await registerProduct(ctx, 50_000, 3);
      await ctx.call("재고 전부 주문 (결제 안 함)", orderCall(hoarder, product, 3), "ok", true);
      await ctx.call("구매자 주문 — 미결제 선점이 풀려 있어야 함", orderCall(buyer, product, 1), "ok");
    },
  },
  {
    id: "vuln-hot-product",
    group: "vuln",
    name: "인기 상품 동시 주문",
    description: `재고가 넉넉한데도 ${CONCURRENCY}명이 동시에 주문하면 낙관적 락 충돌로 대부분 실패한다`,
    async run(ctx) {
      const product = await registerProduct(ctx, 10_000, 100);
      const members = await signUpMany(ctx, CONCURRENCY);
      await ctx.parallel(`주문하기 ×${CONCURRENCY} (동시, 재고 100) — 모두 성공해야 함`,
        members.map((m) => orderCall(m, product, 1)), (rs) => rs.every(ok));
    },
  },
  {
    id: "vuln-fcfs-coupon",
    group: "vuln",
    name: "선착순 쿠폰 동시 발급",
    description: `수량이 넉넉한 쿠폰을 ${CONCURRENCY}명이 동시에 받으면 낙관적 락 충돌로 대부분 실패한다`,
    async run(ctx) {
      const coupon = await createCoupon(ctx, 100);
      const members = await signUpMany(ctx, CONCURRENCY);
      await ctx.parallel(`쿠폰 지급 ×${CONCURRENCY} (동시, 수량 100) — 모두 성공해야 함`,
        members.map((m) => issueCall(coupon, m)), (rs) => rs.every(ok));
    },
  },
  {
    id: "vuln-dup-signup",
    group: "vuln",
    name: "같은 이메일 동시 가입",
    description: `같은 이메일로 ${CONCURRENCY}건을 동시에 가입하면 409 대신 500 이 나오고, 대소문자만 바꾸면 중복 가입된다`,
    async run(ctx) {
      const email = `dup-${rand()}@example.com`;
      await ctx.parallel(`회원가입 ×${CONCURRENCY} (같은 이메일, 동시) — 1건 성공, 나머지 409`,
        Array.from({ length: CONCURRENCY }, () => memberCall(email)),
        (rs) => okCount(rs) === 1 && rs.filter((r) => r.status === 409).length === CONCURRENCY - 1);
      await ctx.call("회원가입 (대문자 이메일) — 거절돼야 함", memberCall(email.toUpperCase()), "fail");
    },
  },
  {
    id: "vuln-dup-issue",
    group: "vuln",
    name: "같은 회원 동시 쿠폰 지급",
    description: `한 회원에게 같은 쿠폰을 ${CONCURRENCY}번 동시에 지급하면 409 대신 500 이 나온다`,
    async run(ctx) {
      const member = await signUp(ctx);
      const coupon = await createCoupon(ctx);
      await ctx.parallel(`쿠폰 지급 ×${CONCURRENCY} (같은 회원, 동시) — 1건 성공, 나머지 4xx`,
        Array.from({ length: CONCURRENCY }, () => issueCall(coupon, member)),
        (rs) => okCount(rs) === 1 && !rs.some(is5xx));
      await ctx.call("보유 쿠폰 조회 — 1장이어야 함", { method: "GET", path: `/api/members/${member}/coupons` },
        (r) => ok(r) && Array.isArray(r.body) && r.body.length === 1);
    },
  },
  {
    id: "vuln-server-errors",
    group: "vuln",
    name: "500 으로 새는 입력",
    description: "금액 오버플로, 없는 경로처럼 4xx 로 답해야 할 요청이 500 으로 나온다",
    async run(ctx) {
      const member = await signUp(ctx);
      const product = await registerProduct(ctx, 9_000_000_000_000_000_000, 10);
      await ctx.call("주문하기 (900경 원 × 2, 오버플로) — 4xx 여야 함", orderCall(member, product, 2),
        (r) => r.status >= 400 && r.status < 500);
      await ctx.call("없는 경로 조회 — 404 여야 함", { method: "GET", path: "/api/nope" }, (r) => r.status === 404);
    },
  },
];

export function judge(r: InvokeResult, expect: Expect): boolean {
  if (expect === "ok") return ok(r);
  if (expect === "fail") return !ok(r);
  return expect(r);
}

/** "201" 또는 "201 ×1 · 409 ×4" */
export function summarize(rs: InvokeResult[]): string {
  if (rs.length === 1) return String(rs[0].status);
  const counts = new Map<number, number>();
  for (const r of rs) counts.set(r.status, (counts.get(r.status) ?? 0) + 1);
  return [...counts.entries()].sort((a, b) => a[0] - b[0]).map(([s, n]) => `${s} ×${n}`).join(" · ");
}

/**
 * api 엔드포인트의 한글 설명. 키는 "METHOD 경로 템플릿" (api 의 매핑 그대로).
 * 새 엔드포인트를 만들면 여기에도 한 줄 추가한다.
 */
const LABELS: Record<string, string> = {
  "POST /api/members": "회원가입",
  "GET /api/members/{id}": "회원 조회",
  "GET /api/members/{memberId}/coupons": "보유 쿠폰 조회",
  "POST /api/coupons": "쿠폰 발행",
  "GET /api/coupons/{id}": "쿠폰 조회",
  "POST /api/coupons/{couponId}/issues": "쿠폰 지급",
  "POST /api/products": "상품 등록",
  "GET /api/products": "상품 목록",
  "GET /api/products/{id}": "상품 조회",
  "POST /api/orders": "주문하기",
  "GET /api/orders/{id}": "주문 조회",
  "POST /api/orders/{id}/cancel": "주문 취소",
  "POST /api/payments": "결제하기",
  "GET /api/payments/{id}": "결제 조회",
  "POST /internal/data-reset": "데이터 초기화",
};

const PATTERNS = Object.entries(LABELS).map(([key, label]) => {
  const [method, path] = key.split(" ");
  const regex = new RegExp(`^${path.replace(/\{\w+\}/g, "[^/]+")}/?$`);
  return { method, regex, label };
});

/** "POST", "/api/orders/12/cancel" 또는 "/api/orders/{id}/cancel" → "주문 취소". 모르는 경로는 null */
export function apiLabel(method: string, path: string): string | null {
  const m = method.toUpperCase();
  const p = path.split("?")[0];
  return PATTERNS.find((x) => x.method === m && x.regex.test(p))?.label ?? null;
}

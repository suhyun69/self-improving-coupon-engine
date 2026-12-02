/**
 * 엔드포인트별 예시 요청 본문. 대시보드에서 고친 뒤 보낼 수 있다.
 * 키는 "METHOD /path" (api 의 매핑 그대로).
 */
export const SAMPLE_BODIES: Record<string, unknown> = {
  "POST /api/members": { email: "buyer-{rand}@example.com", password: "password123", name: "구매자" },
  "POST /api/products": { name: "무선 키보드", price: 50000, stock: 100 },
  "POST /api/coupons": {
    name: "10% 할인",
    discountType: "RATE",
    discountValue: 10,
    maxDiscountAmount: 5000,
    minOrderAmount: 10000,
    totalQuantity: 1000,
    validFrom: "2026-01-01T00:00:00Z",
    validUntil: "2027-12-31T00:00:00Z",
  },
  "POST /api/coupons/{couponId}/issues": { memberId: 1 },
  "POST /api/orders": { memberId: 1, items: [{ productId: 1, quantity: 2 }], issuedCouponId: 1 },
  "POST /api/payments": { orderId: 1, method: "CARD" },
};

/** {rand} 를 매번 다른 값으로 바꿔 같은 요청을 반복해도 중복 오류가 나지 않게 한다 */
export function materialize(body: string): string {
  return body.replaceAll("{rand}", Math.random().toString(36).slice(2, 8));
}

/** 경로 변수 이름 목록. "/api/coupons/{couponId}/issues" → ["couponId"] */
export function pathVariables(path: string): string[] {
  return [...path.matchAll(/\{(\w+)\}/g)].map((m) => m[1]);
}

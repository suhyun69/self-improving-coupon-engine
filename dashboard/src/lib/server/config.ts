import "server-only";

/** 대시보드 서버가 붙는 곳. 브라우저는 이 주소를 모르고 /api/* 라우트만 부른다. */
export const API_URL = process.env.API_URL ?? "http://localhost:8080";
export const TEMPO_URL = process.env.TEMPO_URL ?? "http://localhost:3200";
/** Tempo 검색에서 이 서비스의 트레이스만 본다 (api 의 spring.application.name) */
export const SERVICE_NAME = process.env.SERVICE_NAME ?? "api";

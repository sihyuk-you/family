# Family Orbit (MVP)

`기획안-v3.md` + `ui-html-mobile-v3-samples` 기준으로 구현한 멀티 Family 공유 플랫폼입니다.

## 스택

- Backend: Spring Boot (Java 21), JPA, Flyway, JWT(HttpOnly Cookie)
- Frontend: Vite + TypeScript (모바일 우선 UI)
- DB: PostgreSQL (Docker Compose)
- 파일 저장: 로컬 디스크(`backend/uploads`)

## 실행

### Docker 배포 (Front + Back 단일 이미지)

```bash
docker compose up -d --build
```

- 앱: `http://localhost:8070`
- DB(PostgreSQL): `localhost:5433`

중지:

```bash
docker compose down
```

### 로컬 개발 실행

1. PostgreSQL 실행

```bash
docker compose up -d postgres
```

2. 백엔드 실행

```bash
cd backend
./gradlew bootRun
```

3. 프론트 실행

```bash
cd frontend
npm install
npm run dev
```

4. 접속

- Frontend: `http://localhost:5173`
- Backend: `http://localhost:8070`

## 기본 계정 (시드)

- 관리자: `관리자 / 010-0000-0000`
- 일반 사용자: `김민수 / 010-1111-1111`

## 구현 범위

- 인증: 이름+전화번호 로그인, 승인 대기/승인 상태, JWT 쿠키
- Family/권한: 관리자 Family CRUD, 사용자 Family 배정
- 채팅: 방 목록/생성/삭제, 메시지(TEXT/PHOTO/LOCATION), 증분 조회
- 사진: 다중 업로드, 썸네일 생성, 원본/썸네일 조회, 삭제
- 달력: 반복 시리즈(NONE/WEEKLY/MONTHLY/YEARLY), 월 dot 계산, 시리즈 CRUD
- 가족정보: 핀/CRUD
- NEW 배지: last_seen 기반 badges/seen API
- 구성원 색상: Family별 사용자 색상 조회/수정

## 주요 경로

- 백엔드: `backend/src/main/java/com/family/platform`
- DB 마이그레이션: `backend/src/main/resources/db/migration/V1__init_schema.sql`
- 프론트: `frontend/src/main.ts`, `frontend/src/style.css`

# CloudFront 조회 캐시와 조회수 API 분리

## 1. 배경과 문제

이 문서는 [공연 조회 API 성능 개선](./공연%20조회%20API%20성능%20개선.md)에서 확인한 단일 원본 서버의 한계를 후속 개선한 내용을 다룬다.

L1 캐시 적중률이 약 98.4%까지 올라간 상태에서도 10,000 목표 TPS에서 시스템 CPU가 98.78%에 도달하고 691건의 요청이 유실되었다. Caffeine이 적중해도 요청은 EC2 네트워크, Tomcat, Spring 필터와 컨트롤러를 통과하므로 단일 인스턴스의 요청 처리 비용이 남았다.

최종 목표인 1,000만 동시 사용자를 서버 증설 없이 수용하려면 공개 조회 요청 대부분이 EC2에 도착하지 않도록 해야 한다. 공연 목록과 상세 정보는 사용자별로 달라지지 않는 공개 읽기 데이터이므로 CloudFront 공유 캐시에 적합하다고 판단했다.

## 2. 변경된 API 책임

- `GET /event`: 공연 목록만 반환하며 CloudFront용 캐시 정책을 포함한다.
- `GET /event/{id}`: 공연 상세 정보만 반환하고 조회수를 증가시키지 않는다.
- `POST /event/{id}/views`: 조회수 기록을 별도로 수락하고 `202 Accepted`를 반환한다.

조회수 API는 DB나 Redis에 즉시 접근하지 않고 로컬 `LongAdder` 버퍼에 증가분을 합산한다. 기존 스케줄러가 500ms마다 Redis로 옮기고, Redis에 모인 값은 10초 주기로 DB에 반영한다.

```text
공연 정보 조회
사용자 → CloudFront → 캐시 적중 시 즉시 응답
                    └→ 캐시 미스만 EC2 → Caffeine → Redis → DB

조회수 기록
클라이언트 → POST /event/{id}/views → 202 Accepted
                                      └→ LongAdder → Redis → DB

예매 요청
사용자 → 기존 대기열 검증 → 입장 허용 사용자만 예매 처리
```

## 3. 응답 캐시 정책

```http
Cache-Control: public, max-age=1, s-maxage=30, stale-while-revalidate=30, stale-if-error=300
Vary: Accept-Encoding
```

- 브라우저 캐시는 1초만 유지해 사용자 단말에 오래된 응답이 장시간 남지 않게 한다.
- CloudFront 공유 캐시는 30초 동안 응답을 재사용한다.
- 만료 후 30초 동안 기존 응답을 제공하며 백그라운드에서 원본 응답을 갱신할 수 있다.
- 원본 서버에 장애가 발생하면 최대 300초 동안 기존 응답을 사용한다.
- 모든 값은 환경 변수로 조정할 수 있다.

## 4. CloudFront 인프라 설정

- 기존 무료 CloudFront 배포 `d215zjx2q2e24a.cloudfront.net`(배포 ID `ES31PHJFEY79`)에 Nolzo 전용 EC2 원본 `nolzo-backend-api`를 추가했다.
- Nolzo 원본은 `ec2-3-37-30-239.ap-northeast-2.compute.amazonaws.com:8080`을 HTTP로 호출하며, 기존 StudyFactory 원본과 S3 기본 동작은 변경하지 않았다.
- EC2 보안 그룹의 8080 포트에 AWS 관리형 CloudFront 원본 전용 prefix list `pl-22a6434b`만 추가했다.
- `/event`와 `/event/*`의 `GET`, `HEAD`를 캐시하고 쿼리 문자열을 캐시 키와 원본 요청에 포함한다.
- `POST /event/{id}/views`를 비롯한 쓰기 요청은 캐시하지 않고 원본으로 전달한다.
- JSON 전송량을 줄이기 위해 압축을 활성화했다.

`GET /event`와 `GET /event/1`을 CloudFront 도메인으로 호출해 모두 HTTP 200으로 Nolzo 원본에 라우팅되는 것을 확인했다. 현재 배포된 기존 코드는 `Cache-Control: no-cache, no-store`를 반환하므로 `X-Cache: Miss from cloudfront`가 정상이다. 변경 코드 배포 후 캐시 적중을 다시 확인해야 한다.

## 5. 기존 대기열과의 관계

기존 대기열은 예매 서비스에서 `validateQueue`를 호출해 입장이 허용된 사용자만 예매 로직으로 진입시킨다. 공연 목록과 상세 조회는 예매 이전의 공개 데이터이므로 CloudFront에서 처리하고, 실제 예매 요청은 기존 대기열을 그대로 거친다. CloudFront는 읽기 트래픽을 줄이고 대기열은 쓰기·좌석 경합 트래픽을 제한하는 서로 다른 역할을 담당한다.

## 6. 한계와 추가 검증 계획

- 애플리케이션 변경이 배포되기 전에는 엣지 캐시가 활성화되지 않으므로 배포 후 `X-Cache` 적중 여부를 재검증해야 한다.
- CloudFront는 조회수 `POST`를 캐시하지 않는다. 1,000만 사용자가 모두 조회수 API를 호출하는 단계에서는 API Gateway·SQS 같은 외부 비동기 수집 계층이나 클라이언트 샘플링이 필요하다.
- `s-maxage=30`과 `stale-while-revalidate=30`으로 인해 공연 수정 직후 최대 약 60초 동안 이전 응답이 제공될 수 있다. 즉시 반영이 필요하면 CloudFront 무효화가 필요하다.
- 8080 포트에 CloudFront prefix list를 허용했지만 기존 관리자 IP 규칙은 유지했다. 원본을 CloudFront로만 완전히 제한하려면 관리 경로 분리나 원본 검증 헤더가 필요하다.
- 기존 9,000 TPS는 CloudFront 적용 전 원본 서버 측정값이다. 배포 후 CloudFront 도메인을 대상으로 캐시 적중률, 원본 요청 감소량, 응답 시간을 다시 측정해야 한다.

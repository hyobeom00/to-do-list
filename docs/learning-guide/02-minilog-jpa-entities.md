# 2편. 다중 엔티티, JPA 연관관계, 전역 예외 처리 (`minilog-jpa`)

> `todo-mysql`은 테이블이 `todo` 하나뿐이었습니다. `minilog-jpa`부터는 **사용자(`User`), 게시글(`Article`), 팔로우(`Follow`)** 3개 테이블이 서로 연결되는 실전형 SNS 구조를 다룹니다.

---

## 1. 엔티티 관계도 (ERD 이해하기)

```text
User (users) 1 ──────────< N Article (articles)
   │  │                       (author_id FK → users.id)
   │  │
   │  └──────< N Follow (follows) >────── 1 User
   │             (follower_id FK → users.id)
   └─────────<   (followee_id FK → users.id)
                 ※ (follower_id, followee_id) UNIQUE 제약
```

- **한 명의 User는 여러 개의 Article을 쓸 수 있다** → `User` 입장에서는 `@OneToMany`, `Article` 입장에서는 `@ManyToOne`.
- **Follow(팔로우)**는 "누가(follower) 누구를(followee) 팔로우한다"는 관계 테이블입니다.
  - 같은 사람을 두 번 팔로우하지 못하도록 DB 레벨에 `UniqueConstraint(columnNames = {"follower_id", "followee_id"})`를 걸고, 조회 성능을 위해 `idx_follower_id`, `idx_followee_id` 인덱스를 추가했습니다.

---

## 2. JPA 연관관계에서 꼭 알아야 할 2가지

### ① `mappedBy`와 연관관계의 주인
- `User`의 `articles` 필드에는 `@OneToMany(mappedBy = "author")`가 붙어 있습니다.
- DB 테이블에서 실제로 외래 키(`author_id`)를 가지고 있는 쪽은 `articles` 테이블(`Article.author`)입니다.
- 그래서 **`Article.author`가 주인**이고, `User.articles`는 "나는 `Article`의 `author` 필드에 의해 매핑된 읽기용 목록이야"라고 `mappedBy`로 표시합니다.

### ② `FetchType.LAZY`(지연 로딩) vs `FetchType.EAGER`(즉시 로딩)
- **`LAZY` (권장)**: `User`를 조회할 때 `articles`는 당장 DB에서 가져오지 않고, 실제로 `user.getArticles()`를 호출할 때 쿼리를 날립니다.
- **`EAGER` (주의)**: `Article`을 조회할 때마다 `author(User)`를 무조건 같이 조회합니다. 게시글 100개를 조회하면 작성자를 가져오기 위해 추가 쿼리가 쏟아지는 **N+1 문제**의 원인이 됩니다.
  - 교재 원형의 `Article.author`가 `EAGER`로 되어 있는데, 실무에서는 모든 `@ManyToOne`도 `LAZY`로 두고 필요할 때만 `JOIN FETCH`를 씁니다.

---

## 3. JPA Auditing (`createdAt`, `updatedAt` 자동 기록)

매번 게시글이나 유저를 저장할 때마다 `LocalDateTime.now()`를 직접 넣는 대신, JPA가 자동으로 시간을 채워주도록 설정했습니다.
1. `MinilogApplication`에 `@EnableJpaAuditing` 추가
2. 엔티티 클래스에 `@EntityListeners(AuditingEntityListener.class)` 추가
3. 필드에 `@CreatedDate`(생성 시각, `updatable = false`), `@LastModifiedDate`(수정 시각) 추가

> **참고**: `MinilogApplication`에 `@EnableJpaAuditing`을 붙이면, 컨트롤러만 띄우는 `@WebMvcTest`에서도 JPA 메타모델 빈을 찾다가 실패할 수 있어서 테스트 클래스에 `@MockBean(JpaMetamodelMappingContext.class)`를 넣어주었습니다.

---

## 4. JPQL로 피드 조회하기 (`ArticleRepository.findAllByFollowerId`)

"내가 팔로우한 사람들의 게시글을 최신순으로 보기"는 단순 메서드 이름(`findBy...`)만으로 표현하기 어렵기 때문에 `@Query`로 **JPQL**을 작성했습니다.

```java
@Query(
    "SELECT a FROM Article a " +
    "JOIN a.author u " +
    "JOIN Follow f ON u.id = f.followee.id " +
    "WHERE f.follower.id = :authorId " +
    "ORDER BY a.createdAt DESC"
)
List<Article> findAllByFollowerId(@Param("authorId") Long authorId);
```
- **SQL과 JPQL의 차이**: SQL은 **테이블명(`articles`)**을 대상으로 쓰지만, JPQL은 **자바 엔티티 클래스명(`Article`)과 필드명(`a.author`, `a.createdAt`)**을 대상으로 씁니다.

---

## 5. 전역 예외 처리 (`GlobalExceptionHandler`)

예전 `todo-mysql`에서는 컨트롤러마다 `if (todo == null) return ResponseEntity.notFound().build();`를 반복했습니다.
`minilog-jpa`부터는 **서비스에서 의미 있는 예외를 던지고, `@ControllerAdvice` 한 곳에서 HTTP 상태코드로 변환**합니다.

```text
Service: throw new UserNotFoundException("사용자를 찾을 수 없습니다.")
    │
    ▼
GlobalExceptionHandler (@ControllerAdvice)
    ├─ UserNotFoundException / ArticleNotFoundException → 404 Not Found
    ├─ IllegalArgumentException                         → 400 Bad Request
    ├─ (리팩터링 추가) MethodArgumentNotValidException    → 400 Bad Request
    └─ 그 외 모든 Exception                              → 500 Internal Server Error
```

---

## 6. 스스로 점검해 보기
1. `Article`과 `User` 중 외래 키(`author_id`)를 가진 쪽은 어디이고, `mappedBy`는 어느 쪽에 붙나요?
2. `@ControllerAdvice`를 쓰면 컨트롤러 코드가 왜 깔끔해지나요?
3. JPQL에서 `articles`가 아니라 `Article`이라고 쓰는 이유는 무엇인가요?

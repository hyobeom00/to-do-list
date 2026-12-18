# 1편. 스프링 부트 기본 구조와 JPA (`todo-in-memory` → `todo-mysql`)

> 이 문서는 스프링 부트를 처음 익히는 관점에서, **메모리 저장소(`todo-in-memory`)에서 실제 MySQL DB(`todo-mysql`)로 발전하는 과정**을 쉽게 풀어서 정리한 학습 노트입니다.

---

## 1. 스프링 부트 웹 앱은 어떻게 요청을 처리할까? (3계층 구조)

클라이언트(브라우저, Postman, Swagger)가 `GET /api/todos/v1` 요청을 보내면 스프링 부트 내부에서는 보통 **3단계(계층)**를 거쳐 응답합니다.

```text
[클라이언트]
     │  HTTP 요청 (JSON)
     ▼
1. Controller (접수 창구)   : URL을 받고, 요청 데이터를 꺼내 Service에 전달, HTTP 상태코드(200, 201, 404 등) 결정
     │
     ▼
2. Service (업무 담당자)    : 실제 비즈니스 규칙 처리, 트랜잭션(@Transactional) 관리
     │
     ▼
3. Repository (창고 관리자) : 데이터를 저장하고 꺼내오는 역할 (HashMap 또는 MySQL DB)
```

### 왜 굳이 3개로 나눌까?
- `todo-in-memory`에서는 창고가 `HashMap`(메모리)이었지만, `todo-mysql`에서는 창고가 **MySQL DB**로 바뀌었습니다.
- 계층을 나눠두었기 때문에 **창고(Repository)만 바꿔도 Controller와 Service의 큰 틀은 거의 그대로 유지**할 수 있습니다.

---

## 2. 스프링의 핵심 개념 2가지: 빈(Bean)과 의존성 주입(DI)

`TodoController`는 `TodoService`가 필요하고, `TodoService`는 `TodoRepository`가 필요합니다.
일반 자바라면 직접 `new TodoService(new TodoInMemoryRepository())`를 만들어야 하지만, 스프링에서는 **스프링 컨테이너가 객체를 대신 만들어 관리**합니다.

- **빈(Bean)**: 스프링이 대신 만들어 관리하는 객체. 클래스 위에 `@RestController`, `@Service`, `@Repository`, `@Configuration` 등을 붙이면 스프링이 자동으로 빈으로 등록합니다.
- **의존성 주입(DI, Dependency Injection)**: 내가 `new` 하지 않고, 스프링이 만들어 둔 빈을 **생성자** 등을 통해 받아 쓰는 것.
  ```java
  @Service
  public class TodoService {
      private final TodoRepository todoRepository;

      // 생성자 주입 (권장 방식): 불변성(final) 보장, 테스트하기 쉬움
      public TodoService(TodoRepository todoRepository) {
          this.todoRepository = todoRepository;
      }
  }
  ```
- **참고**: `todo-in-memory`와 `todo-mysql`의 `TodoController`에는 `@Autowired private TodoService todoService;`처럼 **필드 주입**이 남아 있는데, 실무에서는 `final`을 붙일 수 있고 테스트가 쉬운 **생성자 주입**을 권장합니다.

---

## 3. `todo-in-memory` → `todo-mysql`로 가면서 달라진 5가지

### ① 저장소: `HashMap` → Spring Data JPA (`TodoRepository`)
- `todo-in-memory`의 `TodoInMemoryRepository`는 서버를 끄면 데이터가 전부 날아갑니다.
- `todo-mysql`에서는 `public interface TodoRepository extends JpaRepository<Todo, Long> {}` **인터페이스 한 줄**만 선언했습니다.
- 구현 코드를 하나도 안 썼는데도 스프링 데이터 JPA가 실행 시점에 `findAll()`, `findById()`, `save()`, `deleteById()` SQL을 자동으로 만들어 줍니다.

### ② `@Entity` (DB 테이블과 1:1 매핑되는 자바 클래스)
- `todo-mysql`의 `Todo` 클래스에 `@Entity`를 붙이면 MySQL의 `todo` 테이블과 연결됩니다.
- `@Id` + `@GeneratedValue(strategy = GenerationType.IDENTITY)`: MySQL의 `AUTO_INCREMENT` 기본키(PK)를 뜻합니다.

### ③ Entity vs DTO 분리 (`TodoRequestDto`, `TodoResponseDto`, `EntityDtoMapper`)
- `todo-in-memory`에서는 `Todo` 객체를 요청/응답에 그대로 썼지만, `todo-mysql`에서는 **DB용 객체(`Todo` Entity)**와 **API 요청/응답용 객체(`DTO`)**를 분리했습니다.
- **왜 분리할까?**
  1. 클라이언트가 `id`나 `createdAt` 같은 DB 자동 생성 값을 임의로 조작해서 보내는 것을 막기 위해
  2. DB 테이블 구조가 바뀌어도 외부 API 스펙(JSON 모양)이 깨지지 않도록 보호하기 위해
  3. (나중에) 비밀번호 같은 민감한 필드가 응답 JSON에 실수로 노출되는 것을 막기 위해

### ④ `@Transactional` (작업의 원자성 보장)
- `TodoService` 메서드에 `@Transactional`이 붙어 있습니다.
- 메서드 안에서 DB 작업을 하다가 중간에 예외가 터지면 **앞선 DB 변경까지 전부 원래대로 되돌림(Rollback)**니다.
- 조회 메서드에는 `@Transactional(readOnly = true)`를 붙여 "읽기 전용"임을 알려주면 Hibernate가 변경 감지를 생략해 성능이 좋아집니다.

### ⑤ 보안(`SecurityConfig`)과 `.env` 시크릿 분리
- `todo-mysql`에는 **HTTP Basic 인증**을 선행 적용했습니다.
  - `application.properties`에 비밀번호를 직접 쓰지 않고 `${DB_PASSWORD}`, `${TODO_AUTH_PASSWORD}`로 비워두고, 실제 값은 Git에서 제외된 `.env`에서 읽습니다.
  - `SecurityConfig`에서 비밀번호는 반드시 `BCryptPasswordEncoder`로 해싱해서 보관합니다.

---

## 4. 테스트는 왜 3가지 방식으로 나뉘어 있을까?

| 테스트 종류 | 파일 예시 | 특징 |
|---|---|---|
| **슬라이스 테스트 (`@WebMvcTest`)** | `TodoControllerTests` | Controller만 가볍게 띄우고 Service는 가짜(`@MockBean`)로 대체. URL 매핑, 상태코드(200/401/404), JSON 형식을 빠르게 검증 |
| **순수 단위 테스트** | `todo-in-memory`의 `TodoServiceTests` | 스프링을 아예 안 띄우고 자바 객체만으로 로직 검증 (가장 빠름) |
| **통합 테스트 (`@SpringBootTest` + Testcontainers)** | `todo-mysql`의 `TodoServiceTests`, `TodoApplicationTests` | Docker로 **진짜 MySQL 8.0.32 컨테이너**를 띄워 실제 SQL과 트랜잭션까지 끝까지 검증 |

---

## 5. 스스로 점검해 보기
1. Controller / Service / Repository가 각각 맡는 역할을 한 문장씩 설명할 수 있나요?
2. `Todo` 엔티티를 그대로 반환하지 않고 `TodoResponseDto`로 변환해 반환하는 이유는 무엇인가요?
3. `@WebMvcTest`와 `@SpringBootTest`의 차이는 무엇인가요?

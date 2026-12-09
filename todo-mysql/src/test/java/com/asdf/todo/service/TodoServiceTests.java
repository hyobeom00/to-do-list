package com.asdf.todo.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.asdf.todo.dto.TodoRequestDto;
import com.asdf.todo.dto.TodoResponseDto;
import com.asdf.todo.repository.TodoRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

// Testcontainers 확장이 아래 @Container 필드를 찾아 컨테이너를 테스트 클래스의 생명주기에 맞춰 관리한다.
@Testcontainers
// JUnit 5와 Spring Test를 연결해 테스트에서 Spring 컨텍스트를 사용할 수 있게 한다.
@ExtendWith(SpringExtension.class)
// 애플리케이션 설정을 포함한 Spring 컨텍스트를 띄워 통합 테스트를 실행한다.
// [교재 코드] @SpringBootTest
// [수정] 로컬 .env 파일이 없는 환경에서도 Spring Security(SecurityConfig)가 정상 기동되도록
// 테스트용 인증 계정 프로퍼티(todo.auth.users[0])를 직접 주입한다.
@SpringBootTest(
        properties = {
            "todo.auth.users[0].username=testuser",
            "todo.auth.users[0].password=testpassword"
        })
public class TodoServiceTests {

    // 이 컨테이너는 테스트 클래스에서 공유되며, 지정한 MySQL 이미지로 실제 데이터베이스를 실행한다.
    @Container
    public static MySQLContainer<?> mySQLContainer =
            // 컨테이너에 사용할 MySQL 이미지와 버전을 지정한다.
            new MySQLContainer<>("mysql:8.0.32")
                    // 컨테이너 시작 시 생성할 데이터베이스 이름을 지정한다.
                    .withDatabaseName("testdb")
                    // 데이터베이스 연결에 사용할 사용자명을 지정한다.
                    .withUsername("test")
                    // 데이터베이스 연결에 사용할 비밀번호를 지정한다.
                    .withPassword("test");

    // 컨테이너가 시작된 뒤 Spring 데이터소스 설정에 컨테이너 접속 정보를 전달한다.
    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        // 컨테이너가 할당한 JDBC 접속 주소를 Spring의 데이터소스 URL로 등록한다.
        registry.add("spring.datasource.url", mySQLContainer::getJdbcUrl);
        // 컨테이너 설정에서 실제 사용자명을 가져와 Spring 데이터소스 설정에 등록한다.
        registry.add("spring.datasource.username", mySQLContainer::getUsername);
        // 컨테이너 설정에서 실제 비밀번호를 가져와 Spring 데이터소스 설정에 등록한다.
        registry.add("spring.datasource.password", mySQLContainer::getPassword);
    }

    // Spring 컨텍스트에서 TodoService 빈을 주입받는다.
    @Autowired private TodoService todoService;
    // Spring 컨텍스트에서 데이터베이스 접근을 담당하는 TodoRepository 빈을 주입받는다.
    @Autowired private TodoRepository todoRepository;

    // 각 테스트에서 준비한 첫 번째 할 일의 데이터베이스 ID를 보관한다.
    private Long todo1Id;
    // 각 테스트에서 준비한 두 번째 할 일의 데이터베이스 ID를 보관한다.
    private Long todo2Id;

    // 각 @Test 메서드 직전에 실행되어 테스트마다 같은 초기 데이터를 준비한다.
    @BeforeEach
    void setUp() {
        // 앞선 테스트의 데이터가 남아 있지 않도록 테이블의 할 일 데이터를 모두 삭제한다.
        todoRepository.deleteAll();
        // [교재 코드] todoService = new TodoService(todoRepository);
        // [수정] new로 직접 생성하면 @Autowired로 주입된 Spring 빈을 덮어써 @Transactional 프록시가
        // 적용되지 않으므로, Spring 컨텍스트가 주입한 todoService 빈을 그대로 사용한다.

        // 첫 번째 테스트용 할 일을 저장하고, 이후 테스트에서 조회할 ID를 기억한다.
        todo1Id = todoService.save(new TodoRequestDto("Test Todo 1", "Description1")).getId();
        // 두 번째 테스트용 할 일을 저장하고, 이후 테스트에서 조회할 ID를 기억한다.
        todo2Id = todoService.save(new TodoRequestDto("Test Todo 2", "Description2")).getId();
    }

    // 서비스가 저장된 할 일 전체를 반환하는지 확인한다.
    @Test
    void testFindAll() {
        // 현재 테스트의 초기 데이터 두 건을 서비스에서 조회한다.
        List<TodoResponseDto> todos = todoService.findAll();
        // 조회 결과에 할 일이 두 건 있는지 검증한다.
        assertThat(todos).hasSize(2);
    }

    // 새 할 일을 저장하면 전체 조회 건수가 하나 늘어나는지 확인한다.
    @Test
    void testSaveTodo() {
        // 저장 요청에 사용할 제목과 설명을 만든다.
        TodoRequestDto todoRequestDto = new TodoRequestDto("New Todo", "New Description");
        // 서비스에 새 할 일 저장을 요청한다.
        todoService.save(todoRequestDto);
        // 초기 두 건에 새 항목이 추가되어 총 세 건인지 검증한다.
        assertThat(todoService.findAll()).hasSize(3);
    }

    // 존재하는 ID로 할 일을 조회할 수 있는지 확인한다.
    @Test
    void testFindById() {
        // 초기화 단계에서 저장한 첫 번째 할 일을 ID로 조회한다.
        TodoResponseDto todo = todoService.findById(todo1Id);
        // 조회 결과가 null이 아닌지 확인한다.
        assertThat(todo).isNotNull();
        // 조회된 할 일의 제목이 예상한 값인지 확인한다.
        assertThat(todo.getTitle()).isEqualTo("Test Todo 1");
    }

    // 존재하지 않는 ID를 조회했을 때 결과가 없음을 확인한다.
    @Test
    void testFindByIdNotFound() {
        // 테스트 데이터에 사용하지 않은 음수 ID로 조회한다.
        TodoResponseDto todo = todoService.findById(-1L);
        // 서비스가 조회 결과 없음으로 null을 반환하는지 확인한다.
        assertThat(todo).isNull();
    }

    // 기존 할 일의 필드들이 요청 값으로 수정되는지 확인한다.
    @Test
    void testUpdateTodo() {
        // 제목, 설명, 완료 여부를 바꾸도록 수정 요청을 만든다.
        TodoRequestDto updatedTodo =
                new TodoRequestDto("Updated Todo", "Updated Description", true);
        // 첫 번째 테스트용 할 일을 수정한다.
        todoService.update(todo1Id, updatedTodo);
        // 수정한 할 일을 다시 조회해 변경 결과를 검증할 준비를 한다.
        TodoResponseDto todo = todoService.findById(todo1Id);

        // 제목이 수정 요청의 값으로 바뀌었는지 확인한다.
        assertThat(todo.getTitle()).isEqualTo("Updated Todo");
        // 설명이 수정 요청의 값으로 바뀌었는지 확인한다.
        assertThat(todo.getDescription()).isEqualTo("Updated Description");
        // 완료 상태가 true로 바뀌었는지 확인한다.
        assertThat(todo.isCompleted()).isTrue();
    }

    // 할 일을 삭제한 뒤 목록과 ID 조회 결과에서 사라지는지 확인한다.
    @Test
    void testDeleteTodo() {
        // 첫 번째 테스트용 할 일을 삭제한다.
        todoService.delete(todo1Id);

        // 두 개였던 초기 데이터 중 하나가 삭제되어 한 건만 남았는지 확인한다.
        assertThat(todoService.findAll()).hasSize(1);
        // 삭제한 ID로 더 이상 할 일을 찾을 수 없는지 확인한다.
        assertThat(todoService.findById(todo1Id)).isNull();
    }
}

/*
 * 전체 테스트 흐름:
 * 1. JUnit이 테스트를 시작하면 Testcontainers가 mysql:8.0.32 컨테이너를 실행한다.
 * 2. @DynamicPropertySource가 컨테이너의 JDBC URL, 사용자명, 비밀번호를 Spring에 전달한다.
 * 3. @SpringBootTest가 Spring 컨텍스트를 만들고, 서비스와 저장소를 데이터베이스에 연결한다.
 * 4. 각 테스트 메서드 전에 setUp()이 기존 데이터를 비우고 테스트용 할 일 두 건을 저장한다.
 * 5. 각 @Test 메서드가 서비스 기능을 호출하고 AssertJ로 기대한 결과인지 확인한다.
 * 6. 테스트 클래스가 끝나면 Testcontainers가 관리하는 MySQL 컨테이너를 정리한다.
 */

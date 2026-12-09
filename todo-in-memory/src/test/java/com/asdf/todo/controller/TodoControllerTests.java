package com.asdf.todo.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.asdf.todo.model.Todo;
import com.asdf.todo.service.TodoService;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;

@ExtendWith(
        SpringExtension.class) // Spring TestContext Framework와 JUnit 5를 통합하여 스프링 컨텍스트를 사용할 수 있게 한다.
@WebMvcTest(
        TodoController
                .class) // 컨트롤 레이어, TodoController만 로드한다. //스프링 애플리케이션 컨텍스트의 일부분인 컨트롤러와 관련된 빈만 로드하여
// HTTP 요청과 응답을 시뮬레이션하고 서비스, 리포지토리, 컴포넌트 등은 로드하지 않게 한다. 특징: 테스트가 더 빠르게 수행되며
// 다른 레이어와의 의존성을 배제하여 응집된 테스트를 작성한다.
public class TodoControllerTests {

    @Autowired
    private MockMvc
            mockMvc; // 스프링 MVC 애플리케이션의 요청과 응답을 테스트하기 위한 유틸리티 클래스로 perform()메소드는 HTTP 요청을 실행하며,

    @MockBean
    private TodoService
            todoService; // 모의 객체를 스프링 컨텍스트에 주입한다. TodoController 테스트에서는 TodoService를 모킹할 때 사용한다.

    @Test
    public void testGetTodoById() throws Exception {
        Todo todo = new Todo();
        todo.setId(1L);
        todo.setTitle("Test Todo");

        given(todoService.findById(1L)).willReturn(todo);

        // 단건 조회는 ID가 포함된 경로를 호출해야 findById 목업과 일치한다.
        mockMvc.perform(get("/api/todos/v1/1").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.title").value("Test Todo"));
    }

    // 책에서는 collections.singletonList(new Todo(1L, "Test Todo", "Description", false))로 되어있지만 CRUD의
    // 다른 내용들은 모두 객체로 생성했기에 학습의 통일성을 맞추고자 객체를 생성해 값을 넣어 초기화 했다.
    @Test
    public void testGetAllTodos() throws Exception {
        // 먼저 빈 목록을 반환하게 하여 데이터가 없을 때 204 No Content 응답을 확인한다.
        given(todoService.findAll()).willReturn(Collections.emptyList());

        mockMvc.perform(get("/api/todos/v1").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNoContent());

        Todo todo = new Todo();
        todo.setId(1L);
        todo.setTitle("Test Todo");
        // description도 Todo의 별도 필드이므로 테스트 데이터에 넣고 응답 JSON에 포함되는지 확인한다.
        todo.setDescription("Description");
        // completed=false는 이 Todo가 미완료라는 뜻이며, 빈 목록은 Collections.emptyList()로 표현하므로 204 검증과는 별개다.
        todo.setCompleted(false);

        // 이어서 Todo가 있는 목록을 반환하게 바꾸어 데이터가 있을 때의 응답을 확인한다.
        given(todoService.findAll()).willReturn(Collections.singletonList(todo));

        mockMvc.perform(get("/api/todos/v1").accept(MediaType.APPLICATION_JSON))
                // andExpect() 메소드는 상태 코드와 JSON 응답의 특정 필드 확인을 통해 HTTP 응답을 검증한다.
                // 목록이 있으면 200과 응답 배열의 첫 Todo 정보를 확인한다.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[0].title").value("Test Todo"))
                // 응답 배열의 첫 번째 Todo에 description 필드가 있고, 값이 기대한 내용인지 확인한다.
                .andExpect(jsonPath("$[0].description").value("Description"))
                // 테스트 객체에 설정한 미완료 값(false)이 실제 응답 JSON에도 포함되는지 확인한다.
                .andExpect(jsonPath("$[0].completed").value(false));
    }

    @Test
    public void testGetTodoByIdNotFound() throws Exception {
        given(todoService.findById(2L)).willReturn(null);

        // 잘못된 ID를 요청하거나, 이미 삭제된 Todo 또는 오래된 링크의 ID를 조회했을 때
        // 해당 Todo가 없으므로 404 Not Found를 반환하는지 검증한다.
        mockMvc.perform(get("/api/todos/v1/2").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    public void testCreateTodo() throws Exception {
        Todo todo = new Todo();
        todo.setId(1L);
        todo.setTitle("New Todo");

        given(todoService.save(any(Todo.class))).willReturn(todo);

        // MockMvc 요청 경로는 절대 경로 형식으로 시작하는 슬래시가 필요하다.
        mockMvc.perform(
                        post("/api/todos/v1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":  \"New Todo\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.title").value("New Todo"));
    }

    @Test
    public void testUpdateTodo() throws Exception {
        Todo existingTodo = new Todo();
        existingTodo.setId(1L);
        existingTodo.setTitle("Existing Todo");

        Todo updatedTodo = new Todo();
        updatedTodo.setId(1L);
        // 응답에 사용할 수정 객체에 제목을 설정해야 JSON 제목 검증이 통과한다.
        updatedTodo.setTitle("Updated Todo");
        // 현재 테스트 범위는 제목 수정이다. description 수정은 해당 비즈니스 요구사항이 확장될 때 요청과 응답 검증을 추가한다.

        given(todoService.findById(1L)).willReturn(existingTodo);
        given(todoService.update(anyLong(), any(Todo.class))).willReturn(updatedTodo);

        mockMvc.perform(
                        put("/api/todos/v1/1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\": \"Updated Todo\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.title").value("Updated Todo"));
    }

    @Test
    public void testUpdateTodoNotFound() throws Exception {
        given(todoService.findById(2L)).willReturn(null);

        // 수정 대상이 없으면 404를 반환하고, 실제 수정 서비스는 호출하지 않는지 확인한다.
        mockMvc.perform(
                        put("/api/todos/v1/2")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\": \"Updated Todo\"}"))
                .andExpect(status().isNotFound());

        verify(todoService, never()).update(anyLong(), any(Todo.class));
    }

    @Test
    public void testDeleteTodo() throws Exception {
        Todo todo = new Todo();
        todo.setId(1L);
        todo.setTitle("Test Todo");

        given(todoService.findById(1L)).willReturn(todo);

        mockMvc.perform(delete("/api/todos/v1/1").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNoContent());

        // 204 응답뿐 아니라 해당 ID의 삭제 처리가 서비스에 실제 요청되었는지 확인한다.
        verify(todoService).delete(1L);
    }

    @Test
    public void testDeleteTodoNotFound() throws Exception {
        given(todoService.findById(2L)).willReturn(null);

        // 삭제 대상이 없으면 404를 반환하고 삭제 서비스는 호출하지 않는지 확인한다.
        mockMvc.perform(delete("/api/todos/v1/2").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());

        verify(todoService, never()).delete(2L);
    }
}

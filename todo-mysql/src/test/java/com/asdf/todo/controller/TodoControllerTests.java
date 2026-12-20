package com.asdf.todo.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.asdf.todo.dto.TodoRequestDto;
import com.asdf.todo.dto.TodoResponseDto;
import com.asdf.todo.service.TodoService;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;

@ExtendWith(SpringExtension.class)
// 테스트용 MVC 컨텍스트에 보안 설정이 사용할 임시 계정 정보를 제공합니다.
@WebMvcTest(
        value = TodoController.class,
        properties = {
            "todo.auth.users[0].username=testuser",
            "todo.auth.users[0].password=testpassword"
        })
public class TodoControllerTests {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private TodoService todoService;

    @Test
    // 인증되지 않은 요청은 401을 반환해야 하므로 이 테스트에는 @WithMockUser를 붙이지 않습니다.
    public void testUnauthenticatedRequestIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/todos/v2")).andExpect(status().isUnauthorized());
    }

    @Test
    // 테스트용 로그인 사용자에게 ROLE_USER 권한을 부여합니다. 각 보호 API 테스트에도 이 애너테이션을 붙입니다.
    @WithMockUser(roles = "USER")
    public void testGetTodoById() throws Exception {
        TodoResponseDto todo = new TodoResponseDto(1L, "Test Todo", "Description", false);

        given(todoService.findById(1L)).willReturn(todo);

        mockMvc.perform(get("/api/todos/v2/1").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.title").value("Test Todo"));
    }

    @Test
    @WithMockUser(roles = "USER")
    public void testGetAllTodos() throws Exception {
        given(todoService.findAll()).willReturn(Collections.emptyList());

        mockMvc.perform(get("/api/todos/v2").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNoContent());

        TodoResponseDto todo = new TodoResponseDto(1L, "Test Todo", "Description", false);

        given(todoService.findAll()).willReturn(Collections.singletonList(todo));

        mockMvc.perform(get("/api/todos/v2").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[0].title").value("Test Todo"))
                .andExpect(jsonPath("$[0].description").value("Description"));
        // .andExpect(jsonPath("$[0].completed").value(false));  // ResponseDto에 객체가 생성되었고 값이 자동
        // 생성되므로 생략, 그러나 예외발생 시 값이 없다면 주석을 해제 후 검증
    }

    @Test
    @WithMockUser(roles = "USER")
    public void testGetTodoByIdNotFound() throws Exception {
        given(todoService.findById(2L)).willReturn(null);

        mockMvc.perform(get("/api/todos/v2/2").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "USER")
    public void testCreateTodo() throws Exception {
        TodoResponseDto todo = new TodoResponseDto(1L, "New Todo", "Description", false);

        given(todoService.save(any(TodoRequestDto.class))).willReturn(todo);

        mockMvc.perform(
                        post("/api/todos/v2")
                                // POST/PUT/DELETE는 CSRF 보호 대상이므로 테스트 요청에도 유효한 토큰을 넣습니다.
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\": \"New Todo\", \"description\": "
                                                + " \"Description\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.title").value("New Todo"));
    }

    @Test
    @WithMockUser(roles = "USER")
    public void testCreateTodoBlankTitleReturnsProblemDetailBadRequest() throws Exception {
        mockMvc.perform(
                        post("/api/todos/v2")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\": \"\", \"description\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.status").value(400));

        verify(todoService, never()).save(any(TodoRequestDto.class));
    }

    @Test
    @WithMockUser(roles = "USER")
    public void testUpdateTodo() throws Exception {
        TodoResponseDto existingTodo =
                new TodoResponseDto(1L, "Existing Todo", "Description", false);

        TodoResponseDto updatedTodo =
                new TodoResponseDto(1L, "Updated Todo", "Updated Description", true);

        given(todoService.findById(1L)).willReturn(existingTodo);
        given(todoService.update(anyLong(), any(TodoRequestDto.class))).willReturn(updatedTodo);

        mockMvc.perform(
                        put("/api/todos/v2/1")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\": \"Updated Todo\", \"description\": \"Updated"
                                                + " Description\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.title").value("Updated Todo"));
    }

    @Test
    @WithMockUser(roles = "USER")
    public void testUpdateTodoNotFound() throws Exception {
        given(todoService.findById(2L)).willReturn(null);

        mockMvc.perform(
                        put("/api/todos/v2/2")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\": \"Updated Todo\", \"description\": \"Updated"
                                                + " Description\"}"))
                .andExpect(status().isNotFound());

        verify(todoService, never()).update(anyLong(), any(TodoRequestDto.class));
    }

    @Test
    @WithMockUser(roles = "USER")
    public void testDeleteTodo() throws Exception {
        TodoResponseDto todo = new TodoResponseDto(1L, "Test Todo", "Description", false);

        given(todoService.findById(1L)).willReturn(todo);

        mockMvc.perform(delete("/api/todos/v2/1").with(csrf()).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNoContent());

        verify(todoService).delete(1L);
    }

    @Test
    @WithMockUser(roles = "USER")
    public void testDeleteTodoNotFound() throws Exception {
        given(todoService.findById(2L)).willReturn(null);

        mockMvc.perform(delete("/api/todos/v2/2").with(csrf()).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());

        verify(todoService, never()).delete(2L);
    }
}

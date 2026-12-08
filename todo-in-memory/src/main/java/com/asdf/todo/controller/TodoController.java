package com.asdf.todo.controller;

import com.asdf.todo.model.Todo;
import com.asdf.todo.service.TodoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController // @Controller + @ResponseBody 애노테이션을 결합한 형태 : 메서드의 반환값을 JSON이나 XML 형태로 클라이언트에게
// 반환한다.
@RequestMapping(
        "/api/todos/v1") // REST 컨트롤러 클래스 수준의 공통된 URL 경로를 지정한다. 모든 엔드 포인트를 지정 ex) /api/totos/v1로 시작
public class TodoController {
    @Autowired private TodoService todoService;

    @GetMapping // 읽기
    @Operation(
            summary = "전체 작업 조회",
            description =
                    "전체 작업 조회") // API 문서화를 위해 사용된다. 각 메서드에 대해 요약(summary)과 설명(description)을 작성하여
    // Swagger UI에서 문서화된 내용을 볼 수 있다.
    @ApiResponses({ // API 응답 코드를 문서화하는 데 사용된다. 각 응답 코드에 대한 설명을 작성하여 Swagger UI에서 확인할 수 있다.
        @ApiResponse(responseCode = "200", description = "성공"),
        @ApiResponse(responseCode = "204", description = "내용 없음")
    })
    public ResponseEntity<List<Todo>> getAllTodos() {
        List<Todo> todos = todoService.findAll();
        if (todos == null || todos.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(todos);
    }

    @GetMapping("/{id}")
    @Operation(summary = "작업 조회", description = "ID로 작업 조회")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "성공"),
        @ApiResponse(responseCode = "404", description = "작업 없음")
    })
    public ResponseEntity<Todo> getTodoById(
            @PathVariable
                    Long id) { // URL 경로의 변수를 매핑하는데 사용 ex) /api/todos/v1/{id}에서 {id}부분을 메서드 매개변수로
        // 받아온다.
        Todo todo = todoService.findById(id);
        if (todo == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(todo);
    }

    @PostMapping // 생성
    @Operation(summary = "작업 생성", description = "새로운 작업 생성")
    @ApiResponses({@ApiResponse(responseCode = "201", description = "생성됨")})
    public ResponseEntity<Todo> createTodo(
            @RequestBody Todo todo) { // HTTP 요청 본문을 메서드 매개변수에 매핑하는 데 사용된다. 주로 POST나 PUT 요청에서 클라이언트가
        // 보낸 JSON 데이터를 자바 객체로 변환할 때 사용한다.
        return ResponseEntity.status(201).body(todoService.save(todo));
    }

    @PutMapping("/{id}") // 수정
    @Operation(summary = "작업 수정", description = "ID로 작업 수정")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "성공"),
        @ApiResponse(responseCode = "404", description = "작업 없음")
    })
    public ResponseEntity<Todo> updateTodo(@PathVariable Long id, @RequestBody Todo todo) {
        Todo existingTodo = todoService.findById(id);
        if (existingTodo == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(todoService.update(id, todo));
    }

    @DeleteMapping("/{id}") // 삭제
    @Operation(summary = "작업 삭제", description = "ID로 작업 삭제")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "내용 없음"),
        @ApiResponse(responseCode = "404", description = "작업 없음")
    })
    public ResponseEntity<Void> deleteTodo(@PathVariable Long id) {
        Todo todo = todoService.findById(id);
        if (todo == null) {
            return ResponseEntity.notFound().build();
        }
        todoService.delete(id);
        return ResponseEntity.noContent().build();
    }
}

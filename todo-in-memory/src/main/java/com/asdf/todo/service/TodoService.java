package com.asdf.todo.service;

import com.asdf.todo.model.Todo;
import com.asdf.todo.repository.TodoInMemoryRepository;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service // @Service,@Repository,@Component 등의 애너테이션이 붙은 클래스를 빈으로 등록한다.
public class TodoService {
    private final TodoInMemoryRepository todoRepository;

    // @Autowired는 1. 생성자 주입, 2 필드 주입, 3. 세터 주입이 가능하다. 단 필드 주입은 권장하지 않는다.
    @Autowired // 생성자에 TodoInMemoryRepository를 의존성을 주입한다.(DI)
    public TodoService(TodoInMemoryRepository todoRepository) {
        this.todoRepository = todoRepository;
    }

    // All Read
    public List<Todo> findAll() {
        return todoRepository.findAll();
    }

    // Target Read
    public Todo findById(Long id) {
        return todoRepository.findById(id);
    }

    // Create
    public Todo save(Todo todo) {
        return todoRepository.save(todo);
    }

    // Update
    public Todo update(Long id, Todo todo) {
        todo.setId(id);
        return todoRepository.save(todo);
    }

    // Delete
    public void delete(Long id) {
        todoRepository.deleteById(id);
    }
}

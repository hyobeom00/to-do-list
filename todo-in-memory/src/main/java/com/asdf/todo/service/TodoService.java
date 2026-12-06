package com.asdf.todo.service;

import com.asdf.todo.model.Todo;
import com.asdf.todo.repository.TodoInMemoryRepository;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class TodoService {
    private final TodoInMemoryRepository todoRepository;

    @Autowired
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

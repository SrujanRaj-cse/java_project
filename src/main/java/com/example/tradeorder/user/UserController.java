package com.example.tradeorder.user;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/users")
public class UserController {
    private final UserService service; public UserController(UserService service) { this.service=service; }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public UserResponse create(@Valid @RequestBody CreateUserRequest request) { return UserMapper.toResponse(service.create(request)); }
    @GetMapping("/{id}") public UserResponse get(@PathVariable long id) { return UserMapper.toResponse(service.get(id)); }
}

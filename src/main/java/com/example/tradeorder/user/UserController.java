package com.example.tradeorder.user;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/users")
public class UserController {
    private final UserService service; private final com.example.tradeorder.security.OwnershipGuard access; public UserController(UserService service, com.example.tradeorder.security.OwnershipGuard access) { this.service=service; this.access=access; }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public UserResponse create(@Valid @RequestBody CreateUserRequest request) { return UserMapper.toResponse(service.create(request)); }
    @GetMapping("/{id}") public UserResponse get(@PathVariable long id) { access.requireUser(id); return UserMapper.toResponse(service.get(id)); }
}

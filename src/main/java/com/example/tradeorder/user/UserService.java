package com.example.tradeorder.user;

import com.example.tradeorder.common.ResourceNotFoundException;
import com.example.tradeorder.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {
    private final UserRepository repository; private final AuditService auditService;
    public UserService(UserRepository repository, AuditService auditService) { this.repository = repository; this.auditService = auditService; }
    @Transactional public User create(CreateUserRequest request) { User user = repository.save(UserMapper.toEntity(request)); auditService.record("USER", user.getId(), "CREATED", null, "{\"email\":\"" + user.getEmail() + "\"}"); return user; }
    public User get(long id) { return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User " + id + " was not found")); }
}

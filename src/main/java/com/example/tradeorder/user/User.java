package com.example.tradeorder.user;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "users", uniqueConstraints = @UniqueConstraint(name = "uq_users_email", columnNames = "email"))
public class User extends AbstractEntity {

    @Column(nullable = false, length = 320)
    private String email;

    @Column(name = "full_name", nullable = false, length = 200)
    private String fullName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
    private List<Account> accounts = new ArrayList<>();

    protected User() {
    }

    public User(String email, String fullName, Instant createdAt) {
        this.email = email;
        this.fullName = fullName;
        this.createdAt = createdAt;
    }

    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public Instant getCreatedAt() { return createdAt; }
    public List<Account> getAccounts() { return accounts; }
}

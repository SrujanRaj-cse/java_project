package com.example.tradeorder.security;

import com.example.tradeorder.account.AccountRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class OwnershipGuard {
    private final AccountRepository accounts;
    public OwnershipGuard(AccountRepository accounts) { this.accounts = accounts; }
    public long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) throw new AccessDeniedException("Authentication required");
        try { return Long.parseLong(auth.getName()); } catch (NumberFormatException e) { throw new AccessDeniedException("Invalid user identity"); }
    }
    public void requireUser(long userId) { if (!isAdmin() && currentUserId() != userId) throw new AccessDeniedException("You cannot access another user's data"); }
    public void requireAccount(long accountId) {
        if (!isAdmin() && !accounts.existsByIdAndUserId(accountId, currentUserId())) throw new AccessDeniedException("You cannot access another user's account");
    }
    public boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }
}

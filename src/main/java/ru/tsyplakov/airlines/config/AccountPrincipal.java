package ru.tsyplakov.airlines.config;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

public class AccountPrincipal extends User {

    private final Long id;

    public AccountPrincipal(ru.tsyplakov.airlines.domain.User user) {
        super(
                user.getEmail(),
                user.getPasswordHash(),
                AuthorityUtils.createAuthorityList("ROLE_" + user.getRole().name()));

        this.id = user.getId();
    }

    public Long getId() {
        return id;
    }
}

package ru.tsyplakov.airlines.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.tsyplakov.airlines.domain.User;

public interface UserRepository extends JpaRepository<User, Long> {}

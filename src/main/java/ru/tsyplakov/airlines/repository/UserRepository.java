package ru.tsyplakov.airlines.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.tsyplakov.airlines.domain.User;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}

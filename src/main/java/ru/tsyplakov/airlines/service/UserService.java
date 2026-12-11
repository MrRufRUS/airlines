package ru.tsyplakov.airlines.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.tsyplakov.airlines.domain.User;
import ru.tsyplakov.airlines.dto.user.UserCreateRequest;
import ru.tsyplakov.airlines.dto.user.UserResponse;
import ru.tsyplakov.airlines.dto.user.UserUpdateRequest;
import ru.tsyplakov.airlines.mapper.UserMapper;
import ru.tsyplakov.airlines.repository.UserRepository;

@Service
public class UserService extends BaseService<User, UserResponse, UserMapper> {

    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository userRepository, PasswordEncoder passwordEncoder, UserMapper userMapper) {
        super(userRepository, userMapper);
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponse create(UserCreateRequest request) {
        String passwordHash = passwordEncoder.encode(request.password());
        User user = mapper.toEntity(request, passwordHash);
        return mapper.toResponse(repository.save(user));
    }

    @Transactional
    public UserResponse update(Long id, UserUpdateRequest request) {
        User user = findEntityById(id);
        String passwordHash =
                request.password() == null ? null : passwordEncoder.encode(request.password());
        return mapper.toResponse(mapper.updateEntity(user, request, passwordHash));
    }
}

package com.leisurebook.catalog;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // Used by CurrentUserArgumentResolver (common) to check the X-User-Id header
    @Transactional(readOnly = true)
    public boolean exists(Long userId) {
        return userRepository.existsById(userId);
    }
}

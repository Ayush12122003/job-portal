package com.portal;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface UserRepo extends JpaRepository<User, Long> { Optional<User> findByEmail(String email); }

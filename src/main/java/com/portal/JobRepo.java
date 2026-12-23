package com.portal;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface JobRepo extends JpaRepository<Job, Long> { List<Job> findByEmployerId(Long id); }

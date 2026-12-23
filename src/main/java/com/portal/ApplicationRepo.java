package com.portal;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ApplicationRepo extends JpaRepository<Application, Long> { List<Application> findByUserId(Long id); List<Application> findByJobId(Long id); boolean existsByJobIdAndUserId(Long jobId, Long userId); void deleteByJobId(Long jobId); }

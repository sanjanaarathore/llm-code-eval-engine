package com.evalengine.repository;

import com.evalengine.model.EvalTask;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvalTaskRepository extends JpaRepository<EvalTask, Long> {
}

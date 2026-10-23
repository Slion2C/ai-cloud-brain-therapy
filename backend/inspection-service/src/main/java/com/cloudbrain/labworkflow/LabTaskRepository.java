package com.cloudbrain.labworkflow;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;
public interface LabTaskRepository extends JpaRepository<LabTask,Long> {
    interface Coordinates { Long getOrderId(); Long getPreviousOrderId(); }
    @Query("select t.orderId as orderId, t.previousOrderId as previousOrderId from LabTask t where t.id=:id")
    Optional<Coordinates> coordinates(@Param("id") Long id);
    List<LabTask> findTop30ByOrderIdOrderByIdDesc(Long id);
    List<LabTask> findByStatusIn(List<String> statuses);
    @Query("select t from LabTask t where t.orderId=:id or t.previousOrderId=:id") List<LabTask> involving(@Param("id") Long id);
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from LabTask t where t.id=:id") Optional<LabTask> lock(@Param("id") Long id);
}

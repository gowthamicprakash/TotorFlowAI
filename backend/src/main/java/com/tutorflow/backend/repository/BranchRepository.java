package com.tutorflow.backend.repository;

import com.tutorflow.backend.entity.Branch;
import com.tutorflow.backend.entity.BranchStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BranchRepository extends JpaRepository<Branch, Long> {
    List<Branch> findByTeacherId(Long teacherId);
    List<Branch> findByTeacherIdOrderByNameAsc(Long teacherId);
    List<Branch> findByTeacherIdAndStatusOrderByNameAsc(Long teacherId, BranchStatus status);
    Optional<Branch> findByIdAndTeacherId(Long id, Long teacherId);
    long countByTeacherId(Long teacherId);
    long countByTeacherIdAndStatus(Long teacherId, BranchStatus status);
    boolean existsByTeacherIdAndBranchCodeIgnoreCase(Long teacherId, String branchCode);
    boolean existsByTeacherIdAndBranchCodeIgnoreCaseAndIdNot(Long teacherId, String branchCode, Long id);
    boolean existsByTeacherIdAndNameIgnoreCase(Long teacherId, String name);

    @Query("""
            select b from Branch b
            where b.teacher.id = :teacherId
              and b.status = :status
              and (lower(b.name) like lower(concat('%', :query, '%'))
                   or lower(b.branchCode) like lower(concat('%', :query, '%')))
            order by b.name asc
            """)
    List<Branch> searchByStatus(@Param("teacherId") Long teacherId,
                                @Param("status") BranchStatus status,
                                @Param("query") String query);

    @Query("""
            select b from Branch b
            where b.teacher.id = :teacherId
              and (lower(b.name) like lower(concat('%', :query, '%'))
                   or lower(b.branchCode) like lower(concat('%', :query, '%')))
            order by b.name asc
            """)
    List<Branch> searchAllStatuses(@Param("teacherId") Long teacherId,
                                   @Param("query") String query);
}

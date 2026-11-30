package com.tutorflow.backend.repository;

import com.tutorflow.backend.entity.Student;
import com.tutorflow.backend.entity.StudentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StudentRepository extends JpaRepository<Student, Long> {
    List<Student> findByBranchIdAndTeacherId(Long branchId, Long teacherId);
    List<Student> findByBatchIdAndTeacherId(Long batchId, Long teacherId);
    List<Student> findByTeacherId(Long teacherId);
    List<Student> findByTeacherIdOrderByFullNameAsc(Long teacherId);
    List<Student> findByTeacherIdAndFullNameContainingIgnoreCaseOrderByFullNameAsc(Long teacherId, String name);
    List<Student> findByTeacherIdAndFullNameIgnoreCase(Long teacherId, String name);
    Optional<Student> findByIdAndTeacherId(Long id, Long teacherId);
    long countByBranchIdAndTeacherId(Long branchId, Long teacherId);
    long countByTeacherId(Long teacherId);
    List<Student> findByBranchIdAndTeacherIdAndFullNameContainingIgnoreCase(Long branchId, Long teacherId, String name);

    List<Student> findByTeacherIdAndStatusOrderByFullNameAsc(Long teacherId, StudentStatus status);
    List<Student> findByTeacherIdAndBranchIdAndStatusOrderByFullNameAsc(Long teacherId, Long branchId, StudentStatus status);
    List<Student> findByTeacherIdAndStatusAndFullNameContainingIgnoreCaseOrderByFullNameAsc(
            Long teacherId, StudentStatus status, String name);
    List<Student> findByTeacherIdAndStatusAndBranchIdAndFullNameContainingIgnoreCaseOrderByFullNameAsc(
            Long teacherId, StudentStatus status, Long branchId, String name);
    List<Student> findByTeacherIdAndStatusAndContactNumberContainingOrderByFullNameAsc(
            Long teacherId, StudentStatus status, String contactNumber);
    List<Student> findByTeacherIdAndFullNameIgnoreCaseAndStatus(Long teacherId, String name, StudentStatus status);
    List<Student> findByTeacherIdAndFullNameIgnoreCaseAndActive(Long teacherId, String name, Boolean active);

    long countByBranchIdAndTeacherIdAndStatus(Long branchId, Long teacherId, StudentStatus status);
    long countByTeacherIdAndStatus(Long teacherId, StudentStatus status);

    @Query("""
            select s.branch.id, count(s) from Student s
            where s.teacher.id = :teacherId and s.status = :status
            group by s.branch.id
            """)
    List<Object[]> countByBranchGrouped(@Param("teacherId") Long teacherId,
                                        @Param("status") StudentStatus status);

    @Query("""
            select s from Student s
            where s.teacher.id = :teacherId
              and s.status = :status
              and (:branchId is null or s.branch.id = :branchId)
              and (:query is null
                   or lower(s.fullName) like lower(concat('%', :query, '%'))
                   or s.contactNumber like concat('%', :query, '%')
                   or s.id = :idQuery)
            """)
    Page<Student> search(@Param("teacherId") Long teacherId,
                         @Param("status") StudentStatus status,
                         @Param("branchId") Long branchId,
                         @Param("query") String query,
                         @Param("idQuery") Long idQuery,
                         Pageable pageable);

    @Query("""
            select s from Student s
            where s.teacher.id = :teacherId
              and (:branchId is null or s.branch.id = :branchId)
              and (:query is null
                   or lower(s.fullName) like lower(concat('%', :query, '%'))
                   or s.contactNumber like concat('%', :query, '%')
                   or s.id = :idQuery)
            """)
    Page<Student> searchAllStatuses(@Param("teacherId") Long teacherId,
                                    @Param("branchId") Long branchId,
                                    @Param("query") String query,
                                    @Param("idQuery") Long idQuery,
                                    Pageable pageable);
}

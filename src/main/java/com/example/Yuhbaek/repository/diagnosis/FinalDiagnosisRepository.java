package com.example.Yuhbaek.repository.diagnosis;

import com.example.Yuhbaek.entity.diagnosis.FinalDiagnosis;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FinalDiagnosisRepository extends JpaRepository<FinalDiagnosis, Long> {

    Optional<FinalDiagnosis> findByRoomId(Long roomId);

    Optional<FinalDiagnosis> findTopByUserIdOrderByCreatedAtDesc(Long userId);

    List<FinalDiagnosis> findTop10ByUserIdOrderByCreatedAtDesc(Long userId);

    List<FinalDiagnosis> findByUserIdOrderByCreatedAtDesc(Long userId);

    boolean existsByRoomId(Long roomId);
}
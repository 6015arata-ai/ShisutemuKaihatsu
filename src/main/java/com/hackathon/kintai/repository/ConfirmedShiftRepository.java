package com.hackathon.kintai.repository;

import com.hackathon.kintai.model.ConfirmedShift;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConfirmedShiftRepository extends JpaRepository<ConfirmedShift, Long> {

    List<ConfirmedShift> findByUserIdAndTargetMonth(String userId, String targetMonth);

    List<ConfirmedShift> findByTargetMonth(String targetMonth);
}
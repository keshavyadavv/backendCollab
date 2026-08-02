package com.executionservice.repository;

import com.executionservice.entity.UserCreditWallet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface UserCreditWalletRepository extends JpaRepository<UserCreditWallet, Long> {

    Optional<UserCreditWallet> findByUserId(Integer userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update UserCreditWallet w
            set w.credits = w.credits - :runs,
                w.runsRemaining = w.runsRemaining - :runs,
                w.totalRunsUsed = w.totalRunsUsed + :runs,
                w.updatedAt = :now
            where w.userId = :userId
              and w.credits >= :runs
              and w.runsRemaining >= :runs
            """)
    int consumeRunsAtomically(@Param("userId") Integer userId, @Param("runs") Integer runs, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update UserCreditWallet w
            set w.credits = w.credits + :runs,
                w.runsRemaining = w.runsRemaining + :runs,
                w.totalRunsPurchased = w.totalRunsPurchased + :runs,
                w.updatedAt = :now
            where w.userId = :userId
            """)
    int addRunsAtomically(@Param("userId") Integer userId, @Param("runs") Integer runs, @Param("now") LocalDateTime now);
}

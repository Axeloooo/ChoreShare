package com.choresync.household.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.choresync.household.entity.Household;

@Repository
public interface HouseholdRepository extends JpaRepository<Household, String> {
  Optional<Household> findByInviteCode(String inviteCode);

  /*
   * Sets the invite code only if the household has none yet, in one statement, so
   * two concurrent first reads cannot each store (and hand out) a different code.
   */
  @Modifying(clearAutomatically = true)
  @Transactional
  @Query("update Household h set h.inviteCode = :code, h.updatedAt = CURRENT_TIMESTAMP where h.id = :id and h.inviteCode is null")
  int setInviteCodeIfMissing(@Param("id") String id, @Param("code") String code);
}

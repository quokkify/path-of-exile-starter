package io.starter.repo;

import io.starter.entity.LeagueEntity;
import io.starter.entity.LeagueKind;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LeagueRepository extends JpaRepository<LeagueEntity, Long> {

  LeagueEntity findById(long id);

  LeagueEntity findByName(String name);

  // the newest one, should two leagues ever carry the same kind
  LeagueEntity findFirstByKindOrderByIdDesc(LeagueKind kind);

  boolean existsByKindIsNotNull();
}

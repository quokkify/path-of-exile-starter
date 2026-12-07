package io.starter.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString
@Entity
@Table(name = "leagues")
public class LeagueEntity extends Identity {

  @Column(unique = true)
  private @NotNull String name;
  @Version
  @Column(nullable = false)
  private long version;
  /** Null for leagues a user cannot choose, including a temporary league that has ended. */
  @Enumerated(EnumType.STRING)
  @Column(length = 32)
  private LeagueKind kind;
}

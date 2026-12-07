package io.starter.model.path_of_exile;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@EqualsAndHashCode
@ToString
@JsonIgnoreProperties(ignoreUnknown = true)
public class League {

  @JsonProperty("id")
  private String id;
  @JsonProperty("description")
  private String description;
  @JsonProperty("category")
  private Category category;
  @JsonProperty("rules")
  private List<Rule> rules;

  @Data
  @Builder
  @AllArgsConstructor
  @NoArgsConstructor
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Category {

    @JsonProperty("id")
    private String id;
    /** True only for the leagues of the running challenge league. */
    @JsonProperty("current")
    private Boolean current;
  }

  @Data
  @Builder
  @AllArgsConstructor
  @NoArgsConstructor
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Rule {

    @JsonProperty("id")
    private String id;
  }
}

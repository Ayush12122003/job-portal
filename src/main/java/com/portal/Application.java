package com.portal;
import jakarta.persistence.*;
import lombok.*;
@Entity @Table(name="applications") @Getter @Setter @NoArgsConstructor
public class Application {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
  private Long jobId, userId;
  private String status = "APPLIED";
}

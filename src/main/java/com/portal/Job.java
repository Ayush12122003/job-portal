package com.portal;
import jakarta.persistence.*;
import lombok.*;
@Entity @Table(name="jobs") @Getter @Setter @NoArgsConstructor
public class Job {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
  private String title, company, location;
  @Column(length=4000) private String description;
  private Long employerId;
}

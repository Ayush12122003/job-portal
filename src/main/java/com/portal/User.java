package com.portal;
import jakarta.persistence.*;
import lombok.*;
@Entity @Table(name="users") @Getter @Setter @NoArgsConstructor
public class User {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
  @Column(unique=true) private String email;
  private String password, role;
  @Column(columnDefinition="LONGTEXT") private String resume;
}

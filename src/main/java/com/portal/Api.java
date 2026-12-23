package com.portal;
import java.security.Principal;
import java.util.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api")
public class Api {
  record Login(String email, String password, String role) {}
  record JobIn(String title, String company, String location, String description) {}
  record Applicant(Long id, String job, String email, String status) {}

  private final UserRepo users; private final JobRepo jobs; private final ApplicationRepo apps;
  private final Security security; private final BCryptPasswordEncoder encoder; private final Matcher matcher;

  public Api(UserRepo u, JobRepo j, ApplicationRepo a, Security s, BCryptPasswordEncoder e, Matcher m) {
    users = u; jobs = j; apps = a; security = s; encoder = e; matcher = m;
  }
  private static ResponseStatusException fail(String msg) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
  }
  private User me(Principal p) { return users.findByEmail(p.getName()).orElseThrow(); }
  private Map<String, String> session(User u) { return Map.of("token", security.token(u), "role", u.getRole()); }

  @PostMapping("/auth/register") Map<String, String> register(@RequestBody Login in) {
    if (in.email() == null || !in.email().contains("@") || in.password() == null || in.password().length() < 8)
      throw fail("Enter a valid email and a password of 8+ characters");
    if (!"CANDIDATE".equals(in.role()) && !"EMPLOYER".equals(in.role())) throw fail("Invalid role");
    if (users.findByEmail(in.email()).isPresent()) throw fail("Email already registered");
    User u = new User(); u.setEmail(in.email()); u.setPassword(encoder.encode(in.password())); u.setRole(in.role());
    return session(users.save(u));
  }
  @PostMapping("/auth/login") Map<String, String> login(@RequestBody Login in) {
    User u = users.findByEmail(in.email()).filter(x -> encoder.matches(in.password(), x.getPassword()))
            .orElseThrow(() -> fail("Wrong email or password"));
    return session(u);
  }
  @GetMapping("/jobs") List<Job> all() { return jobs.findAll(); }

  @PostMapping("/candidate/resume") Map<String, String> resume(@RequestParam MultipartFile file, Principal p) {
    try (var doc = Loader.loadPDF(file.getBytes())) {
      User u = me(p); u.setResume(new PDFTextStripper().getText(doc)); users.save(u);
      return Map.of("message", "Resume uploaded");
    } catch (java.io.IOException e) { throw fail("Upload a readable PDF"); }
  }
  @GetMapping("/candidate/matches") List<Job> matches(Principal p) {
    String r = me(p).getResume();
    return r == null ? List.of() : matcher.match(r);
  }
  @PostMapping("/candidate/apply/{jobId}") Application apply(@PathVariable Long jobId, Principal p) {
    Long uid = me(p).getId();
    if (!jobs.existsById(jobId)) throw fail("Job not found");
    if (apps.existsByJobIdAndUserId(jobId, uid)) throw fail("Already applied");
    Application a = new Application(); a.setJobId(jobId); a.setUserId(uid);
    return apps.save(a);
  }
  @GetMapping("/candidate/applications") List<Applicant> mine(Principal p) {
    User u = me(p);
    return apps.findByUserId(u.getId()).stream().map(a -> row(a)).toList();
  }
  private Applicant row(Application a) {
    return new Applicant(a.getId(), jobs.findById(a.getJobId()).map(Job::getTitle).orElse("Removed"),
            users.findById(a.getUserId()).map(User::getEmail).orElse(""), a.getStatus());
  }

  @PostMapping("/employer/jobs") Job post(@RequestBody JobIn in, Principal p) {
    if (in.title() == null || in.title().isBlank()) throw fail("Title is required");
    Job j = new Job(); j.setTitle(in.title()); j.setCompany(in.company()); j.setLocation(in.location());
    j.setDescription(in.description()); j.setEmployerId(me(p).getId());
    jobs.save(j); matcher.index(j); return j;
  }
  @GetMapping("/employer/applications") List<Applicant> received(Principal p) {
    return jobs.findByEmployerId(me(p).getId()).stream()
            .flatMap(j -> apps.findByJobId(j.getId()).stream()).map(this::row).toList();
  }
  @PutMapping("/employer/applications/{id}") Application decide(@PathVariable Long id, @RequestParam String status, Principal p) {
    if (!Set.of("SHORTLISTED", "REJECTED").contains(status)) throw fail("Invalid status");
    Application a = apps.findById(id).orElseThrow(() -> fail("Not found"));
    Long owner = jobs.findById(a.getJobId()).map(Job::getEmployerId).orElse(null);
    if (!me(p).getId().equals(owner)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    a.setStatus(status); return apps.save(a);
  }
  record Account(Long id, String email, String role, boolean resumeUploaded) {}
  record Overview(List<Account> users, List<Applicant> applications) {}

  @GetMapping("/admin/overview") Overview overview() {
    return new Overview(
            users.findAll().stream().map(u -> new Account(u.getId(), u.getEmail(), u.getRole(), u.getResume() != null)).toList(),
            apps.findAll().stream().map(this::row).toList());
  }
  @Transactional @DeleteMapping("/admin/jobs/{id}") void delete(@PathVariable Long id) {
    apps.deleteByJobId(id); jobs.deleteById(id); matcher.remove(id);
  }
}

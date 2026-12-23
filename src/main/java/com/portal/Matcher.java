package com.portal;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.util.*;
import org.apache.http.HttpHost;
import org.apache.http.auth.*;
import org.apache.http.impl.client.BasicCredentialsProvider;
import org.elasticsearch.client.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Ranks jobs against resume text: Elasticsearch if ES_URL is set, else word overlap. */
@Service
public class Matcher {
  private final ObjectMapper json = new ObjectMapper();
  private final RestClient es;
  private final JobRepo jobs;

  public Matcher(@Value("${es.url}") String url, JobRepo jobs) {
    this.jobs = jobs;
    if (url.isBlank()) { es = null; return; }
    URI u = URI.create(url);
    var creds = new BasicCredentialsProvider();
    if (u.getUserInfo() != null) {
      String[] p = u.getUserInfo().split(":", 2);
      creds.setCredentials(AuthScope.ANY, new UsernamePasswordCredentials(p[0], p[1]));
    }
    int port = u.getPort() > 0 ? u.getPort() : 443;
    es = RestClient.builder(new HttpHost(u.getHost(), port, u.getScheme()))
      .setHttpClientConfigCallback(b -> b.setDefaultCredentialsProvider(creds)).build();
  }

  private String send(String method, String path, Object body) throws Exception {
    Request r = new Request(method, path);
    if (body != null) r.setJsonEntity(json.writeValueAsString(body));
    return new String(es.performRequest(r).getEntity().getContent().readAllBytes());
  }

  public void index(Job j) {
    if (es == null) return;
    try { send("PUT", "/jobs/_doc/" + j.getId(), Map.of("text", text(j))); }
    catch (Exception e) { System.err.println("ES index failed: " + e.getMessage()); }
  }

  public void remove(Long id) {
    if (es == null) return;
    try { send("DELETE", "/jobs/_doc/" + id, null); }
    catch (Exception e) { System.err.println("ES delete failed: " + e.getMessage()); }
  }

  public List<Job> match(String resume) {
    if (es != null) try {
      String q = resume.substring(0, Math.min(resume.length(), 4000));
      var hits = json.readTree(send("POST", "/jobs/_search",
        Map.of("size", 10, "query", Map.of("match", Map.of("text", q))))).at("/hits/hits");
      List<Job> out = new ArrayList<>();
      hits.forEach(h -> jobs.findById(h.get("_id").asLong()).ifPresent(out::add));
      return out;
    } catch (Exception e) { System.err.println("ES search failed: " + e.getMessage()); }
    Set<String> words = words(resume);
    return jobs.findAll().stream()
      .map(j -> Map.entry(j, words(text(j)).stream().filter(words::contains).count()))
      .filter(e -> e.getValue() > 0)
      .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
      .limit(10).map(Map.Entry::getKey).toList();
  }

  private String text(Job j) { return j.getTitle() + " " + j.getDescription(); }
  private Set<String> words(String s) {
    Set<String> w = new HashSet<>(Arrays.asList(s.toLowerCase().split("[^a-z0-9+#]+")));
    w.removeAll(Set.of("", "a", "an", "and", "the", "to", "of", "in", "for", "with", "on", "is", "we"));
    return w;
  }
}

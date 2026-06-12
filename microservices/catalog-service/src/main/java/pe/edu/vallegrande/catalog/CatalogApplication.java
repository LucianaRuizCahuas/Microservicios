package pe.edu.vallegrande.catalog;

import io.micrometer.core.instrument.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@SpringBootApplication
public class CatalogApplication {
  public static void main(String[] args) { SpringApplication.run(CatalogApplication.class, args); }
}

record Book(String id, String title, String author, boolean available) {}

@RestController
@RequestMapping("/books")
class CatalogController {
  private final Map<String, Book> books = new ConcurrentHashMap<>();
  private final Counter requests;
  private final Counter unavailable;
  private final io.micrometer.core.instrument.Timer latency;
  private final AtomicInteger delayGauge;

  CatalogController(MeterRegistry registry, @Value("${CATALOG_DELAY_MS:0}") int delayMs) {
    books.put("1", new Book("1", "Clean Code", "Robert Martin", true));
    books.put("2", new Book("2", "Effective Java", "Joshua Bloch", true));
    requests = registry.counter("catalog_requests_total");
    unavailable = registry.counter("catalog_unavailable_total");
    latency = registry.timer("catalog_request_duration");
    delayGauge = registry.gauge("catalog_delay_ms", new AtomicInteger(delayMs));
    registry.gaugeMapSize("catalog_books_total", Tags.empty(), books);
  }

  private void delay() {
    try { Thread.sleep(delayGauge.get()); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
  }

  @GetMapping
  Collection<Book> all() { return latency.record(() -> { requests.increment(); delay(); return books.values(); }); }

  @GetMapping("/{id}")
  ResponseEntity<Book> one(@PathVariable String id) {
    return latency.record(() -> { requests.increment(); delay(); return ResponseEntity.of(Optional.ofNullable(books.get(id))); });
  }

  @PostMapping
  Book create(@RequestBody Book book) { requests.increment(); books.put(book.id(), book); return book; }

  @PutMapping("/{id}/availability")
  ResponseEntity<Book> availability(@PathVariable String id, @RequestParam boolean available) {
    requests.increment();
    Book old = books.get(id);
    if (old == null) return ResponseEntity.notFound().build();
    Book updated = new Book(old.id(), old.title(), old.author(), available);
    books.put(id, updated);
    if (!available) unavailable.increment();
    return ResponseEntity.ok(updated);
  }

  @DeleteMapping("/{id}")
  ResponseEntity<Void> delete(@PathVariable String id) {
    requests.increment();
    return books.remove(id) == null ? ResponseEntity.notFound().build() : ResponseEntity.noContent().build();
  }
}

@RestController
class CatalogHealthController {
  @GetMapping("/health")
  Map<String, String> health() { return Map.of("status", "UP", "service", "catalog-service"); }
}

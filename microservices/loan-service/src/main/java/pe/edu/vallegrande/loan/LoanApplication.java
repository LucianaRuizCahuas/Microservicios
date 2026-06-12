package pe.edu.vallegrande.loan;

import io.micrometer.core.instrument.*;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@SpringBootApplication
public class LoanApplication {
  public static void main(String[] args) { SpringApplication.run(LoanApplication.class, args); }
  @Bean WebClient catalogClient(@Value("${CATALOG_URL:http://localhost:8081}") String url) {
    return WebClient.builder().baseUrl(url).build();
  }
}

record Book(String id, String title, String author, boolean available) {}
record Loan(String id, String bookId, String user, LocalDate date) {}

@RestController
@RequestMapping("/loans")
class LoanController {
  private static final Logger log = LoggerFactory.getLogger(LoanController.class);
  private final Map<String, Loan> loans = new ConcurrentHashMap<>();
  private final WebClient catalog;
  private final Duration timeout;
  private final Counter created;
  private final Counter rejected;
  private final Counter timeouts;
  private final io.micrometer.core.instrument.Timer latency;

  LoanController(WebClient catalog, MeterRegistry registry, @Value("${CATALOG_TIMEOUT_MS:1000}") long timeoutMs) {
    this.catalog = catalog;
    this.timeout = Duration.ofMillis(timeoutMs);
    created = registry.counter("loan_created_total");
    rejected = registry.counter("loan_rejected_total");
    timeouts = registry.counter("loan_catalog_timeouts_total");
    latency = registry.timer("loan_request_duration");
    registry.gaugeMapSize("loan_active_total", Tags.empty(), loans);
  }

  @GetMapping Collection<Loan> all() { return loans.values(); }
  @GetMapping("/{id}") Mono<Loan> one(@PathVariable String id) {
    return Mono.justOrEmpty(loans.get(id)).switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)));
  }

  @PostMapping Mono<Loan> create(@RequestBody Loan request) {
    return latency.record(() -> catalog.get().uri("/books/{id}", request.bookId()).retrieve().bodyToMono(Book.class)
      .timeout(timeout)
      .flatMap(book -> {
        if (!book.available()) { rejected.increment(); return Mono.error(new ResponseStatusException(HttpStatus.CONFLICT, "Libro no disponible")); }
        Loan loan = new Loan(UUID.randomUUID().toString(), book.id(), request.user(), LocalDate.now());
        loans.put(loan.id(), loan); created.increment(); return Mono.just(loan);
      })
      .onErrorMap(java.util.concurrent.TimeoutException.class, e -> {
        timeouts.increment(); log.error("Timeout consultando catalog-service");
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Catalogo temporalmente no disponible");
      }));
  }

  @DeleteMapping("/{id}") Mono<Void> returnBook(@PathVariable String id) {
    return loans.remove(id) == null ? Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)) : Mono.empty();
  }

  @GetMapping("/user/{user}") List<Loan> byUser(@PathVariable String user) {
    return loans.values().stream().filter(l -> l.user().equalsIgnoreCase(user)).toList();
  }
}

@RestController
class LoanHealthController {
  @GetMapping("/health") Map<String, String> health() { return Map.of("status", "UP", "service", "loan-service"); }
}

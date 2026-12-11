# BharatAir Index — Java OOP, Pure JDBC & Swing Architecture Guide

This guide maps the Java implementation in `backend-java/` directly to core OOP, Swing GUI, Pure JDBC, and Advanced Java concepts.

---

## 1. Database & Pure JDBC (`java.sql.*`)

- **Default Database (100% Pure Java Embedded H2):** Configured in `backend-java/src/main/resources/application.properties` (`jdbc:h2:file:./data/bharatair_db;MODE=MySQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE`). On first launch (both locally and inside Docker), `DatabaseInitializer` creates all 5 tables (`routes`, `daily_fare_stats`, `flight_highlights`, `price_alerts`, `alert_notifications`) and automatically seeds them from filesystem `datasets/` or bundled classpath `datasets/india_airfare_index_*.json`.
- **Optional MySQL Mode:** Activates `application-mysql.properties` when `DB_MODE=mysql` or `--spring.profiles.active=mysql` is explicitly set.
- **Core JDBC Implementation (No `JdbcTemplate` in repositories):**
  - `com.bharatair.repository.JdbcRepository<T, ID>` — Generic DAO interface.
  - `com.bharatair.repository.JdbcRowMapper<T>` — `@FunctionalInterface` mapping `ResultSet` rows.
  - `com.bharatair.repository.AbstractJdbcRepository<T, ID>` — Abstract base class managing `Connection`, `PreparedStatement`, `ResultSet`, `Statement.RETURN_GENERATED_KEYS`, `DatabaseMetaData`, and overloaded query helpers.
  - Concrete JDBC repositories (`@Override mapRow`, `findById`, `findAll`, `count`):
    - `RouteRepository`
    - `FareStatsRepository`
    - `FlightHighlightRepository`
    - `AlertRepository` (CRUD + `Statement.RETURN_GENERATED_KEYS`)
    - `ImportRepository` (explicit JDBC transactions: `setAutoCommit(false)`, `PreparedStatement.addBatch()`, `executeBatch()`, `commit()`, `rollback()`)

---

## 2. Java Swing Desktop GUI (`javax.swing`)

- **Launcher:** `com.bharatair.gui.BharatAirSwingApp` (or `java -jar target/bharatair-backend-2.0.0.jar --gui`).
- **Main Frame:** `BharatAirMainFrame extends JFrame` with header bar (`JLabel`, `JButton`), `JFileChooser` JSON import, and `JTabbedPane` navigation across 4 screens:
  1. `RouteExplorerPanel` — `JComboBox`, `JTextField`, `JButton`, `JTable`, input validation (`JOptionPane`), and custom `FareTrendChartPanel` (`Graphics2D` in `paintComponent`).
  2. `PriceAlertsPanel` — Full CRUD form (`Create`, `Pause/Activate`, `Delete`, `Evaluate Alerts`) + `JTable` + validation.
  3. `TravelAdvisorPanel` — Preset question buttons, inputs, `JTextArea`, and `JTable` running via `SwingWorker`.
  4. `CompositeIndexPanel` — 18-route Composite Index table and live `DatabaseMetaData` JDBC inspector.

---

## 3. OOP & Advanced Java Constructs Map

| Concept | Where Implemented |
| :--- | :--- |
| **Classes, Objects, Constructors, Encapsulation, `static` / `final`** | Entities, DTO records, `StatsMathUtil`, `ValidationUtil`, `RouteParserUtil`, all services & Swing panels |
| **Interfaces** | `JdbcRepository<T, ID>`, `JdbcRowMapper<T>`, `AlertEvaluationRule`, `AdvisorExplanationStrategy` |
| **Abstract Classes & Inheritance (`extends`)** | `AbstractJdbcRepository<T, ID>`, `AbstractAlertRule`, `AbstractAdvisorExplainer`, `AbstractDashboardPanel`, custom exceptions |
| **Method Overriding (`@Override`) & Polymorphism** | `TargetFareAlertRule` / `PercentDropAlertRule` in `AlertService`; `GroqAdvisorExplainer` / `DeterministicAdvisorExplainer` in `TravelAdvisorService`; `refreshData()` across `AbstractDashboardPanel` subclasses; `paintComponent` in `FareTrendChartPanel` |
| **Method Overloading** | `queryList(...)` / `queryOne(...)` in `AbstractJdbcRepository`; `findById(Long)` / `findById(long)` in `AlertRepository`; `formatCommaInt(...)` in `StatsMathUtil` |
| **Enumerations (`enum`)** | `AlertType`, `HighlightType`, `NotificationStatus`, `DealRating`, `BookingAction` (`com.bharatair.model`) |
| **Generics & Collections** | `JdbcRepository<T, ID>`, `AbstractJdbcRepository<T, ID>`, `JdbcRowMapper<T>`, `EnumMap`, `List`, `Map`, `Set` |
| **File I/O** | Jackson streaming `JsonParser` + `Files.newBufferedReader` in `DatasetImportService`, `PipelineCompatService`, `DotenvEnvironmentPostProcessor` |
| **User-Defined Exceptions** | `BadRequestException`, `ResourceNotFoundException`, `JdbcDatabaseException` (`com.bharatair.exception`) |
| **Multithreading** | `SwingWorker` background tasks in `BharatAirMainFrame`, `PriceAlertsPanel`, `TravelAdvisorPanel`; `@Scheduled` `AlertScheduler` |

# Football Data & Transfer Management System

A football transfer, scouting, and market valuation web application (Transfermarkt-style) built with **Java 17+**, **Spring Boot 3**, **Thymeleaf**, and **PostgreSQL** using **raw SQL via Spring `JdbcTemplate`** (no JPA/Hibernate).

---

## Key Features

- **Player Directory & KPI Dashboard (`/`)**
  - Displays live squad and market valuation data from the PostgreSQL view `vw_player_overview`.
  - Summary KPIs: **Total Players**, **Total Market Value (€)**, and **Active Clubs**.
  - Case-insensitive search by player name or nationality (`ILIKE`) and filtering by `primary_position`.

- **Player Registration & Inline Management (`/players/manage`)**
  - Register new players into the `player` table with club selection from `club`.
  - Inline table editor to update any player's `current_market_value` and `availability_status` (`Fit`, `Injured`, `Suspended`).

- **Automatic SQL Query Audit Log (`/logs`)**
  - Central `LoggedJdbcExecutor` service wraps `JdbcTemplate` and logs every business `SELECT`, `INSERT`, `UPDATE`, and `DELETE` statement into `sql_query_log` with execution timestamp and `SUCCESS` / `FAILED` status.
  - Queries reading `sql_query_log` itself are executed unlogged (`queryUnlogged`) to prevent infinite logging loops.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language | Java 17+ |
| Framework | Spring Boot 3.3.5 (`spring-boot-starter-web`, `spring-boot-starter-jdbc`, `spring-boot-starter-thymeleaf`) |
| Database | PostgreSQL (`org.postgresql:postgresql`) |
| Data Access | Raw SQL with `JdbcTemplate` + `LoggedJdbcExecutor` |
| Frontend | Thymeleaf + custom editorial sports-data CSS |
| Build Tool | Apache Maven |

---

## Database Objects Used

The application connects to an existing PostgreSQL database and expects the following objects to already exist:

- **View `vw_player_overview`**
  `player_id`, `full_name`, `age`, `nationality`, `primary_position`, `preferred_foot`, `current_market_value`, `availability_status`, `club_name`, `league_name`, `contract_end_date`, `weekly_salary`
- **Table `player`**
  `player_id`, `first_name`, `last_name`, `date_of_birth`, `nationality`, `preferred_foot`, `primary_position`, `current_market_value`, `availability_status`, `club_id`
- **Table `club`**
  `club_id`, `name`, `foundation_year`, `country`, `stadium_name`, `budget`, `league_id`
- **Table `sql_query_log`**
  `log_id`, `executed_query`, `execution_timestamp`, `operation_type`, `execution_status`

---

## Project Structure

```text
transfermarkt-web/
├── pom.xml
├── .gitignore
└── src/main/
    ├── java/com/transfermarkt/
    │   ├── TransfermarktWebApplication.java
    │   ├── controller/
    │   │   ├── PlayerController.java
    │   │   └── LogController.java
    │   ├── db/
    │   │   └── LoggedJdbcExecutor.java
    │   ├── model/
    │   │   ├── ClubOption.java
    │   │   ├── DashboardKpis.java
    │   │   ├── NewPlayerForm.java
    │   │   ├── PlayerOverview.java
    │   │   └── SqlQueryLogEntry.java
    │   └── repository/
    │       └── ScoutingRepository.java
    └── resources/
        ├── application.properties
        ├── static/css/styles.css
        └── templates/
            ├── fragments/nav.html
            ├── index.html
            ├── manage-players.html
            └── logs.html
```

---

## Getting Started

### 1. Configure PostgreSQL
Update `src/main/resources/application.properties` with your database credentials:

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/postgres
spring.datasource.username=postgres
spring.datasource.password=YOUR_PASSWORD
server.port=8080
```

### 2. Build & Run
Package the application and run the executable JAR:

```bash
mvn clean package -DskipTests
java -jar target/transfermarkt-web-0.0.1-SNAPSHOT.jar
```

### 3. Open in Browser
- **Player Directory:** http://localhost:8080/
- **Manage Players:** http://localhost:8080/players/manage
- **SQL Audit Log:** http://localhost:8080/logs

# CLAUDE.md

一律使用繁體中文回復
This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Spring Boot 4 / Java 21 backend for the [list-project-angular](https://github.com/les269/list-project-angular) frontend. `AGENTS.md` and `.github/copilot-instructions.md` hold the full conventions; the essentials are below.

## Commands

Gradle (Kotlin DSL) is the active build. Ignore `pom.xml.bak`, `mvnw*`, `target/`, and the Maven/Spring Boot 3 references in `README.md` and the copilot instructions.

```powershell
.\gradlew.bat build                                        # compile + test + package
.\gradlew.bat test                                         # all tests
.\gradlew.bat test --tests '*ApiRequestConfigContractTest' # single class
.\gradlew.bat test --tests '*SpiderMappingServiceTest.someMethod'  # single method
.\gradlew.bat bootRun                                      # http://localhost:8081/list-project-backend
.\gradlew.bat bootJar                                      # build/libs/list-project-backend.jar
.\gradlew.bat deploy                                       # test + bootJar → 結束排程工作 → 複製 JAR → 執行排程工作（見 scripts/register-logon-task.ps1）
```

No lint/format task exists. Swagger UI is provided by springdoc (see `docs/openapi.md`).

## Architecture

### Two databases, routed at runtime

This is the key concept. Full write-up: [spec/dynamic-datasource.md](spec/dynamic-datasource.md).

- **Local DB** (SQLite, fixed): system settings only — `setting`, `database_config`, `disk`. Schema in `src/main/resources/local.sql`. Entities/repos under `entity/local`, `repository/local`. Configured by `config/LocalDataSourceConfig`.
- **Dynamic DB** (SQLite or PostgreSQL): all business data. Which DB is chosen per call from `setting.current_dynamic_database`, which points at a row in `database_config`. Entities/repos under `entity/dynamic`, `repository/dynamic`.
- Routing lives in `config/datasource/`: `DynamicDatabaseAspect` intercepts `@UseDynamic`/`@UseDynamicTx`, reads the current key from the local DB, and stores it in `DynamicDataSourceContextHolder` (a ThreadLocal with a nesting depth counter). `DynamicRoutingDataSource` reads that key. `DynamicDataSourceRefresher` rebuilds the target DataSources from `database_config`.
- **Rules:**
  - Every ServiceImpl that touches dynamic repositories must have `@UseDynamic` at class level. Without it, the call goes to the default data source.
  - For writes that need a transaction, use `@UseDynamicTx`. A plain `@Transactional` binds to `localTransactionManager`, and dynamic repositories will not join it.
- Schemas are applied at startup by `config/DatabaseInitializer` using `CREATE TABLE IF NOT EXISTS` scripts. Business tables are defined twice: `dynamic.sql` (SQLite) and `dynamic-postgresql.sql`. **Keep both in sync.** The initializer splits scripts on `;`, so do not put semicolons inside statements. Changes to existing tables/columns are migrated manually by the owner: do not add migration scripts, startup auto-migration, or migration tests.

### Layering

Each feature (`common`, `connection`, `dataset`, `file`, `search`, `share`, `spider`, `theme`) has a matching subpackage in every layer: `controller/<f>`, `service/<f>` (interface and `*ServiceImpl` side by side; the `service/impl/` path in the copilot instructions is outdated), `domain/<f>` (`*TO` DTOs), `mapper/<f>`, `entity/dynamic/<f>`, `repository/dynamic/<f>`.

- Mappers: `@Mapper(config = SpringAndIgnoreUnmappedMapperConfig.class)`. Keep all entity↔TO mapping in MapStruct.
- Repositories may only be called from the Service layer (`*ServiceImpl`). Controllers, mappers, config, utils, and other non-service classes must not inject or call repositories directly; go through a Service instead.
- Controller 以注入自己 feature 的 Service 為主；跨 feature 的協調 service（目前只有 `SpiderJobLaunchService`，負責把耗時動作包成背景任務並決定鎖）可以額外注入。`SpiderJobService.runWhenIdle` 這類協調邏輯放在 Service，不要寫在 Controller。
- Repositories use `nativeQuery = true` `@Query` methods. JSON columns use `@JdbcTypeCode(SqlTypes.JSON)`. Enums are stored with `@Enumerated(EnumType.STRING)` and defined in `utils/Global.java`, which also holds shared constants.
- Controllers: `@RestController @RequestMapping("api")` (CORS is configured globally in `config/WebConfiguration`; do not add `@CrossOrigin`), with routes like `/api/foo-bar/all`, `/api/foo-bar?id=`, `POST /api/foo-bar/update`, `DELETE /api/foo-bar/delete?id=`, `/api/foo-bar/in-use?id=`.
- Injection is by constructor only (`@RequiredArgsConstructor` + `private final`).
- Time: the JVM runs in UTC, so entity `LocalDateTime` time points are UTC (SQLite stores them as epoch millis via `Timestamp`). TO time points are `Instant` (JSON with `Z`), converted by the static `mapper/TimeMapper`. Use `LocalDateTime` in TOs only for wall-clock values such as the schedule `startTime`. Anything about the user's "now" or wall-clock settings (schedule default zone, spider `CURRENT_DATE`, backup file names) uses `SettingService.getSystemTimeZone()`, not the JVM default. See `docs/time-zone.md`.

### Spider / scraping

`service/spider` is the largest subsystem.

- `SpiderExecutionService` fetches pages with JSoup.
- `ExtractionRuleService` and `utils/ValuePipelineUtils` extract values with CSS selectors or JsonPath, then pass them through transform pipelines (replace-value maps, OpenCC Chinese conversion).
- The pagination services (`SpiderPagination*`) handle multi-page flows.
- Group datasets (`service/dataset`) feed spider results into datasets.
- Long-running spider/dataset refreshes run as background jobs (`SpiderJobService`, table `spider_job` in the local DB) with lock keys; conflicts return 409, and switching the dynamic DB is blocked while jobs are active. See `docs/spider-job.md`.
- See `docs/` for behavior contracts: `group-dataset-spider.md`, `spider-pagination.md`, `replace-value-map-pipeline.md`, `extract-objects.md`, `api-request-config.md`, `host-credential.md`.

## Mandatory rule: no DB access inside loops

Never run DB operations inside any loop construct. This covers `for`/enhanced `for`/`while`/`do-while`, `forEach`, and Stream (including parallel) callbacks. It also covers methods called from a loop that hit the DB indirectly, and JPA lazy loading. Do not put queries in a loop's init, condition, or source expression either (e.g. `for (var x : repo.findAll())`). Query everything before the loop and iterate over in-memory data. Collect inserts, updates, and deletes, then apply them in one batch after the loop (`saveAll`, `deleteAll…`, `IN (...)` queries).

## Coding guidelines

- **共用性與可讀性並重**：抽取共用函式、工具類別或元件時，必須同時兼顧可讀性。不要為了消除重複而硬塞過多旗標參數（flag parameters）或複雜條件分支；若抽象後反而讓意圖變模糊，寧可保持獨立或拆成語意明確的小函式。
- **Lambda 表達式限制**：嚴禁將多個 Lambda 疊在一起（避免多層巢狀 Lambda 或過長的鏈式 Lambda 組合）。在縮短程式碼時，必須優先考慮容易閱讀與除錯；若邏輯需要多個步驟或複雜判斷，應抽成具名函式或改用清楚的迴圈／區域變數，禁止為了追求單行簡潔而犧牲可讀性。

## Other conventions

- Commits use prefixes `feat:` / `refactor:` / `test:` / `chore:`, usually with Traditional Chinese descriptions.
- Update `docs/` (e.g. `docs/api-reference.md`) when API contracts change.
- Tests (JUnit 5, Spring Boot Test, Mockito) must not depend on developer databases or external services.
- `application.yml` hardcodes a machine-specific SQLite path (`C:/code/CI-CD/tempdata/...`). Override it locally, and never commit local DB files or browser profiles.

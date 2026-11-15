# Changelog

## 0.2.0 (2026-11-15)

Jalon : [Sprint 2](https://gitlab.univ-nantes.fr/groups/but-info-etu/info3/e2627/sae5/eq1-2/-/milestones?search_title=Sprint%202&state=all) · [Comparer v0.1.0...v0.2.0](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/compare/v0.1.0...v0.2.0)

### Nouveautés

- Enforce a minimum mutation score (!39), par Niels PLU

### Technique

- Use mici_ci 1.7.1 (!35), par Niels PLU
- Enable the Gradle configuration cache (!36), par Niels PLU
- Remove the Ktor sample code and stop receiving treatments (!38), par Niels PLU

### Documentation

- Add a Constat section to the issue templates (!40), par Niels PLU
- Design the medication catalog data model (!41), par Mathis TONG--HATET

### Tickets livrés

- [#19 Enable the Gradle configuration cache](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/19)
- [#22 Enforce a minimum mutation score](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/22)
- [#23 Design the medication catalog data model](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/23)
- [#24 Remove the Ktor sample code and stop receiving treatments](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/24)

## 0.1.0 (2026-11-06)

Jalon : [Sprint 1](https://gitlab.univ-nantes.fr/groups/but-info-etu/info3/e2627/sae5/eq1-2/-/milestones?search_title=Sprint%201&state=all)

### Nouveautés

- Initialize server project structure (!4), par Mathis TONG--HATET
- feat(api-docs): generate OpenAPI spec and Swagger UI (!12), par Niels PLU
- Set up PostgreSQL with Exposed and Flyway (!13), par Niels PLU

### Corrections

- Fix health check timeout (!18), par Niels PLU

### Technique

- Set up Conventional Commits (commit-msg hook) - server (!1), par Niels PLU
- Set up mutation testing (PIT) (!5), par Niels PLU
- Set up CI pipeline (!6), par Niels PLU
- Automate GitLab releases on merge into main (!8), par Niels PLU
- Automate Gitflow release and hotfix branches (!9), par Niels PLU
- Set up strict linting, pre-commit hook and lint CI (!10), par Niels PLU
- Use mici_ci components at 1.0.0 (!14), par Niels PLU
- Use mici_ci components at 1.1.0 (!15), par Niels PLU
- Align Kotlin and detekt versions with the client (!17), par Niels PLU
- Align architecture rules with the client (!19), par Niels PLU
- Bump mici_ci components to 1.2.0 (!21), par Niels PLU
- Bump mici_ci components to 1.3.0 (!22), par Niels PLU
- Unify lint config with the client (!23), par Niels PLU
- Use the shared release component (!24), par Niels PLU
- Rename the server root package to mici.server (!25), par Niels PLU
- Use mici_ci 1.5.0 and detect leaked secrets (!26), par Niels PLU
- Use the shared retry of mici_ci 1.6.0 (!27), par Niels PLU
- Declare the OpenAPI file as a test output (!28), par Niels PLU
- Use mici_ci 1.6.1 (!29), par Niels PLU
- Use mici_ci 1.7.0 (!30), par Niels PLU
- Cancel outdated pipelines and drop redundant Gradle variables (!31), par Niels PLU

### Documentation

- Add issue and MR templates (!2), par Niels PLU
- Add link to contributing guide (!3), par Niels PLU
- Set up vertical slice architecture with DDD and Konsist (!11), par Niels PLU

### Tickets livrés

- [#1 Initialize server project structure](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/1)
- [#2 Add Swagger UI generated from the API routes](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/2)
- [#4 Set up mutation testing (PIT)](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/4)
- [#5 Set up CI pipeline](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/5)
- [#6 Automate GitLab releases on merge into main](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/6)
- [#7 Automate Gitflow release and hotfix branches](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/7)
- [#9 Set up strict linting, pre-commit hook and lint CI](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/9)
- [#10 Set up vertical slice architecture with DDD and architecture tests](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/10)
- [#11 Set up PostgreSQL with Exposed and Flyway](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/11)
- [#12 Retry CI jobs on infrastructure failures](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/12)
- [#13 Rename the server package to mici.server](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/13)
- [#14 Align Kotlin and detekt versions with the client](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/14)
- [#15 Cancel outdated pipelines and drop redundant Gradle variables](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/15)
- [#17 Health endpoint can take more than 2 seconds when the database is frozen](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/17)
- [#18 Align architecture rules with the client](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/18)
- [#20 Declare the OpenAPI file as a test output](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/work_items/20)

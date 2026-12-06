# SOEN 342 Project

## Group Members:
- Andrew Phillips 40299805 - TEAM LEADER
- Jalen Bayne 40319433
- Ashton Levine 40306341

-demo recording link: https://drive.google.com/file/d/1Rv3KtPENxqMf7jJQKOT6UBm0sLrVerup/view?usp=sharing

## Running the Application with SQLite

Requires JDK 17 or newer. Commands below are for macOS/Linux.

### First-time setup

From the repository root:

```bash
cd SOEN342-Iteration-II
mkdir -p lib out

curl -fL \
  -o lib/sqlite-jdbc-3.51.1.0.jar \
  https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.51.1.0/sqlite-jdbc-3.51.1.0.jar

curl -fL \
  -o lib/ical4j-4.2.5.jar \
  https://repo.maven.apache.org/maven2/org/mnode/ical4j/ical4j/4.2.5/ical4j-4.2.5.jar

curl -fL \
  -o lib/slf4j-api-2.0.12.jar \
  https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/2.0.12/slf4j-api-2.0.12.jar

curl -fL \
  -o lib/commons-codec-1.17.0.jar \
  https://repo.maven.apache.org/maven2/commons-codec/commons-codec/1.17.0/commons-codec-1.17.0.jar

curl -fL \
  -o lib/commons-lang3-3.18.0.jar \
  https://repo.maven.apache.org/maven2/org/apache/commons/commons-lang3/3.18.0/commons-lang3-3.18.0.jar

curl -fL \
  -o lib/threeten-extra-1.8.0.jar \
  https://repo.maven.apache.org/maven2/org/threeten/threeten-extra/1.8.0/threeten-extra-1.8.0.jar
```

Each teammate must download these libraries locally. JAR files are excluded from Git.

### Compile and run

Run from `SOEN342-Iteration-II`:

```bash
javac --release 17 -cp "lib/*" -d out src/main/java/*.java
java -cp "out:lib/*" Main
```

On Windows, use `;` instead of `:` in the classpath:

```bash
java -cp "out;lib/*" Main
```

SQLite automatically creates `appointments.db` in the current directory.
No separate database server is required. Saved professionals and
availability are loaded when the application restarts.

Each computer has its own local database.

### Use a separate test database

To keep test data separate from `appointments.db`, run:

```bash
java -Dats.database=sqlite-test.db -cp "out:lib/*" Main
```

This uses `sqlite-test.db` instead of `appointments.db`. Each database retains
its own saved data across application restarts.

### Reset the databases

Exit the application and close any SQLite sessions first. From
`SOEN342-Iteration-II`, delete only the test database with:

```bash
rm sqlite-test.db
```

To reset both the default and test databases:

```bash
rm appointments.db sqlite-test.db
```

Deleting a database removes all its saved data. The application automatically
recreates the selected database with empty tables on its next launch.

### Optional: inspect the database

If the SQLite command-line tool is installed:

```bash
sqlite3 appointments.db
```

Inside SQLite:

```sql
.tables
SELECT * FROM healthcare_professional;
SELECT * FROM time_slot;
.quit
```

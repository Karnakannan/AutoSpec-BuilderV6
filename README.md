# AutoSpec Generator (AutoSpec Builder Project)

**AutoSpec Generator** is a single-JAR Spring Boot 3 application that performs static analysis across multi-folder Java/Spring Boot repositories, decompiles JAR libraries into text/source, extracts YAML/XML/JSON/properties configurations, generates full Class & Data Flow Diagrams, outputs validated OpenAPI 3.0 YAML & JSON specifications, and integrates **Antora** (either auto-downloaded or from an external path with its own Node.js).

## 1. Build the Single Executable Fat JAR
```bash
cd autospec-generator
mvn clean package -DskipTests
```
This creates a single runnable fat JAR at:
`target/autospec-generator.jar`

## 2. Run Modes (Windows & Linux)

### Mode A: Interactive Web Dashboard (Default)
```bash
java -Dautospec.output-dir=/opt/autospec/output \
     -jar target/autospec-generator.jar
```
Open **http://localhost:8080/**. Enter multiple source folders separated by **commas** (or newlines).

### Mode B: Headless Fat-JAR CLI Run with VM Arguments
Pass comma-separated input folders, custom output directory, and optional external Antora + Node.js paths:

**Linux / macOS:**
```bash
java \
  -Dautospec.cli.auto-run=true \
  -Dautospec.cli.exit-after-run=true \
  -Dautospec.cli.project-name=my-banking-suite \
  -Dautospec.cli.source-folders="/opt/repos/service-a,/opt/repos/service-b" \
  -Dautospec.output-dir="/opt/autospec/output" \
  -Dautospec.antora.custom-antora-path="/opt/tools/antora/node_modules/.bin/antora" \
  -Dautospec.antora.custom-node-path="/opt/tools/node-v20/bin" \
  -jar target/autospec-generator.jar
```

**Windows (CMD / PowerShell):**
```cmd
java ^
  -Dautospec.cli.auto-run=true ^
  -Dautospec.cli.project-name=my-banking-suite ^
  -Dautospec.cli.source-folders="D:\Project\repo-a,D:\Project\repo-b" ^
  -Dautospec.output-dir="D:\AutoSpec-Output" ^
  -Dautospec.antora.custom-antora-path="D:\Tools\antora\node_modules\.bin\antora.cmd" ^
  -Dautospec.antora.custom-node-path="D:\Tools\node-v20" ^
  -jar target\autospec-generator.jar
```

## 3. Configurable Placeholders (`application.yml` / VM Arguments)
| Property / VM Argument (`-D...`) | Env Var Placeholder | Purpose |
| :--- | :--- | :--- |
| `autospec.output-dir` | `AUTOSPEC_OUTPUT_DIR` | Custom output directory for OpenAPI, diagrams, and Antora site |
| `autospec.antora.custom-antora-path` | `AUTOSPEC_ANTORA_PATH` | External Antora binary or folder (bypasses auto-download) |
| `autospec.antora.custom-node-path` | `AUTOSPEC_NODE_PATH` | External Node.js `bin` folder or executable for Antora/npm |
| `autospec.cli.source-folders` | `AUTOSPEC_SOURCE_FOLDERS` | Comma-separated input repository paths for CLI mode |
| `autospec.cli.auto-run` | `AUTOSPEC_CLI_AUTORUN` | Set `true` to run immediately on JAR startup |
| `autospec.cli.exit-after-run` | `AUTOSPEC_CLI_EXIT` | Set `true` to exit JVM after CLI build completes |

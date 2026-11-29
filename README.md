<h1 align="center">Project D</h1>

<p align="center">
  <a href="https://github.com/AlexToday111/language-compiler/actions/workflows/ci.yml?query=branch%3Amain"><img src="https://github.com/AlexToday111/language-compiler/actions/workflows/ci.yml/badge.svg?branch=main" alt="Java CI"></a>
  <a href=".github/workflows/ci.yml"><img src="https://img.shields.io/badge/Java-11%20%7C%2017-blue" alt="Java 11 and 17"></a>
</p>

Project D implements a dynamically typed programming language in Java 11. Its
compiler front end produces an immutable abstract syntax tree (AST), validates
lexical scopes and control flow, and optionally optimizes the tree. A tree-walking
interpreter executes the AST on the JVM; the project does not generate bytecode
or machine code.

<h2 align="center">Team</h2>

**Krutaya Komanda**, Innopolis University:

- Albert Arselgov
- Ernest Kudakaev
- Nikita Khripunkov

<h2 align="center">Quick Start</h2>

Prerequisites: JDK 11 or newer, Maven 3.6.3 or newer, and Git.

```sh
git clone https://github.com/AlexToday111/language-compiler.git
cd language-compiler
mvn clean verify
java -jar target/projectd.jar examples/demo/pipeline.d
```

Expected output:

```text
11
```

No runtime dependencies or services are required. Run example commands from the
repository root.

The project is compiled with `--release 11` and verified on JDK 11 and JDK 17 through GitHub Actions.

<h2 align="center">Language Overview</h2>

Values include integers, reals, booleans, strings, `none`, heterogeneous arrays,
tuples, and functions. Variables can change type. Branches, loops, recursion,
first-class functions, and lexical closures support complete programs.

```d
var square := func(value) => value * value
var total := 0
for n in [1, 2, 3] loop
    total := total + square(n)
end
print total
```

This prints `14`. Assignment uses `:=`, equality uses `=`, and collection positions
start at one. See the [language reference](docs/language-reference.md) for syntax
and runtime conventions.

<h2 align="center">Architecture</h2>

```mermaid
flowchart LR
    Source --> Lexer --> Parser --> AST --> Semantic[Semantic Analysis]
    Semantic --> Interpreter
    Semantic --> Optimization[Optional Optimization] --> Interpreter
```

- **Lexer:** scans characters into positioned tokens and an explicit EOF.
- **Parser:** uses recursive descent and precedence rules to construct the AST.
- **AST:** immutable nodes retain statement order and expose children for traversal.
- **Semantic analysis:** checks declarations, lexical scopes, and function/loop contexts.
- **Optimization:** folds safe constants, selects constant branches, and removes unreachable statements.
- **Interpreter:** evaluates dynamic values in runtime environments with captured bindings.

Implementation details and class names are in [architecture](docs/architecture.md).

<h2 align="center">CLI Usage</h2>

```sh
java -jar target/projectd.jar [mode] program.d
java -jar target/projectd.jar --help
```

| Mode | Behavior |
|---|---|
| No mode | Validate and execute |
| `--tokens` | Print tokens, values, and source positions; stop before parsing |
| `--ast` | Print the original AST without semantic validation |
| `--check` | Check lexical, syntax, and semantic rules |
| `--optimize` | Validate, optimize, and execute |
| `--compare` | Validate and display original and optimized ASTs |
| `--help` | Show usage without an input file |

Choose one mode and one file. Program output and requested inspection output go
to stdout; diagnostics go to stderr without Java stack traces for expected errors.
Exit codes: `0` success, `2` usage, `3` file I/O, `4` lexical, `5` syntax,
`6` semantic, `7` runtime. Inspection modes stop at their documented stage;
`--check` cannot detect runtime type or arithmetic errors.

The older lexer, parser, semantic, and interpreter entry points remain available
for compatibility; their interfaces and exit codes are separate from this CLI.

<h2 align="center">Examples</h2>

The public collection contains four standalone programs at each level:

- [Basic](examples/valid/basic/): [arithmetic](examples/valid/basic/arithmetic.d), variables, conditions, and loops.
- [Intermediate](examples/valid/intermediate/): functions, sparse arrays, [nested tuples and collections](examples/valid/intermediate/tuples.d), and recursion.
- [Advanced](examples/valid/advanced/): [calculator](examples/valid/advanced/calculator.d), [bubble sort](examples/valid/advanced/bubble-sort.d), callbacks, and [stateful closures](examples/valid/advanced/closures.d).
- [Invalid](examples/invalid/): representative lexical, syntax, semantic, and runtime failures. [Branch-local variable access](examples/invalid/out-of-scope-variable.d) is the presentation's semantic error.

The [Language Overview presentation example](examples/demo/example.d) squares
the numbers in an array and prints `4`, `9`, and `16` on separate lines.

The official [pipeline example](examples/demo/pipeline.d) contains only
`var x := 5 + 3 * 2` and `print x`. Use every compiler stage with this same file:

```sh
java -jar target/projectd.jar --tokens examples/demo/pipeline.d
java -jar target/projectd.jar --ast examples/demo/pipeline.d
java -jar target/projectd.jar --check examples/demo/pipeline.d
java -jar target/projectd.jar --compare examples/demo/pipeline.d
java -jar target/projectd.jar examples/demo/pipeline.d
java -jar target/projectd.jar --optimize examples/demo/pipeline.d
```

Both execution modes print `11`; comparison shows the arithmetic tree becoming
`IntegerLiteral: 11`. After building, the optional PowerShell presentation runs
all stages and checks expected exit codes:

```powershell
powershell -NoProfile -File scripts/demo.ps1
powershell -NoProfile -File scripts/demo.ps1 -Pause
```

<h2 align="center">Testing</h2>

```sh
mvn clean verify
```

Final verified count: **522 Maven test cases**, with no failures, errors, or skips.
Tests cover lexer snapshots, parser diagnostics and ASTs, semantic scopes,
optimization safety, runtime values and closures, documentation snippets, and CLI behavior. During
`verify`, integration tests launch the packaged JAR, compare all public valid
programs' exact output with and without optimization, and verify invalid programs
across the applicable CLI stages. `mvn test` runs the regular tests; `mvn verify`
also packages and checks the executable JAR.

Historical lexer inputs and semantic snapshots live under `src/test/resources/`.
The legacy calculator's newline after `=>` remains unchanged and is explicitly
tested as a syntax rejection at `13:32`.

[GitHub Actions](.github/workflows/ci.yml) runs Maven verification on JDK 11 and 17.

<h2 align="center">Project Structure</h2>

```text
.github/                 Java CI and manual PR template
docs/
  architecture.md        Implementation architecture
  language-reference.md  Executable syntax and runtime behavior
  grammar.ebnf           Parser grammar
  language-spec/         Original design PDFs
examples/
  valid/{basic,intermediate,advanced}/
  invalid/               Programs with intentional failures
  demo/                  Pipeline and Language Overview presentation programs
scripts/                 PowerShell presentation demo
src/
  main/java/             CLI, front end, AST, optimizer, interpreter, runtime
  test/java/             Automated tests
  test/resources/        Internal inputs and reviewed snapshots
pom.xml                  Java 11 build; target/projectd.jar
```

<h2 align="center">Documentation</h2>

- [Architecture](docs/architecture.md)
- [Language reference](docs/language-reference.md), including grammar decisions and differences from the original design
- [EBNF grammar](docs/grammar.ebnf)
- Original language design: [introduction](docs/language-spec/krutaya_komanda%28intro%29.pdf) and [lexer specification](docs/language-spec/krutaya_komanda%28lexer%29.pdf)

<h2 align="center">Known Limitations</h2>

The language executes source through an AST interpreter. It has no input, module,
file, or array-length builtin. The current grammar requires nonempty function
calls and identifier-rooted references; empty tuples, standalone call statements,
and general expression continuation across lines are unavailable. Semantic
analysis checks names and contexts; value types and collection bounds are checked
at runtime. Semantic diagnostics identify AST paths rather than source positions.
The optimizer is conservative and does not inline calls or propagate variable values.

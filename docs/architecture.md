<h1 align="center">Implementation Architecture</h1>

Project D is a Java 11 implementation of a dynamically typed language. The public
entry point is `io.github.alextoday111.projectd.cli.Main`. It composes existing
stages and chooses where to stop; it contains no separate parsing or evaluation
rules. Maven packages it in `target/projectd.jar`.

<h2 align="center">Lexer</h2>

`lexer.Lexer` consumes a source `String` character by character and returns an
unmodifiable `List<Token>`. Integer offsets `start` and `current` delimit each
lexeme. `peek`, `peekNext`, and `match` provide bounded lookahead for multi-character
operators, real literals, comments, and ranges. An immutable keyword lookup map,
constructed with a `HashMap`, maps reserved words to `TokenType`.

`Token` stores the type, original lexeme, optional typed value (`Long`, `Double`,
`Boolean`, or `String`), and one-based starting line and column. Newlines are
tokens; spaces and line comments are skipped. CR, LF, and CRLF update positions.
The scanner appends an explicit EOF token even for empty input. Tuple-position
lookbehind prevents `a.1.2` from being mistaken for a real literal after the dot.
`LexicalException` reports the first invalid character, number, or string.

<h2 align="center">Parser</h2>

`parser.Parser` snapshots and validates the token list, including its terminal
EOF. `parse()` produces a fresh `Program`. The hand-written recursive descent
methods correspond to productions in [grammar.ebnf](grammar.ebnf): statement
sequences, declarations, conditionals, loop bodies, expressions, references,
functions, and aggregates. One-token lookahead distinguishes loop binders and
named tuple fields.

The expression methods establish precedence: primary/reference, unary/type check,
multiplicative, additive, relation, and logical. Repeated arithmetic and logical
operators build left-associated `BinaryExpression` nodes. All three logical
operators share a tier; relations permit one comparison. Parentheses override
grouping. References chain calls, indices, and tuple fields from an identifier.

Newlines and semicolons separate statements. Only aggregate layout skips internal
newlines explicitly; the parser does not infer continuation after an operator or
`=>`. `ParseException` retains the actual token, expected construct, and source
position, rather than accepting a partial program or recovering silently.

<h2 align="center">Immutable AST</h2>

`ast.AstNode` exposes `getChildren()` for ordered traversal. `Statement` and
`Expression` extend it, while `Reference` extends `Expression`. Nodes hold final
fields, validate required children, and snapshot child lists using `List.copyOf`
or unmodifiable collectors. Rewriting constructs new nodes instead of modifying
an existing tree. Immutable syntax nodes are distinct from mutable runtime values.

The package has nine source files: `AstNode.java`, `AstPrinter.java`,
`Program.java`, `Block.java`, `Statement.java`, `Expression.java`,
`Reference.java`, `Literal.java`, and `TypeIndicator.java`. Concrete nodes are
public static nested classes grouped under `Statement`, `Expression`,
`Reference`, or `Literal<T>`. For example, use `Statement.VariableDeclaration`,
`Expression.FunctionLiteral`, `Reference.Identifier`, and `Literal.IntegerLiteral`,
or import the nested types to retain their short names.

Nesting organizes the source without changing inheritance: `Statement.Else`,
`Expression.Parameters`, `Expression.TupleElement`, and `Reference.TupleField`
implement only `AstNode`. They do not inherit their enclosing interface.

| Role | Concrete nodes |
|---|---|
| Root and structural helpers | `Program`, `Block`, `Else`, `Parameters`, `TupleElement`, `TupleField`, `TypeIndicator` |
| Declarations and effects | `VariableDeclaration`, `VariableDeclarationGroup`, `Assignment`, `PrintStatement` |
| Control flow | `IfStatement`, `WhileLoop`, `ForLoop`, `InfiniteLoop`, `ReturnStatement`, `ExitStatement`, `ScopedBlock` |
| Literal values | `IntegerLiteral`, `RealLiteral`, `BooleanLiteral`, `StringLiteral`, `NoneLiteral`, through `Literal<T>` |
| Other expressions | `BinaryExpression`, `UnaryExpression`, `TypeCheckExpression`, `ArrayLiteral`, `TupleLiteral`, `FunctionLiteral` |
| References | `Identifier`, `ArrayIndex`, `TupleFieldAccess`, `FunctionCall` |

`FunctionLiteral` has either a statement `Block` or an expression body. `ForLoop`
represents ranges and collection iteration, with an optional loop variable and
range end. `ScopedBlock` is an internal optimization result, not source syntax.
`TypeIndicator` is an enum and also an AST node.

`AstPrinter` performs iterative depth-first traversal with a `Deque<Entry>` and
`StringBuilder`. It prints stable node labels, escaped values, and branch guides,
including deep trees without recursive printer calls. AST nodes do not retain
source locations; semantic diagnostics therefore use structural paths.

<h2 align="center">Semantic analysis</h2>

`semantic.SemanticAnalyzer` takes a `Program` and either completes without output
or throws `SemanticException`. A fresh private `Analysis` traversal is created
for each invocation. It visits unreachable code too, before optimization.

`SymbolTable` holds a `Deque<Set<String>>`, implemented with `ArrayDeque` and
`HashSet`. Each set contains declarations in one lexical scope. Entering a scope
pushes an empty set; leaving pops it. `declare` rejects a name already in the top
set. Resolution scans from the nearest set outward, permitting shadowing but
requiring declaration before use. A declaration is inserted before its initializer,
which permits self-reference and recursion. Grouped declarations are visited in order.

Branches, loop bodies, and `ScopedBlock` create scopes. A function creates a scope
for its parameters and body; the body shares that parameter scope. A `for` header
is checked before its binder is declared. Tuple field labels are not variable uses.

Traversal also carries a function flag and loop depth. `return` requires a function;
`exit` requires a loop in the current function. Entering a function resets loop
depth, so a callback cannot exit its caller's loop. `SemanticDiagnostic` records
one of four diagnostic codes, its message, AST path, and offending node. This is
name/context validation, not static type inference or assignment-target type checking.

<h2 align="center">AST optimization</h2>

`optimization.AstOptimizer` accepts an immutable `Program` and returns a rewritten
`Program`. The CLI always validates before invoking it. It recursively reconstructs
composite expressions and statement lists and may reuse immutable leaves.

- Constant folding handles safe integer arithmetic, numeric comparisons, Boolean
  logic, unary signs/negation, and selected exactly representable real arithmetic.
- A literal Boolean `if` selects its reachable branch. A selected branch becomes
  a `ScopedBlock`, preserving local declarations, shadowing, and closure capture.
- A statement list stops after a valid `return` or `exit`. Blocks and conditionals
  whose two branches terminate propagate this information. Loop completion itself
  is not assumed to terminate surrounding code.

Checked integer arithmetic avoids folding overflow and division by zero. Real
folding uses `BigDecimal` to reject uncertain rounding, inexact division,
non-finite results, and signed-zero-sensitive cases. Unsafe operations remain in
the AST so runtime diagnostics and evaluation order are preserved. The optimizer
does not evaluate/invoke functions, propagate variables, remove unused declarations,
or simplify side-effecting expressions using algebraic identities. Function bodies
reset loop context independently of their enclosing source location.

<h2 align="center">Interpreter and runtime</h2>

`interpreter.Interpreter` consumes a validated `Program` and a `PrintStream`.
Statement dispatch executes declarations, assignments, printing, blocks, branches,
and loops. Expression dispatch evaluates literals, references, operators,
collections, type checks, and calls. Both use the concrete AST node hierarchy.
`ControlFlow.Return` carries a return value; `ControlFlow.Exit` unwinds to the nearest
loop. These internal stackless signals are caught at the relevant execution boundary.
A function cannot propagate `exit` into a caller's loop.

`runtime.Environment` stores a `HashMap<String, Binding>` and a parent environment
reference. Lookup walks parents. Each private `Binding` cell holds a mutable
`Value`; declarations initially bind `Value.NONE` before evaluating initializers.
Branches and each loop iteration allocate child environments. Function parameters
and the statement body share an invocation environment.

`Environment.capture()` copies the visible name maps and parent chain while sharing
the existing binding cells. `Value.Function` stores a `FunctionLiteral` and this
captured environment. Consequently, closures see subsequent assignment to captured
bindings, retain locals after a function returns, and ignore declarations introduced
after creation. A function captures its own predeclared cell, enabling recursion.
Each invocation gets a new environment whose parent is the captured environment,
not the caller's scope. Functions are first-class values and arguments use exact arity.

The compile-time **SymbolTable stores names only**; runtime **Environment stores
binding cells and values**. They serve corresponding scopes but are independent
objects used at different pipeline stages.

`runtime.Value` carries a `TypeIndicator`:

- `Scalar<T>` wraps `Long`, `Double`, `Boolean`, or `String`; `NONE` is a singleton.
- `Array` stores positive integer keys in a `TreeMap<Long, Value>` via a
  `NavigableMap`. Literals start at one; assignment can create gaps. Reads require
  an existing key. Iteration copies values in ascending-key order.
- `Tuple` keeps parallel name and value lists plus a `HashMap<String, Integer>`
  for named lookup. Numeric field access maps one-based positions into those lists.
  Writes update existing slots; duplicate names fail. Iteration follows slot order.
- `Function` keeps its AST and lexical environment. Calls evaluate the callee,
  check arity, and evaluate arguments left to right before executing the body.

Array concatenation shifts right keys by the largest left key. Tuple concatenation
appends slots and checks name uniqueness. Both copy outer containers and share
nested values. Collection iteration snapshots outer values at loop entry; mutation
of nested shared values remains visible. Rendering uses an identity set to elide
cycles and prints sparse array keys explicitly.

Conditions require booleans; `and`/`or` short-circuit and `xor` evaluates both Boolean
operands. Arithmetic checks integer overflow, zero divisors, and non-finite real
results. Mixed numeric comparisons use exact decimal representations so large
integers are not silently rounded to doubles for comparison. Indexed/field assignment
evaluates its receiver and index once before the right-hand side.

<h2 align="center">Diagnostics and verification</h2>

The unified CLI reads UTF-8, routes inspection/program output to stdout and expected
diagnostics to stderr, and returns: `0` success, `2` usage, `3` I/O, `4` lexical,
`5` syntax, `6` semantic, `7` runtime. `--tokens` stops after lexing; `--ast` stops
after parsing. `--check` and `--compare` validate but do not execute. Legacy entry
points are retained with their existing contracts.

JUnit tests under `src/test/java` cover every pipeline stage and runtime behavior.
Reviewed token snapshots and the optimizer comparison snapshot are resources;
public examples remain in `examples/`. The legacy calculator is still lexer-valid
and parser-invalid at its original newline after `=>`. Existing assertions and
snapshots are retained after path updates.

`mvn clean verify` runs regular tests, packages `projectd.jar`, then runs
`cli.PackagedCliIT` through a separate Surefire execution in `integration-test`.
Those tests launch `java -jar`, check exact outputs in both execution modes, check
all inspection modes and exit stages, and ensure every public program is listed
in the expected-output/diagnostic collection. GitHub Actions verifies JDK 11 and 17.
The release procedure also checks the PowerShell demo and documentation snippets
and links.

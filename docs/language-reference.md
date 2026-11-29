<h1 align="center">Project D Language Reference</h1>

This reference describes the implemented language, as defined by
[the parser EBNF](grammar.ebnf), Java code, and regression tests. Programs are UTF-8
files, conventionally ending in `.d`. Build with `mvn clean verify`, then run
`java -jar target/projectd.jar path/to/program.d`. Add `--check` for validation
or `--optimize` for optimized execution.

<h2 align="center">Lexical conventions</h2>

Identifiers begin with an underscore or a letter recognized by Java's
`Character.isLetter`; subsequent characters may also be digits. Names and keywords
are case-sensitive. Reserved words are:

```text
var if then else end while for in loop exit return print func is
int real bool string none true false and or xor not
```

Spaces, tabs, and form feeds separate tokens. A newline or `;` separates statements.
CR, LF, and CRLF are accepted. `//` begins a comment through the end of its line;
there are no block comments. Source positions are one-based.

Integers contain decimal digits. Real literals require digits on both sides of
the decimal point, such as `12.5`. Signs are operators, not part of a numeric token.
Exponent notation and numeric separators are unavailable. `1..3` is a range;
`record.1.2` is chained tuple access, not a real literal.

Strings use matching single or double quotes. Unescaped physical line breaks
are rejected. Supported escapes are `\n`, `\r`, `\t`, `\\`, `\'`, and `\"`. For other
escaped characters the scanner keeps the character and drops the backslash.

Newlines generally end expressions. Function expression bodies start immediately
after `=>`; a newline there is a syntax error. Array and tuple literals allow
newlines after opening, before closing, and around commas. Calls, parameter lists,
parentheses, and indices do not generally permit internal line breaks. Trailing
commas are rejected. Block bodies must contain at least one statement; an entire
program may be empty.

<h2 align="center">Values, declarations, and assignment</h2>

| Type | Values and representation |
|---|---|
| `int` | Signed 64-bit integers |
| `real` | Finite IEEE 754 double-precision numbers |
| `bool` | `true` and `false` |
| `string` | Text |
| `none` | Absence of a value |
| `[]` | Mutable heterogeneous sparse array |
| `{}` | Mutable heterogeneous tuple with fixed slots |
| `func` | First-class function with captured lexical bindings |

A declaration introduces a name in its current scope. Omitted initializers produce
`none`. Multiple declarations are processed left to right. Assignment uses `:=`
and can replace a variable's value with a different type.

```d
var value, count := 3, copy := count
print value, count, copy
value := "hello"
print value
value := true
print value
```

This prints `none 3 3`, `hello`, and `true` on separate lines.

A name is visible during its own initializer, initially bound to `none`.
Declarations must precede every use, including uses in function bodies. Duplicate
names in the same scope are semantic errors. Inner scopes can shadow outer names.
Branches, loop bodies, and functions introduce scopes. A function's parameters and
its outer body share a scope; each loop iteration gets fresh local bindings.
An `if` branch's locals are unavailable outside that branch even when the condition
is always true. An initializer reads its newly declared binding rather than a shadowed outer one.

<h2 align="center">Operators and evaluation</h2>

From highest precedence to lowest:

| Tier | Operators or constructs | Grouping |
|---|---|---|
| Primary/reference | Literals, functions, parentheses; identifier suffixes `[]`, `.field`, `.1`, `(arguments)` | Reference suffixes chain left to right |
| Unary and type check | `+`, `-`, `not`; `reference is type` | At most one prefix; see grammar restrictions below |
| Multiplicative | `*`, `/` | Left-associative |
| Additive | `+`, `-` | Left-associative |
| Relational | `<`, `<=`, `>`, `>=`, `=`, `/=` | At most one comparison per relation |
| Logical | `and`, `or`, `xor` | Same precedence, left-associative |

In particular, `true or false and false` means `(true or false) and false` and is
`false`. Use parentheses when mixing logical operators. Equality is `=`, inequality
is `/=`, and assignment is `:=`. Chained comparisons must be split into separate
relations connected by a logical operator.

```d
var x := 11, ready := true
print 5 + 3 * 2, (5 + 3) * 2
print x = 11, x /= 10, x >= 5 and x < 20
print true or false and false
print -(x), not (ready)
```

Output: `11 16`, `true true true`, `false`, and `-11 false` on separate lines.

Binary operands, aggregate elements, print expressions, and valid call arguments
evaluate left to right. `and` evaluates its right operand only when the left is
true; `or` only when the left is false. `xor` evaluates both Boolean operands.
Names in a skipped expression must still pass semantic validation. Conditions and
logical operators require Boolean values; there is no numeric or string truthiness.
Calls evaluate the callee and check argument count before evaluating arguments.
Indexed/field assignments resolve the receiver and index once before evaluating
the value to store. Assigning collections and passing arguments share the same
collection objects rather than deep-copying them.

<h3 align="center">Arithmetic and comparison</h3>

Numeric `+`, `-`, `*`, and `/` accept integers or reals. Mixed arithmetic promotes
to real. Integer division rounds toward negative infinity: `-5 / 2` is `-3`.
Division involving a real uses floating-point division. Integer overflow, division
by either integer or real zero, and non-finite real results are runtime errors.
Out-of-range integer literal text is a lexical error. Because the sign is separate,
the minimum signed integer can be expressed as `-9223372036854775807 - 1` rather
than a positive literal outside the scanner's range.

Numeric values support ordering and equality across integer/real types. Mixed
comparisons preserve the exact integer when comparing large values. Strings and
booleans support equality/inequality within the same type; string ordering is
unavailable. Arrays, tuples, functions, and `none` do not support equality.
For example, `none = none` is a runtime error; use `is none` instead.

String `+` converts the other operand to its printed representation, except that
`none` is rejected. Array `+` and tuple `+` concatenate compatible collections.
Other mixed-type arithmetic is a runtime error; no general coercion facility exists.

<h3 align="center">Type checks</h3>

`reference is type` tests a value's runtime type without converting it. Indicators
are `int`, `real`, `bool`, `string`, `none`, `[]`, `{}`, and `func`.

```d
var value := 3, data := [], item := {name := "D"}
var identity := func(x) => x
print value is int, data is [], item is {}, identity is func
value := none
print value is none
```

This prints `true true true true` and `true`.

<h2 align="center">Arrays and tuples</h2>

Array literals use brackets. Their initial positions start at one, and `[]` is
valid. Array keys must be positive integers; assigning a new key creates a slot
without filling any gaps. Reading a missing key is a runtime error. Iteration
visits existing values in ascending-key order, not the indices themselves.

```d
var values := [10, "hello", true]
values[2] := "updated"
values[10] := 40
print values[1], values[2], values[10]
for value in values loop
    print value
end
```

Tuples use braces and contain at least one element. Elements may be positional or
named with `:=`. Named fields are also accessible by their one-based position.
Nested reference suffixes can combine indexing, fields, and calls.

```d
var record := {name := "D", 11, samples := [[1, 2], [3, 4]]}
print record.name, record.2, record.samples[2][1]
record.name := "Project D"
record.2 := 12
print record.1, record.2
```

Tuple assignment updates existing slots through either name or position. It cannot
add a field. Missing fields/positions and duplicate named fields are runtime errors.
An empty tuple literal is a syntax error; `{}` is still a valid type indicator.

Array concatenation shifts every right-hand key by the largest left-hand key (zero
for an empty left array), preserving gaps. Tuple concatenation appends fields in
order and rejects duplicate names. Both create new outer slots but share nested
objects. Direct collection assignment shares the entire object.

```d
var nested := [1], left := [nested], right := left + [2]
right[1][1] := 7
print left[1][1], right[2]
var tuple := {first := 10} + {20}
print tuple.first, tuple.2
```

This prints `7 2` and `10 20`. Collection printing uses bracket/brace notation;
sparse arrays show keys and cyclic references are elided as `[...]` or `{...}`.

<h2 align="center">Conditional statements</h2>

Full conditionals use `if expression then ... [else ...] end`. Each present body
must be nonempty and only the selected body executes. The short form
`if expression => statement` has no `end` or `else` and requires the statement on
the same line as the arrow. Both forms introduce a branch scope.

```d
var score := 75
if score >= 60 then
    print "passed"
else
    print "failed"
end
if score >= 70 => print "good"
```

<h2 align="center">Loops</h2>

All loop bodies use `loop ... end`. These are all supported header forms:

```d
var count := 0
while count < 2 loop
    count := count + 1
end
print count
for i in 1..3 loop
    print i
end
for value in [10, 20] loop
    print value
end
for 1..2 loop
    print "repeat"
end
for {first := 30, 40} loop
    print "field"
end
loop
    print "once"
    exit
end
```

`while` checks its Boolean condition before each iteration. A headerless `loop`
repeats until `exit` or a function return. `exit` leaves the nearest enclosing
loop in the current function; it is a semantic error outside a loop or in a
function nested inside someone else's loop.

`for [name in] start..end` iterates an **inclusive** integer range. Bounds evaluate
once, from left to right, before the loop binder exists. If start exceeds end,
there are no iterations. `for [name in] collection` accepts arrays or tuples.
The optional name receives each value; omitting it repeats the body without a
binder. A single integer without `..end` is not an iterable.

Collection loops snapshot the outer list of values at entry. Adding slots or
replacing slots does not change this traversal, while shared nested objects retain
their identity. Arrays follow ascending-key order; tuples follow declaration order.
Loop-local names and binders are fresh per iteration and do not escape the loop.

<h2 align="center">Functions, recursion, and closures</h2>

Functions are values introduced with `func`, usually assigned to variables.
Parameters are comma-separated names in a nonempty parenthesized list. Expression
bodies use `=> expression`; statement bodies use `is ... end`. The expression body
is the result; a statement body returns with `return expression`. Bare `return`
and reaching the end yield `none`. Return unwinds loops and branches in the same
function. It is a semantic error outside a function.

```d
var square := func(x) => x * x
var maximum := func(a, b) is
    if a > b => return a
    return b
end
var factorial := func(n) is
    if n <= 1 => return 1
    return n * factorial(n - 1)
end
print square(5), maximum(10, 20), factorial(5)
```

This prints `25 20 120`. Declarations are visible inside their own initializer,
which supports direct recursion. Forward references and mutual recursion through
later declarations are rejected; declare needed names before use.

Functions can be stored in arrays or tuples, passed as arguments, returned, and
called through reference chains. Every call must supply exactly the parameter
count. A non-function callee or wrong argument count produces a runtime error.

```d
var applyTwice := func(operation, value) => operation(operation(value))
var increment := func(x) => x + 1
print applyTwice(increment, 5)
var operations := {square := func(x) => x * x}
print operations.square(4)
```

This prints `7` and `16`. A function captures the lexical bindings visible when
it is created. Later assignment to those binding cells is visible to the closure;
later declarations are not added to its captured name maps. Calls use the captured
environment, not the caller's locals. Captured bindings survive their declaring
function's return. Independent factory calls create independent state.

```d
var makeCounter := func(start) is
    return func(step) is
        start := start + step
        return start
    end
end
var next := makeCounter(10), other := makeCounter(100)
print next(2), next(3), other(1)
```

This prints `12 15 101`. The [public closures example](../examples/valid/advanced/closures.d)
also demonstrates separate captured loop binders for each iteration.

<h2 align="center">Printing and runtime errors</h2>

`print expression [, expression ...]` evaluates and prints values separated by
single spaces, followed by a newline. Strings print without quotes and functions
print as `<func>`. There is no input or array-length builtin. Calls used only for
their effects must still appear in an expression, for example in a variable
initializer; standalone call statements are not part of the grammar.

The CLI diagnoses the first lexical, syntax, semantic, or runtime error. Lexical
and syntax errors include line/column; semantic errors include a code and AST path.
Runtime diagnostics describe invalid types, missing keys/fields, invalid assignment
targets, wrong argument counts, duplicate tuple names, arithmetic failures, and
related operations. Runtime type errors can occur even after `--check` succeeds.
Earlier program output is retained if a later runtime operation fails. Recursive
execution is subject to the host JVM stack and memory limits.

<h2 align="center">Grammar restrictions and historical design</h2>

The EBNF intentionally retains the following parser decisions:

- References start with an identifier. Suffixes can chain from that identifier,
  but cannot be attached directly to a literal or parenthesized expression.
- Calls require at least one argument. A function with no parameters may be
  declared by omitting the parameter list, but cannot currently be called from
  source. Empty parameter parentheses are rejected. The interpreter's AST API
  supports zero-argument calls; this does not extend the source grammar.
- Prefix operators consume a primary, excluding a bare reference. Write `-(x)`
  or `not (flag)`; direct `-x`, `not flag`, or consecutive prefixes are rejected.
- Type checks apply only to references. Assign a literal to a name before checking
  its type. Relations cannot chain and logical operators share one precedence tier.
- Empty block bodies, empty tuple literals, trailing commas, standalone expressions,
  and general newline continuation are rejected. A newline after `=>` remains a
  deliberate legacy regression case, not an accepted alternate function syntax.
- The parser can build an assignment whose final target is a call, but executing
  that assignment fails. A call returning a collection may still supply the
  receiver of a subsequent indexed/field assignment.

The original [introduction](language-spec/krutaya_komanda%28intro%29.pdf) and
[lexer specification](language-spec/krutaya_komanda%28lexer%29.pdf) are preserved
historical design artifacts. They are not executable specifications for the final
interpreter. In particular, the introductory slides describe the following choices:

| Original design (introductory slides) | Implemented convention |
|---|---|
| `=` assignment, brace-delimited blocks, `fun` and `lambda` | `:=` assignment, keyword-delimited blocks, `func` values |
| Zero-based collection indexing; parenthesized tuples | One-based array/tuple access; brace tuples with optional named fields |
| Immutable tuples; tuple writes are errors | Existing tuple slots are mutable; adding slots is an error |
| `input()` example | No input builtin; `print` is a statement |
| Dynamic values, numeric promotion, first-class functions and lexical closures | These design goals are implemented |

Inclusive ranges, sparse-array key ordering, snapshot iteration, shared binding
capture, fixed call arity, floor integer division, checked overflow, and conservative
AST optimization are implementation-specific conventions documented here and tested
in Java. The final [EBNF](grammar.ebnf) describes the parser syntax; the original
PDFs remain unchanged for attribution and historical context.

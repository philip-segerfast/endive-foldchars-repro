# Endive: compiler traps where the interpreter does not

A Kotlin/Wasm module that runs correctly on `InterpreterMachine` and traps on `MachineFactoryCompiler`, on the same bytes. Endive 1.0.1.

```bash
./mvnw -q compile exec:java
```

```
interp   OK
compiled TrapException: null array reference
```

Tested on JDK 21, macOS aarch64.

## The trap

```
run.endive.runtime.TrapException: null array reference
	at run.endive.$gen.CompiledMachineShaded.arrayLen(Shaded.java:1170)
	at run.endive.$gen.CompiledMachineFuncGroup_0.func_940(Unknown Source)
	at run.endive.$gen.CompiledMachineFuncGroup_0.func_941(Unknown Source)
	at run.endive.$gen.CompiledMachineFuncGroup_0.func_939(Unknown Source)
	at run.endive.$gen.CompiledMachineFuncGroup_0.func_901(Unknown Source)
	at run.endive.$gen.CompiledMachineFuncGroup_0.func_886(Unknown Source)
	...
	at run.endive.$gen.CompiledMachine.call_indirect_89(wasm)
```

Named by `wasm-tools print`:

| frame | function |
| --- | --- |
| `func_940` | `kotlin.String.foldChars` — the `array.len` |
| `func_941` | `kotlin.String.<get-chars>` |
| `func_939` | `kotlin.String.get` |
| `func_901` | `kotlin.text.encodeUtf8` |
| `func_886` | `kotlin.text.encodeToByteArray` |

Kotlin/Wasm represents a string concatenation as a rope: `$kotlin.String` has `$leftIfInSum` pointing at the left operand and `$_chars` holding the right operand's characters. `foldChars` flattens the chain on first use, reading each link's `$_chars` and writing the result back with `struct.set`. Every node in the chain should have a non-null `$_chars`; compiled, one read is null. Full listing in [`wat/foldChars.wat.txt`](wat/foldChars.wat.txt).

## What is here

| file | what it is |
| --- | --- |
| `trap.wasm` | The module. 405 KB, nearly all Kotlin stdlib. |
| `src/main/java/Reproducer.java` | Runs it on both machines and prints each result. |
| `src/main/java/Predicate.java` | The same check as an exit code, for a reducer: 0 when the module still runs interpreted *and* traps compiled. |
| `wat/foldChars.wat.txt` | `kotlin.String.foldChars`, from `wasm-tools print`. |
| `wat/rope-model.wat` | A hand-written module with the same shape. Behaves **identically** on both machines, so it does not reproduce — kept so nobody retries it. |

Imports are stubbed from their declared types and return zeroes, except `call_host`, which writes a fixed error string into memory. That is what sends the guest down its failure path.

## Ruled out

These behave identically on both machines:

- Exception handling in general — `try`/`catch`, throwing and catching through `try_table`, reading the message.
- A minimal hand-written `try_table` module.
- `vararg` with no arguments.
- String concatenation of a boolean on its own.

## Minimisation

`wasm-tools shrink` made **no progress at all** — 0.00%. `Predicate.java` is the predicate; it accepts the failing module and rejects both a passing module and an empty one. In a GC module the recursive type graph appears interdependent enough that nearly every removal fails validation, so the reducer has nowhere to go.

`wat/rope-model.wat` is a 424-byte hand-written module with the same struct-and-link shape, the same walk, `array.len`, `array.copy` and write-back. Identical on both machines.

## Where it came from

The module is compiled from:

```kotlin
import dev.wasmcc.guest.callCc

fun main() {
    println("missing=" + runCatching { callCc("os", "nope") }.isFailure)
}
```

`callCc` calls the host, the host answers with a failure status, and the guest library throws from a `check`. `Reproducer.java` stubs that answer, so nothing beyond Endive is needed to reproduce.

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import run.endive.compiler.MachineFactoryCompiler;
import run.endive.runtime.HostFunction;
import run.endive.runtime.ImportValues;
import run.endive.runtime.Instance;
import run.endive.wasm.Parser;
import run.endive.wasm.WasmModule;
import run.endive.wasm.types.ExternalType;
import run.endive.wasm.types.FunctionImport;
import run.endive.wasm.types.FunctionType;

/**
 * Runs one module on the interpreter and on the compiler and reports both.
 *
 * Needs only Endive on the classpath — endive wasm, runtime and compiler, plus
 * ASM. Against Endive 1.0.1 this prints:
 *
 * <pre>
 * interp   OK
 * compiled TrapException: null array reference
 * </pre>
 *
 * Every import is stubbed from its declared type, returning zeroes; only
 * `call_host` does anything, and all it does is answer with a fixed error
 * string, which is what sends the guest down its failure path.
 */
public final class Reproducer {

    public static void main(String[] args) throws Exception {
        byte[] bytes = Files.readAllBytes(Path.of(args[0]));
        for (boolean compiled : new boolean[] {false, true}) {
            String label = compiled ? "compiled" : "interp  ";
            try {
                instance(bytes, compiled).export("_start").apply();
                System.out.println(label + " OK");
            } catch (Throwable failure) {
                System.out.println(
                        label + " " + failure.getClass().getSimpleName() + ": "
                                + failure.getMessage());
            }
        }
    }

    private static Instance instance(byte[] bytes, boolean compiled) {
        WasmModule module = Parser.parse(bytes);
        ImportValues.Builder imports = ImportValues.builder();
        for (int i = 0; i < module.importSection().importCount(); i++) {
            if (module.importSection().getImport(i).importType() != ExternalType.FUNCTION) {
                continue;
            }
            FunctionImport imported = (FunctionImport) module.importSection().getImport(i);
            FunctionType type = module.typeSection().getType(imported.typeIndex());
            imports.addFunction(
                    new HostFunction(
                            imported.module(),
                            imported.name(),
                            type,
                            (instance, callArgs) -> {
                                if (imported.name().equals("call_host")) {
                                    byte[] reply =
                                            "err\nNo such method nope"
                                                    .getBytes(StandardCharsets.UTF_8);
                                    instance.memory().write((int) callArgs[2], reply);
                                    return new long[] {reply.length};
                                }
                                return new long[type.returns().size()];
                            }));
        }
        Instance.Builder builder =
                Instance.builder(module).withImportValues(imports.build()).withStart(false);
        if (compiled) {
            builder = builder.withMachineFactory(MachineFactoryCompiler.compile(module));
        }
        return builder.build();
    }
}

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
 * Exit 0 when the module is still "interesting": it runs on the interpreter and
 * traps with "null array reference" on the compiler.
 *
 * Both halves matter. Without the interpreter check, shrinking is free to
 * produce a module that is simply invalid, which traps everywhere and is not
 * the bug.
 */
public final class Predicate {

    public static void main(String[] args) throws Exception {
        try {
            byte[] bytes = Files.readAllBytes(new File(args[0]).toPath());
            if (!runs(bytes, false)) {
                System.exit(1);
            }
            System.exit(trapsWithNullArray(bytes) ? 0 : 1);
        } catch (Throwable t) {
            System.exit(1);
        }
    }

    private static boolean runs(byte[] bytes, boolean compiled) {
        try {
            instance(bytes, compiled).export("_start").apply();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean trapsWithNullArray(byte[] bytes) {
        try {
            instance(bytes, true).export("_start").apply();
            return false;
        } catch (Throwable t) {
            String message = String.valueOf(t.getMessage());
            return t.getClass().getName().endsWith("TrapException")
                    && message.contains("null array reference");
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
                            (inst, callArgs) -> {
                                if (imported.name().equals("call_host")) {
                                    try {
                                        byte[] reply =
                                                "err\nNo such method nope"
                                                        .getBytes(StandardCharsets.UTF_8);
                                        inst.memory().write((int) callArgs[2], reply);
                                        return new long[] {reply.length};
                                    } catch (Throwable ignored) {
                                        // Memory may be gone once the module shrinks.
                                    }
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

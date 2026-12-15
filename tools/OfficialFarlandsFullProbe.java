import com.sun.jdi.Bootstrap;
import com.sun.jdi.InvocationException;
import com.sun.jdi.ObjectReference;
import com.sun.jdi.ThreadReference;
import com.sun.jdi.Value;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.request.EventRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

class OfficialFarlandsFullProbe {
    private static final String SHARED = "net.minecraft.SharedConstants";
    private static final String DEDICATED = "net.minecraft.server.dedicated.DedicatedServer";
    private static final String STATUS = "net.minecraft.world.level.chunk.status.ChunkStatus";
    private static final String CHUNK_POS = "net.minecraft.world.level.ChunkPos";
    private static final String PYRAMID = "net.minecraft.world.level.chunk.status.ChunkPyramid";

    private static Value invoke(ObjectReference target, ThreadReference thread, String name,
                                String signature, Value... args) throws Exception {
        var method = target.referenceType().methodsByName(name, signature).getFirst();
        return target.invokeMethod(thread, method, List.of(args), ObjectReference.INVOKE_SINGLE_THREADED);
    }

    public static void main(String[] args) throws Exception {
        int x = Integer.parseInt(args[1]);
        int z = Integer.parseInt(args[2]);
        var connector = Bootstrap.virtualMachineManager().attachingConnectors().stream()
                .filter(candidate -> candidate.name().equals("com.sun.jdi.SocketAttach")).findFirst().orElseThrow();
        var connection = connector.defaultArguments();
        connection.get("hostname").setValue("127.0.0.1");
        connection.get("port").setValue(args[0]);
        var vm = connector.attach(connection);
        try {
            var shared = vm.classesByName(SHARED).getFirst();
            var pyramid = vm.classesByName(PYRAMID).getFirst();
            System.out.printf("official-farlands-full-v1 DEBUG_ENABLED=%s DEBUG_ENABLE_FARLANDS=%s chunkLimit=%s%n",
                    shared.getValue(shared.fieldByName("DEBUG_ENABLED")),
                    shared.getValue(shared.fieldByName("DEBUG_ENABLE_FARLANDS")),
                    pyramid.getValue(pyramid.fieldByName("MAX_CHUNK_COORDINATE_VALUE")));
            if (!args[3].equals("-")) {
                vm.redefineClasses(Map.of(vm.classesByName(CHUNK_POS).getFirst(),
                        Files.readAllBytes(Path.of(args[3]))));
                System.out.println("Diagnostic only: relaxed ChunkPos.isValid in memory");
            }
            var dedicated = vm.classesByName(DEDICATED).getFirst();
            var breakpoint = vm.eventRequestManager().createBreakpointRequest(
                    dedicated.methodsByName("handleConsoleInputs", "()V").getFirst().location());
            breakpoint.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
            breakpoint.enable();
            var events = vm.eventQueue().remove(15000);
            if (events == null) throw new IllegalStateException("No server tick");
            try {
                for (var event : events) {
                    if (!(event instanceof BreakpointEvent hit)) continue;
                    breakpoint.disable();
                    var thread = hit.thread();
                    var server = thread.frame(0).thisObject();
                    var level = (ObjectReference) invoke(server, thread, "overworld",
                            "()Lnet/minecraft/server/level/ServerLevel;");
                    if (!invoke(level, thread, "getSeed", "()J").toString().equals("1729")) {
                        throw new IllegalStateException("Wrong world seed");
                    }
                    var source = (ObjectReference) invoke(level, thread, "getChunkSource",
                            "()Lnet/minecraft/server/level/ServerChunkCache;");
                    var status = vm.classesByName(STATUS).getFirst();
                    for (String phase : List.of("FEATURES", "FULL")) {
                        var chunkStatus = status.getValue(status.fieldByName(phase));
                        int radius = phase.equals("FEATURES") ? 1 : 0;
                        for (int cx = x - radius; cx <= x + radius; cx++) {
                            for (int cz = z - radius; cz <= z + radius; cz++) {
                                System.out.printf("Request %s (%d,%d)%n", phase, cx, cz);
                                try {
                                    var chunk = (ObjectReference) invoke(source, thread, "getChunk",
                                            "(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)"
                                                    + "Lnet/minecraft/world/level/chunk/ChunkAccess;",
                                            vm.mirrorOf(cx), vm.mirrorOf(cz), chunkStatus, vm.mirrorOf(true));
                                    var type = chunk.referenceType().name();
                                    if (phase.equals("FULL") && !type.endsWith(".LevelChunk")) {
                                        throw new IllegalStateException("Expected FULL, got " + type);
                                    }
                                    System.out.printf("%s (%d,%d) %s%n", phase, cx, cz, type);
                                } catch (InvocationException failure) {
                                    System.out.println(failure.exception().referenceType().name());
                                    invoke(failure.exception(), thread, "printStackTrace", "()V");
                                    throw failure;
                                }
                            }
                        }
                    }
                    return;
                }
                throw new IllegalStateException("No breakpoint event");
            } finally {
                events.resume();
            }
        } finally {
            vm.dispose();
        }
    }
}

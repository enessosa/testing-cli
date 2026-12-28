package de.enessosa.testing.commands;

import de.enessosa.testing.DeployedSystem;
import de.enessosa.testing.Optidash;
import java.io.PrintWriter;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

@Command(name = "optidash", description = "Turn the connection to the optiDash dashboard on or off.")
public class OptidashCommand implements Runnable {

    enum State { on, off }

    @Option(names = {"-h", "--help"}, usageHelp = true, description = "Show this usage and exit")
    private boolean showHelp;

    @Parameters(paramLabel = "on|off", arity = "0..1", description = "New state (default: show the current state)")
    private State state;

    @Spec
    private CommandSpec spec;

    @Override
    public void run() {
        Optidash optidash = Optidash.standard();
        if (state == State.on) {
            optidash.enable(DeployedSystem.list());
        } else if (state == State.off) {
            optidash.disable();
        }
        PrintWriter out = spec.commandLine().getOut();
        out.println("optiDash connection: " + (optidash.enabled() ? "on" : "off"));
        out.flush();
    }
}
